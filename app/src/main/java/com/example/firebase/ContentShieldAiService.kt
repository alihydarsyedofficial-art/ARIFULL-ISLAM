package com.example.firebase

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.model.MediaItem
import com.example.util.ShieldBlockCategory
import com.example.util.ShieldVerdict
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val SHIELD_AI_TAG = "ContentShieldAi"
private const val SHIELD_PREFS_NAME = "trick_a4if_content_shield_cache_v1"
private const val SHIELD_VERDICT_TTL_MS = 72L * 60L * 60L * 1000L
private const val SHIELD_PRIMARY_TIMEOUT_MS = 25_000L
private const val SHIELD_FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_CACHED_VERDICTS = 350

/**
 * Layer-2 multimodal play-time scanner using TRICK A4IF Cloud AI.
 * Inspects title, channel, duration, early captions (0-15s), thumbnail, and live playback frames
 * to detect misleading "explain / vhongchong" intros, fake thumbnails, trailers, or roasting clips.
 */
class ContentShieldAiService(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(SHIELD_PREFS_NAME, Context.MODE_PRIVATE)

    private val verdictSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "verdict" to Schema.string(
                    description = "One of SAFE, FAKE_THUMBNAIL, EXPLAIN_RECAP, CLICKBAIT_HOOK, TRAILER, ROAST"
                ),
                "confidence" to Schema.double(
                    description = "Confidence score between 0.0 and 1.0"
                ),
                "reasonBn" to Schema.string(
                    description = "Short 1-sentence reason in natural Bangla"
                )
            )
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = verdictSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(
                    "You are the TRICK A4IF Smart Shield classifier. Analyze video metadata, early captions, " +
                        "thumbnail, and live frames objectively. Output ONLY valid JSON matching " +
                        "{\"verdict\": string, \"confidence\": number, \"reasonBn\": string}."
                )
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = verdictSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    "You are the TRICK A4IF Smart Shield classifier. Analyze video metadata, early captions, " +
                        "thumbnail, and live frames objectively. Output ONLY valid JSON matching " +
                        "{\"verdict\": string, \"confidence\": number, \"reasonBn\": string}."
                )
            }
        )
    }

    fun getCachedVerdict(videoId: String): ShieldVerdict? {
        if (videoId.isBlank()) return null
        val raw = prefs.getString(videoId, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val detectedAt = obj.optLong("detectedAtMs", 0L)
            val ttl = obj.optLong("ttlMs", SHIELD_VERDICT_TTL_MS)
            if (detectedAt <= 0L || (System.currentTimeMillis() - detectedAt) > ttl) {
                prefs.edit().remove(videoId).apply()
                return null
            }
            val category = runCatching {
                ShieldBlockCategory.valueOf(obj.optString("category", ShieldBlockCategory.SAFE.name))
            }.getOrDefault(ShieldBlockCategory.SAFE)
            ShieldVerdict(
                videoId = videoId,
                category = category,
                confidence = obj.optDouble("confidence", 0.0).toFloat(),
                reasonBn = obj.optString("reasonBn", ""),
                source = obj.optString("source", "ai"),
                detectedAtMs = detectedAt,
                ttlMs = ttl
            )
        }.getOrNull()
    }

    fun saveVerdict(verdict: ShieldVerdict) {
        runCatching {
            val obj = JSONObject().apply {
                put("category", verdict.category.name)
                put("confidence", verdict.confidence.toDouble())
                put("reasonBn", verdict.reasonBn)
                put("source", verdict.source)
                put("detectedAtMs", verdict.detectedAtMs)
                put("ttlMs", verdict.ttlMs)
            }
            val editor = prefs.edit().putString(verdict.videoId, obj.toString())
            val allKeys = prefs.all.keys
            if (allKeys.size > MAX_CACHED_VERDICTS) {
                val oldest = allKeys.take(allKeys.size - MAX_CACHED_VERDICTS)
                oldest.forEach { editor.remove(it) }
            }
            editor.apply()
        }
    }

    suspend fun analyzePlayback(
        item: MediaItem,
        earlyCaptionSnippet: String = "",
        thumbnailBitmap: Bitmap? = null,
        liveFrames: List<Bitmap> = emptyList()
    ): ShieldVerdict? = withContext(Dispatchers.IO) {
        val videoId = item.id.trim()
        if (videoId.isBlank()) return@withContext null

        val cached = getCachedVerdict(videoId)
        if (cached != null && cached.source == "ai") {
            return@withContext cached
        }

        val durationMin = if (item.durationSec > 0L) (item.durationSec / 60L) else 0L
        val captionClean = earlyCaptionSnippet.trim().take(600)
        val promptText = buildString {
            appendLine("Classify this video strictly into one JSON verdict for viewer protection.")
            appendLine("Title: ${item.title.ifBlank { "Unknown" }}")
            appendLine("Channel: ${item.channel.ifBlank { "Unknown" }}")
            appendLine("Duration: ${item.durationText.ifBlank { "${durationMin}m" }} (${item.durationSec}s)")
            appendLine("Verified channel: ${if (item.isVerifiedChannel || item.isOfficialChannel) "yes" else "no"}")
            if (captionClean.isNotBlank()) {
                appendLine("Early audio/caption (first ~15s): $captionClean")
            } else {
                appendLine("Early audio/caption: unavailable")
            }
            appendLine()
            appendLine("Allowed verdicts:")
            appendLine("- \"SAFE\": Real full video, movie, song, natok, waz, tutorial, or documentary matching its title/thumbnail.")
            appendLine("- \"FAKE_THUMBNAIL\": Fake/dummy upload, wrong movie/video inside, or edited clickbait thumbnail.")
            appendLine("- \"EXPLAIN_RECAP\": Movie/story explained, recap, review, or voice-over narration instead of actual content.")
            appendLine("- \"CLICKBAIT_HOOK\": \"Vhongchong\" stalling intro (e.g. wait for it, coming soon, looping slide, misleading hype hook).")
            appendLine("- \"TRAILER\": Official/fan-made trailer, teaser, promo, glimpse, or first look.")
            appendLine("- \"ROAST\": Roasting, diss, troll, or mockery video.")
            appendLine()
            append("Return ONLY raw JSON: {\"verdict\":\"...\",\"confidence\":0.0-1.0,\"reasonBn\":\"short 1-sentence reason in natural Bangla\"}")
        }

        val models = listOf(
            primaryModel to SHIELD_PRIMARY_TIMEOUT_MS,
            fallbackModel to SHIELD_FALLBACK_TIMEOUT_MS
        )

        for ((model, timeoutMs) in models) {
            try {
                val inputContent = content {
                    if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled) {
                        image(thumbnailBitmap)
                    }
                    liveFrames.take(2).forEach { frame ->
                        if (!frame.isRecycled) {
                            image(frame)
                        }
                    }
                    text(promptText)
                }
                val response = withTimeout(timeoutMs) {
                    model.generateContent(inputContent)
                }
                val raw = response.text?.trim().orEmpty()
                val verdict = parseVerdictJson(videoId, raw)
                if (verdict != null) {
                    saveVerdict(verdict)
                    return@withContext verdict
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SHIELD_AI_TAG, "Shield AI model attempt failed for $videoId: ${e.message}")
            }
        }
        null
    }

    private fun parseVerdictJson(videoId: String, rawText: String): ShieldVerdict? {
        if (rawText.isBlank()) return null
        return runCatching {
            val cleaned = rawText
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start == -1 || end <= start) return null
            val obj = JSONObject(cleaned.substring(start, end + 1))
            val category = when (obj.optString("verdict").trim().uppercase()) {
                "FAKE_THUMBNAIL", "FAKE", "DUMMY" -> ShieldBlockCategory.FAKE_THUMBNAIL
                "TRAILER", "TEASER", "PROMO" -> ShieldBlockCategory.TRAILER
                "ROAST", "ROASTING" -> ShieldBlockCategory.ROAST
                "EXPLAIN_RECAP", "EXPLAIN", "RECAP", "REVIEW" -> ShieldBlockCategory.EXPLAIN_RECAP
                "CLICKBAIT_HOOK", "CLICKBAIT", "VHONGCHONG" -> ShieldBlockCategory.CLICKBAIT_HOOK
                else -> ShieldBlockCategory.SAFE
            }
            val rawConf = obj.optDouble("confidence", 0.7)
            val confidence = (if (rawConf > 1.0) rawConf / 100.0 else rawConf).coerceIn(0.0, 1.0).toFloat()
            val reasonBn = obj.optString("reasonBn").trim().take(180).ifBlank {
                if (category == ShieldBlockCategory.SAFE) {
                    "ভিডিওটি নিরাপদ ও আসল মনে হয়েছে।"
                } else {
                    "${category.labelBn} শনাক্ত হয়েছে।"
                }
            }
            ShieldVerdict(
                videoId = videoId,
                category = category,
                confidence = confidence,
                reasonBn = reasonBn,
                source = "ai",
                detectedAtMs = System.currentTimeMillis(),
                ttlMs = SHIELD_VERDICT_TTL_MS
            )
        }.getOrNull()
    }
}
