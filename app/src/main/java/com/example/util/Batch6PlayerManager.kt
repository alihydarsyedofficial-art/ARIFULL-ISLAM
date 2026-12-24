package com.example.util

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ManualRotationLock(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    PORTRAIT("portrait", "Portrait"),
    LANDSCAPE("landscape", "Landscape");

    companion object {
        fun fromId(raw: String?): ManualRotationLock =
            entries.firstOrNull { it.id == raw } ?: AUTO
    }
}

data class Batch6PlayerSettings(
    val holdTo2xEnabled: Boolean = true,
    val customSpeedSteps: List<Float> = DEFAULT_SPEED_STEPS,
    val rotationLock: ManualRotationLock = ManualRotationLock.AUTO,
    val storyboardPreviewEnabled: Boolean = true,
    val volumeStepPct: Int = 5,
    val ambientGlowEnabled: Boolean = true
) {
    companion object {
        val DEFAULT_SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}

data class TrackTrim(
    val introSec: Int = 0,
    val outroSec: Int = 0
)

data class AbClipBookmark(
    val id: String,
    val videoId: String,
    val videoTitle: String,
    val channel: String,
    val thumbnailUrl: String,
    val startSec: Int,
    val endSec: Int,
    val label: String,
    val createdAt: Long
)

/**
 * Local-first manager for Batch 6 Advanced Player & Viewing Features (#51–#60).
 * Stores all preferences, per-track trims, pasted chapters, and A-B clip bookmarks locally.
 */
object Batch6PlayerManager {
    private const val PREFS_NAME = "tricka4if_b6_player_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_TRIMS = "trims_json"
    private const val KEY_CHAPTERS = "chapters_json"
    private const val KEY_CLIPS = "ab_clips_json"

    val VOLUME_STEPS = listOf(1, 5, 10)

    fun normalizeSpeedSteps(raw: List<Float>): List<Float> {
        val cleaned = raw
            .filter { it.isFinite() && it in 0.25f..3.0f }
            .map { (it * 100f).roundToInt() / 100f }
            .distinct()
            .sorted()
            .take(12)
        return if (cleaned.isNotEmpty()) cleaned else Batch6PlayerSettings.DEFAULT_SPEED_STEPS
    }

    fun loadSettings(context: Context): Batch6PlayerSettings {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_SETTINGS, null) ?: return Batch6PlayerSettings()
        return runCatching {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("customSpeedSteps")
            val steps = if (arr != null) {
                buildList {
                    for (i in 0 until arr.length()) {
                        val v = arr.optDouble(i, Double.NaN)
                        if (!v.isNaN()) add(v.toFloat())
                    }
                }
            } else {
                Batch6PlayerSettings.DEFAULT_SPEED_STEPS
            }
            val volStep = when (obj.optInt("volumeStepPct", 5)) {
                1 -> 1
                10 -> 10
                else -> 5
            }
            Batch6PlayerSettings(
                holdTo2xEnabled = obj.optBoolean("holdTo2xEnabled", true),
                customSpeedSteps = normalizeSpeedSteps(steps),
                rotationLock = ManualRotationLock.fromId(obj.optString("rotationLock", "auto")),
                storyboardPreviewEnabled = obj.optBoolean("storyboardPreviewEnabled", true),
                volumeStepPct = volStep,
                ambientGlowEnabled = obj.optBoolean("ambientGlowEnabled", true)
            )
        }.getOrDefault(Batch6PlayerSettings())
    }

    fun saveSettings(context: Context, settings: Batch6PlayerSettings): Batch6PlayerSettings {
        val safe = settings.copy(customSpeedSteps = normalizeSpeedSteps(settings.customSpeedSteps))
        val obj = JSONObject().apply {
            put("holdTo2xEnabled", safe.holdTo2xEnabled)
            put("customSpeedSteps", JSONArray().apply {
                safe.customSpeedSteps.forEach { put(it.toDouble()) }
            })
            put("rotationLock", safe.rotationLock.id)
            put("storyboardPreviewEnabled", safe.storyboardPreviewEnabled)
            put("volumeStepPct", safe.volumeStepPct)
            put("ambientGlowEnabled", safe.ambientGlowEnabled)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, obj.toString())
            .apply()
        return safe
    }

    /** #53 Apply explicit manual orientation lock on Android Activity. */
    fun applyRotationLock(activity: Activity?, lock: ManualRotationLock, fullscreenOverride: Boolean) {
        activity ?: return
        if (fullscreenOverride) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            return
        }
        activity.requestedOrientation = when (lock) {
            ManualRotationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ManualRotationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ManualRotationLock.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    /** #55 Per-track user-configured Intro / Outro trim seconds (zero SponsorBlock). */
    fun loadTrackTrim(context: Context, videoId: String): TrackTrim {
        if (videoId.isBlank()) return TrackTrim()
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_TRIMS, null) ?: return TrackTrim()
        return runCatching {
            val map = JSONObject(raw)
            val entry = map.optJSONObject(videoId) ?: return TrackTrim()
            TrackTrim(
                introSec = entry.optInt("introSec", 0).coerceAtLeast(0),
                outroSec = entry.optInt("outroSec", 0).coerceAtLeast(0)
            )
        }.getOrDefault(TrackTrim())
    }

    fun saveTrackTrim(context: Context, videoId: String, trim: TrackTrim): TrackTrim {
        val safe = TrackTrim(trim.introSec.coerceAtLeast(0), trim.outroSec.coerceAtLeast(0))
        if (videoId.isBlank()) return safe
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(sp.getString(KEY_TRIMS, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        if (safe.introSec == 0 && safe.outroSec == 0) {
            map.remove(videoId)
        } else {
            map.put(videoId, JSONObject().apply {
                put("introSec", safe.introSec)
                put("outroSec", safe.outroSec)
            })
        }
        trimJsonObject(map, 300)
        sp.edit().putString(KEY_TRIMS, map.toString()).apply()
        return safe
    }

    /** #58 Locally stored user-pasted chapter text parsed via real VideoChaptersParser. */
    fun loadChaptersText(context: Context, videoId: String): String {
        if (videoId.isBlank()) return ""
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_CHAPTERS, null) ?: return ""
        return runCatching { JSONObject(raw).optString(videoId, "") }.getOrDefault("")
    }

    fun saveChaptersText(context: Context, videoId: String, text: String): List<VideoChapter> {
        if (videoId.isBlank()) return emptyList()
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(sp.getString(KEY_CHAPTERS, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            map.remove(videoId)
        } else {
            map.put(videoId, trimmed.take(15_000))
        }
        trimJsonObject(map, 120)
        sp.edit().putString(KEY_CHAPTERS, map.toString()).apply()
        return VideoChaptersParser.parse(trimmed)
    }

    /** #59 Reusable A-B loop clip bookmarks stored locally. */
    fun loadAbClips(context: Context, videoId: String? = null): List<AbClipBookmark> {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_CLIPS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val startSec = o.optInt("startSec", 0)
                    val endSec = o.optInt("endSec", 0)
                    if (endSec <= startSec) continue
                    val item = AbClipBookmark(
                        id = o.optString("id"),
                        videoId = o.optString("videoId"),
                        videoTitle = o.optString("videoTitle"),
                        channel = o.optString("channel"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        startSec = startSec,
                        endSec = endSec,
                        label = o.optString("label"),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                    if (videoId == null || item.videoId == videoId) add(item)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addAbClip(
        context: Context,
        videoId: String,
        videoTitle: String,
        channel: String,
        thumbnailUrl: String,
        startSec: Int,
        endSec: Int,
        label: String
    ): List<AbClipBookmark> {
        val safeStart = startSec.coerceAtLeast(0)
        val safeEnd = endSec.coerceAtLeast(safeStart + 1)
        val safeLabel = label.trim().ifEmpty {
            "Clip ${VideoChapter.formatTimestamp(safeStart)}–${VideoChapter.formatTimestamp(safeEnd)}"
        }
        val newClip = AbClipBookmark(
            id = "clip_${System.currentTimeMillis()}_${(100..999).random()}",
            videoId = videoId,
            videoTitle = videoTitle,
            channel = channel,
            thumbnailUrl = thumbnailUrl,
            startSec = safeStart,
            endSec = safeEnd,
            label = safeLabel,
            createdAt = System.currentTimeMillis()
        )
        val all = (listOf(newClip) + loadAbClips(context)).take(150)
        persistAbClips(context, all)
        return all
    }

    fun removeAbClip(context: Context, clipId: String): List<AbClipBookmark> {
        val next = loadAbClips(context).filterNot { it.id == clipId }
        persistAbClips(context, next)
        return next
    }

    private fun persistAbClips(context: Context, list: List<AbClipBookmark>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("videoId", c.videoId)
                put("videoTitle", c.videoTitle)
                put("channel", c.channel)
                put("thumbnailUrl", c.thumbnailUrl)
                put("startSec", c.startSec)
                put("endSec", c.endSec)
                put("label", c.label)
                put("createdAt", c.createdAt)
            })
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLIPS, arr.toString())
            .apply()
    }

    /** #54 Extract real video frame thumbnail for direct/local video scrubbing preview. */
    suspend fun grabStoryboardFrame(
        context: Context,
        streamUrl: String,
        positionMs: Long
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (streamUrl.isBlank()) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            if (streamUrl.startsWith("content://") || streamUrl.startsWith("file://")) {
                retriever.setDataSource(context.applicationContext, Uri.parse(streamUrl))
            } else if (streamUrl.startsWith("https://")) {
                retriever.setDataSource(streamUrl, emptyMap())
            } else {
                return@withContext null
            }
            val raw = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: return@withContext null
            val targetW = 192
            val targetH = ((raw.height.toFloat() / raw.width.coerceAtLeast(1)) * targetW)
                .roundToInt().coerceIn(72, 160)
            Bitmap.createScaledBitmap(raw, targetW, targetH, true).also {
                if (it !== raw) raw.recycle()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** #60 Sample dominant ambient glow color from video thumbnail on IO dispatcher. */
    suspend fun sampleAmbientColorArgb(thumbnailUrl: String): Int? = withContext(Dispatchers.IO) {
        if (!thumbnailUrl.startsWith("https://")) return@withContext null
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(thumbnailUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext null
            val small = Bitmap.createScaledBitmap(bmp, 12, 12, true)
            var r = 0.0
            var g = 0.0
            var b = 0.0
            var wSum = 0.0
            for (y in 0 until small.height) {
                for (x in 0 until small.width) {
                    val px = small.getPixel(x, y)
                    val pr = AndroidColor.red(px)
                    val pg = AndroidColor.green(px)
                    val pb = AndroidColor.blue(px)
                    val maxC = max(pr, max(pg, pb))
                    val minC = min(pr, min(pg, pb))
                    val w = 1.0 + (maxC - minC) / 96.0
                    r += pr * w
                    g += pg * w
                    b += pb * w
                    wSum += w
                }
            }
            if (small !== bmp) small.recycle()
            bmp.recycle()
            if (wSum <= 0.0) return@withContext null
            AndroidColor.rgb(
                (r / wSum).roundToInt().coerceIn(28, 220),
                (g / wSum).roundToInt().coerceIn(24, 210),
                (b / wSum).roundToInt().coerceIn(32, 230)
            )
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun trimJsonObject(map: JSONObject, maxEntries: Int) {
        val keys = mutableListOf<String>()
        val it = map.keys()
        while (it.hasNext()) keys.add(it.next())
        if (keys.size > maxEntries) {
            keys.take(keys.size - maxEntries).forEach { map.remove(it) }
        }
    }
}
