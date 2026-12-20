package com.example.util

import com.example.model.DubVoiceGender
import com.example.model.DubbedCue
import com.example.model.DubbingLanguage
import com.example.model.TimedCaptionCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Zero-install, keyless chunked subtitle translator for long videos.
 * Translates captions in small batches (default 10 lines) via the free MyMemory REST API
 * so Android TextToSpeech dubbing starts quickly without waiting for the entire transcript.
 */
object FreeSubtitleTranslator {
    private const val MAX_CACHE_ENTRIES = 600
    private const val MAX_TEXT_LEN = 420

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val cache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > MAX_CACHE_ENTRIES
            }
        }
    )

    internal fun decodeHtmlEntities(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun resolveGender(index: Int, preference: DubVoiceGender): String {
        return when (preference) {
            DubVoiceGender.FEMALE -> "female"
            DubVoiceGender.MALE -> "male"
            DubVoiceGender.AUTO -> if (index % 2 == 1) "female" else "male"
        }
    }

    private fun translateSingleLine(
        text: String,
        sourceLang: String,
        targetLang: String
    ): String {
        val cleaned = decodeHtmlEntities(text).take(MAX_TEXT_LEN)
        if (cleaned.isBlank()) return ""
        val src = sourceLang.trim().lowercase().take(2).ifBlank { "en" }
        val dst = targetLang.trim().lowercase().take(2).ifBlank { return cleaned }
        if (src == dst) return cleaned

        val cacheKey = "$src->$dst:$cleaned"
        cache[cacheKey]?.let { return it }

        val encodedText = URLEncoder.encode(cleaned, "UTF-8")
        val url = "https://api.mymemory.translated.net/get?q=$encodedText&langpair=$src|$dst"
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "TrickA4ifTube-Android/2.6")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use cleaned
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) return@use cleaned
                val json = JSONObject(body)
                val status = json.optInt("responseStatus", 200)
                if (status !in 200..299) return@use cleaned
                val translated = json.optJSONObject("responseData")
                    ?.optString("translatedText")
                    ?.let { decodeHtmlEntities(it) }
                    .orEmpty()
                if (translated.isBlank() || translated.contains("MYMEMORY WARNING", ignoreCase = true)) {
                    cleaned
                } else {
                    cache[cacheKey] = translated
                    translated
                }
            }
        }.getOrDefault(cleaned)
    }

    /**
     * Translates captions progressively in small chunks and invokes [onChunkReady] after each
     * chunk completes so the player can display captions and begin Android TTS immediately.
     */
    suspend fun translateInChunks(
        captions: List<TimedCaptionCue>,
        targetLanguage: DubbingLanguage,
        voiceGender: DubVoiceGender,
        sourceLang: String = "en",
        chunkSize: Int = 10,
        maxCues: Int = 180,
        onChunkReady: suspend (accumulated: List<DubbedCue>, translatedCount: Int, totalCount: Int) -> Unit
    ): List<DubbedCue> = withContext(Dispatchers.IO) {
        val bounded = captions.take(maxCues)
        if (bounded.isEmpty() || targetLanguage == DubbingLanguage.OFF) {
            return@withContext emptyList()
        }
        val safeChunkSize = chunkSize.coerceIn(4, 20)
        val accumulated = ArrayList<DubbedCue>(bounded.size)
        val chunks = bounded.chunked(safeChunkSize)
        var baseIdx = 0

        for (chunk in chunks) {
            val translatedChunk = coroutineScope {
                chunk.mapIndexed { localIdx, cue ->
                    val globalIdx = baseIdx + localIdx
                    async(Dispatchers.IO) {
                        val translated = translateSingleLine(
                            text = cue.text,
                            sourceLang = sourceLang,
                            targetLang = targetLanguage.langCode
                        )
                        DubbedCue(
                            startSec = cue.startSec.coerceAtLeast(0),
                            endSec = cue.endSec.coerceAtLeast(cue.startSec + 1),
                            dubbedText = translated.ifBlank { cue.text },
                            originalText = cue.text,
                            speakerGender = resolveGender(globalIdx, voiceGender)
                        )
                    }
                }.awaitAll()
            }
            baseIdx += chunk.size
            accumulated.addAll(translatedChunk)
            onChunkReady(accumulated.toList(), accumulated.size, bounded.size)
        }
        accumulated.toList()
    }
}
