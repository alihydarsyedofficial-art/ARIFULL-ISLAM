package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.example.model.DubbedCue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

enum class Batch1AspectMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill"),
    ZOOM("zoom", "Zoom"),
    RATIO_16_9("16_9", "16:9");

    companion object {
        fun fromId(raw: String?): Batch1AspectMode {
            return entries.firstOrNull { it.id == raw } ?: FIT
        }
    }
}

enum class RepeatEndAction {
    REPEAT,
    STOP,
    NEXT
}

data class Batch1PlayerSettings(
    val doubleTapSeekSec: Int = 10,
    val aspectMode: Batch1AspectMode = Batch1AspectMode.FIT,
    val repeatTargetCount: Int = 1, // 1 = play once, 0 = infinite loop, 3/5/7/10 = repeat count
    val autoSkipSilence: Boolean = false,
    val autoplayCountdownEnabled: Boolean = false,
    val videoBrightness: Float = 1f,
    val videoContrast: Float = 1f,
    val videoSaturation: Float = 1f
) {
    val hasColorAdjustments: Boolean
        get() = kotlin.math.abs(videoBrightness - 1f) > 0.01f ||
            kotlin.math.abs(videoContrast - 1f) > 0.01f ||
            kotlin.math.abs(videoSaturation - 1f) > 0.01f
}

data class TimestampBookmark(
    val id: String,
    val videoId: String,
    val videoTitle: String,
    val timeSec: Int,
    val note: String,
    val createdAtMs: Long
)

data class DialogueSearchMatch(
    val startSec: Int,
    val endSec: Int,
    val text: String,
    val secondaryText: String = ""
)

object Batch1PlayerStore {
    private const val PREFS_NAME = "tricka4if_b1_player_prefs_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_BOOKMARKS = "bookmarks_json"
    private const val MAX_BOOKMARKS = 200

    val DOUBLE_TAP_OPTIONS = listOf(5, 10, 15, 30)
    val REPEAT_OPTIONS = listOf(1, 3, 5, 7, 10, 0) // 0 represents infinite

    fun loadSettings(context: Context): Batch1PlayerSettings {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_SETTINGS, null) ?: return@runCatching Batch1PlayerSettings()
            val obj = JSONObject(raw)
            val dt = obj.optInt("doubleTapSeekSec", 10).let { if (it in DOUBLE_TAP_OPTIONS) it else 10 }
            val rep = obj.optInt("repeatTargetCount", 1).let { if (it in REPEAT_OPTIONS) it else 1 }
            Batch1PlayerSettings(
                doubleTapSeekSec = dt,
                aspectMode = Batch1AspectMode.fromId(obj.optString("aspectMode", "fit")),
                repeatTargetCount = rep,
                autoSkipSilence = obj.optBoolean("autoSkipSilence", false),
                autoplayCountdownEnabled = obj.optBoolean("autoplayCountdownEnabled", false),
                videoBrightness = obj.optDouble("videoBrightness", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                videoContrast = obj.optDouble("videoContrast", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                videoSaturation = obj.optDouble("videoSaturation", 1.0).toFloat().coerceIn(0f, 2f)
            )
        }.getOrDefault(Batch1PlayerSettings())
    }

    fun saveSettings(context: Context, settings: Batch1PlayerSettings) {
        runCatching {
            val obj = JSONObject().apply {
                put("doubleTapSeekSec", settings.doubleTapSeekSec)
                put("aspectMode", settings.aspectMode.id)
                put("repeatTargetCount", settings.repeatTargetCount)
                put("autoSkipSilence", settings.autoSkipSilence)
                put("autoplayCountdownEnabled", settings.autoplayCountdownEnabled)
                put("videoBrightness", settings.videoBrightness.toDouble())
                put("videoContrast", settings.videoContrast.toDouble())
                put("videoSaturation", settings.videoSaturation.toDouble())
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS, obj.toString())
                .apply()
        }
    }

    fun loadBookmarks(context: Context): List<TimestampBookmark> {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return@runCatching emptyList()
            val arr = JSONArray(raw)
            val out = mutableListOf<TimestampBookmark>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val videoId = obj.optString("videoId").trim()
                if (id.isEmpty() || videoId.isEmpty()) continue
                out.add(
                    TimestampBookmark(
                        id = id,
                        videoId = videoId,
                        videoTitle = obj.optString("videoTitle", ""),
                        timeSec = obj.optInt("timeSec", 0).coerceAtLeast(0),
                        note = obj.optString("note", ""),
                        createdAtMs = obj.optLong("createdAtMs", 0L)
                    )
                )
            }
            out.sortedBy { it.timeSec }
        }.getOrDefault(emptyList())
    }

    fun addBookmark(
        context: Context,
        videoId: String,
        videoTitle: String,
        timeSec: Int,
        note: String
    ): List<TimestampBookmark> {
        val current = loadBookmarks(context).toMutableList()
        val cleanedNote = note.trim().take(180)
        current.add(
            0,
            TimestampBookmark(
                id = UUID.randomUUID().toString().take(12),
                videoId = videoId,
                videoTitle = videoTitle.take(120),
                timeSec = timeSec.coerceAtLeast(0),
                note = cleanedNote,
                createdAtMs = System.currentTimeMillis()
            )
        )
        val trimmed = current.take(MAX_BOOKMARKS)
        persistBookmarks(context, trimmed)
        return trimmed.sortedBy { it.timeSec }
    }

    fun deleteBookmark(context: Context, id: String): List<TimestampBookmark> {
        val updated = loadBookmarks(context).filterNot { it.id == id }
        persistBookmarks(context, updated)
        return updated.sortedBy { it.timeSec }
    }

    private fun persistBookmarks(context: Context, items: List<TimestampBookmark>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { b ->
                arr.put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("videoId", b.videoId)
                        put("videoTitle", b.videoTitle)
                        put("timeSec", b.timeSec)
                        put("note", b.note)
                        put("createdAtMs", b.createdAtMs)
                    }
                )
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BOOKMARKS, arr.toString())
                .apply()
        }
    }

    fun formatTimestamp(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        val hrs = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatRepeatLabel(target: Int): String {
        return if (target == 0) "∞" else "${target}x"
    }

    fun resolveEndedRepeatAction(completedCount: Int, targetCount: Int): RepeatEndAction {
        if (targetCount == 0) return RepeatEndAction.REPEAT
        if (targetCount <= 1) return RepeatEndAction.NEXT
        return if (completedCount < targetCount) RepeatEndAction.REPEAT else RepeatEndAction.STOP
    }

    fun filterCuesByQuery(cues: List<DubbedCue>, query: String): List<DialogueSearchMatch> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty() || cues.isEmpty()) return emptyList()
        val results = mutableListOf<DialogueSearchMatch>()
        for (cue in cues) {
            val primary = cue.dubbedText.ifBlank { cue.originalText }
            val secondary = if (cue.originalText.isNotBlank() && cue.originalText != primary) {
                cue.originalText
            } else {
                ""
            }
            if (primary.lowercase(Locale.ROOT).contains(q) || secondary.lowercase(Locale.ROOT).contains(q)) {
                results.add(
                    DialogueSearchMatch(
                        startSec = cue.startSec.coerceAtLeast(0),
                        endSec = cue.endSec.coerceAtLeast(cue.startSec),
                        text = primary,
                        secondaryText = secondary
                    )
                )
            }
            if (results.size >= 40) break
        }
        return results
    }

    /**
     * Applies real brightness / contrast / saturation ColorMatrix via RenderEffect on Android 12+ (API 31).
     * Returns false on older API levels where hardware View RenderEffect is unavailable.
     */
    fun applyColorFilterToView(
        view: View?,
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): Boolean {
        if (view == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val b = brightness.coerceIn(0.5f, 1.8f)
        val c = contrast.coerceIn(0.5f, 1.8f)
        val s = saturation.coerceIn(0f, 2f)
        val hasChange = kotlin.math.abs(b - 1f) > 0.01f ||
            kotlin.math.abs(c - 1f) > 0.01f ||
            kotlin.math.abs(s - 1f) > 0.01f
        if (!hasChange) {
            view.setRenderEffect(null)
            return true
        }
        val satMatrix = ColorMatrix().apply { setSaturation(s) }
        val translate = (-0.5f * c + 0.5f) * 255f + (b - 1f) * 100f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(bcMatrix)
        view.setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(satMatrix)))
        return true
    }

    /**
     * Captures a real video frame from a direct TextureView or SurfaceView (PixelCopy API 24+).
     * Saves PNG into Pictures/TRICK A4IF TUBE via MediaStore (API 29+) or app-specific Pictures directory.
     */
    suspend fun captureAndSaveFrame(
        context: Context,
        surfaceHostView: View?,
        videoTitle: String
    ): Result<String> {
        val targetView = findVideoSurfaceView(surfaceHostView)
            ?: return Result.failure(IllegalStateException("Direct video frame unavailable on embedded stream."))

        val bitmap: Bitmap = when (targetView) {
            is TextureView -> {
                targetView.bitmap
                    ?: return Result.failure(IllegalStateException("Video surface frame is not ready yet."))
            }
            is SurfaceView -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    return Result.failure(IllegalStateException("Frame capture requires Android 7.0+ on this stream."))
                }
                if (targetView.width <= 0 || targetView.height <= 0 || !targetView.holder.surface.isValid) {
                    return Result.failure(IllegalStateException("Video surface is not ready yet."))
                }
                val bmp = Bitmap.createBitmap(targetView.width, targetView.height, Bitmap.Config.ARGB_8888)
                val copyCode = suspendCancellableCoroutine<Int> { cont ->
                    runCatching {
                        PixelCopy.request(
                            targetView,
                            bmp,
                            { resultCode ->
                                if (cont.isActive) cont.resume(resultCode)
                            },
                            Handler(Looper.getMainLooper())
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                    }
                }
                if (copyCode != PixelCopy.SUCCESS) {
                    bmp.recycle()
                    return Result.failure(IllegalStateException("Frame capture blocked by stream DRM or GPU surface."))
                }
                bmp
            }
            else -> return Result.failure(IllegalStateException("Unsupported video surface."))
        }

        val safeName = videoTitle.replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_').take(36).ifEmpty { "frame" }
        val filename = "${safeName}_${System.currentTimeMillis()}.png"

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/TRICK A4IF TUBE")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.applicationContext.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create image entry.")
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG compression failed." }
                } ?: error("Unable to open image output stream.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved to Pictures/TRICK A4IF TUBE"
            } else {
                val dir = File(context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "snapshots")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, filename)
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG compression failed." }
                }
                "Saved: ${file.name}"
            }
        }.also {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun findVideoSurfaceView(root: View?): View? {
        if (root == null) return null
        if (root is TextureView || root is SurfaceView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findVideoSurfaceView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
