package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.MediaItem
import com.example.model.MediaSource
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class Batch7AudioSettings(
    val sleepFadeOutEnabled: Boolean = true,
    val duplicateQueueGuard: Boolean = true,
    val autoRestoreQueue: Boolean = true,
    val pitchLockEnabled: Boolean = true,
    val rumbleCutEnabled: Boolean = false,
    val rumbleCutHz: Int = 100,
    val perChannelSpeedMemory: Boolean = true
)

data class CustomEqPreset(
    val id: String,
    val name: String,
    val manualBassStrength: Int,
    val manualVocalBoostMb: Int,
    val loudnessNormalize: Boolean,
    val slowedReverb: Boolean,
    val rumbleCutEnabled: Boolean,
    val rumbleCutHz: Int
)

/**
 * Local-first manager for Batch 7 Advanced Audio & Music Features (#61–#70).
 * Zero broad storage permissions; zero cloud quota usage.
 */
object Batch7AudioManager {
    private const val PREFS_NAME = "tricka4if_b7_audio_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_LIKED = "liked_tracks_json"
    private const val KEY_QUEUE = "saved_queue_json"
    private const val KEY_EQ_PRESETS = "eq_presets_json"
    private const val KEY_LYRICS = "lyrics_notes_json"
    private const val KEY_CHANNEL_SPEEDS = "channel_speeds_json"

    val RUMBLE_CUT_OPTIONS = listOf(80, 100, 120)

    fun loadSettings(context: Context): Batch7AudioSettings {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_SETTINGS, null) ?: return Batch7AudioSettings()
        return runCatching {
            val o = JSONObject(raw)
            val hz = when (o.optInt("rumbleCutHz", 100)) {
                80 -> 80
                120 -> 120
                else -> 100
            }
            Batch7AudioSettings(
                sleepFadeOutEnabled = o.optBoolean("sleepFadeOutEnabled", true),
                duplicateQueueGuard = o.optBoolean("duplicateQueueGuard", true),
                autoRestoreQueue = o.optBoolean("autoRestoreQueue", true),
                pitchLockEnabled = o.optBoolean("pitchLockEnabled", true),
                rumbleCutEnabled = o.optBoolean("rumbleCutEnabled", false),
                rumbleCutHz = hz,
                perChannelSpeedMemory = o.optBoolean("perChannelSpeedMemory", true)
            )
        }.getOrDefault(Batch7AudioSettings())
    }

    fun saveSettings(context: Context, settings: Batch7AudioSettings): Batch7AudioSettings {
        val safeHz = when (settings.rumbleCutHz) {
            80, 120 -> settings.rumbleCutHz
            else -> 100
        }
        val safe = settings.copy(rumbleCutHz = safeHz)
        val obj = JSONObject().apply {
            put("sleepFadeOutEnabled", safe.sleepFadeOutEnabled)
            put("duplicateQueueGuard", safe.duplicateQueueGuard)
            put("autoRestoreQueue", safe.autoRestoreQueue)
            put("pitchLockEnabled", safe.pitchLockEnabled)
            put("rumbleCutEnabled", safe.rumbleCutEnabled)
            put("rumbleCutHz", safe.rumbleCutHz)
            put("perChannelSpeedMemory", safe.perChannelSpeedMemory)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, obj.toString())
            .apply()
        return safe
    }

    /** #61 Zero-permission MediaItem builder from Android SAF OpenDocument URI. */
    fun buildMediaItemFromLocalUri(context: Context, uri: Uri): MediaItem {
        val cr = context.contentResolver
        val mime = cr.getType(uri).orEmpty().ifBlank { "audio/mpeg" }
        var displayName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
            }
        }
        val cleanTitle = displayName.substringBeforeLast('.').ifBlank { "Local Media" }
        return MediaItem(
            id = "local_${uri.toString().hashCode().toUInt()}",
            title = cleanTitle,
            channel = "Local Device",
            durationSec = 0L,
            durationText = "",
            viewsText = "",
            thumbnailUrl = "",
            source = MediaSource.DIRECT_STREAM,
            streamUrl = uri.toString(),
            localFilePath = uri.toString(),
            mimeType = mime
        )
    }

    /** #62 Smooth linear fade-out multiplier over final 30s of Sleep Timer. */
    fun computeSleepFadeMultiplier(enabled: Boolean, remainingSec: Int?): Float {
        if (!enabled || remainingSec == null) return 1f
        if (remainingSec <= 0) return 0.02f
        if (remainingSec > 30) return 1f
        return (remainingSec / 30f).coerceIn(0.02f, 1f)
    }

    /** #63 Liked Songs/Tracks store & real shuffle mix. */
    fun loadLikedTracks(context: Context): List<MediaItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIKED, null) ?: return emptyList()
        return parseCompactMediaArray(raw)
    }

    fun isTrackLiked(context: Context, id: String): Boolean =
        id.isNotBlank() && loadLikedTracks(context).any { it.id == id }

    fun toggleLikedTrack(context: Context, item: MediaItem): Pair<Boolean, List<MediaItem>> {
        val existing = loadLikedTracks(context)
        val already = existing.any { it.id == item.id }
        val next = if (already) {
            existing.filterNot { it.id == item.id }
        } else {
            (listOf(item) + existing).take(250)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIKED, encodeCompactMediaArray(next))
            .apply()
        return (!already) to next
    }

    /** #65 Persist & restore active Up Next Queue locally. */
    fun saveQueue(context: Context, items: List<MediaItem>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUEUE, encodeCompactMediaArray(items.take(60)))
            .apply()
    }

    fun loadQueue(context: Context): List<MediaItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_QUEUE, null) ?: return emptyList()
        return parseCompactMediaArray(raw)
    }

    private fun encodeCompactMediaArray(items: List<MediaItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("channel", item.channel)
                put("durationSec", item.durationSec)
                put("durationText", item.durationText)
                put("viewsText", item.viewsText)
                put("thumbnailUrl", item.thumbnailUrl)
                put("source", if (item.source == MediaSource.YOUTUBE) "YOUTUBE" else "DIRECT_STREAM")
            })
        }
        return arr.toString()
    }

    private fun parseCompactMediaArray(raw: String): List<MediaItem> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val title = o.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                add(
                    MediaItem(
                        id = id,
                        title = title,
                        channel = o.optString("channel"),
                        durationSec = o.optLong("durationSec", 0L),
                        durationText = o.optString("durationText"),
                        viewsText = o.optString("viewsText"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        source = MediaSource.YOUTUBE
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    /** #66 Custom EQ Preset Saver. */
    fun loadCustomEqPresets(context: Context): List<CustomEqPreset> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EQ_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    add(
                        CustomEqPreset(
                            id = id,
                            name = name,
                            manualBassStrength = o.optInt("manualBassStrength", 0).coerceIn(0, 1000),
                            manualVocalBoostMb = o.optInt("manualVocalBoostMb", 0).coerceIn(0, 1500),
                            loudnessNormalize = o.optBoolean("loudnessNormalize", false),
                            slowedReverb = o.optBoolean("slowedReverb", false),
                            rumbleCutEnabled = o.optBoolean("rumbleCutEnabled", false),
                            rumbleCutHz = o.optInt("rumbleCutHz", 100)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomEqPreset(context: Context, preset: CustomEqPreset): List<CustomEqPreset> {
        val cleanName = preset.name.trim().take(32)
        if (cleanName.isBlank()) return loadCustomEqPresets(context)
        val entry = preset.copy(
            id = "eq_${System.currentTimeMillis()}_${(100..999).random()}",
            name = cleanName
        )
        val next = (listOf(entry) + loadCustomEqPresets(context).filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }).take(30)
        persistEqPresets(context, next)
        return next
    }

    fun deleteCustomEqPreset(context: Context, presetId: String): List<CustomEqPreset> {
        val next = loadCustomEqPresets(context).filterNot { it.id == presetId }
        persistEqPresets(context, next)
        return next
    }

    private fun persistEqPresets(context: Context, list: List<CustomEqPreset>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("manualBassStrength", p.manualBassStrength)
                put("manualVocalBoostMb", p.manualVocalBoostMb)
                put("loudnessNormalize", p.loudnessNormalize)
                put("slowedReverb", p.slowedReverb)
                put("rumbleCutEnabled", p.rumbleCutEnabled)
                put("rumbleCutHz", p.rumbleCutHz)
            })
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EQ_PRESETS, arr.toString())
            .apply()
    }

    /** #69 Per-video manual Lyrics / Study Notes editor. */
    fun loadLyricsNote(context: Context, videoId: String): String {
        if (videoId.isBlank()) return ""
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LYRICS, null) ?: return ""
        return runCatching { JSONObject(raw).optString(videoId, "") }.getOrDefault("")
    }

    fun saveLyricsNote(context: Context, videoId: String, text: String) {
        if (videoId.isBlank()) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(sp.getString(KEY_LYRICS, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        if (text.trim().isEmpty()) map.remove(videoId) else map.put(videoId, text.take(15_000))
        trimKeys(map, 150)
        sp.edit().putString(KEY_LYRICS, map.toString()).apply()
    }

    /** #70 Per-Channel Playback Speed Memory. */
    private fun normChannel(ch: String): String =
        ch.trim().lowercase().replace(Regex("\\s+"), " ")

    fun getSavedSpeedForChannel(context: Context, channel: String): Float? {
        val key = normChannel(channel)
        if (key.isBlank()) return null
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL_SPEEDS, null) ?: return null
        return runCatching {
            val map = JSONObject(raw)
            if (!map.has(key)) return@runCatching null
            val v = map.optDouble(key, Double.NaN).toFloat()
            if (v.isFinite() && v in 0.25f..3.0f) v else null
        }.getOrNull()
    }

    fun saveSpeedForChannel(context: Context, channel: String, speed: Float?) {
        val key = normChannel(channel)
        if (key.isBlank()) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(sp.getString(KEY_CHANNEL_SPEEDS, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        if (speed == null || !speed.isFinite() || speed !in 0.25f..3.0f) {
            map.remove(key)
        } else {
            map.put(key, ((speed * 100f).roundToInt() / 100f).toDouble())
        }
        trimKeys(map, 200)
        sp.edit().putString(KEY_CHANNEL_SPEEDS, map.toString()).apply()
    }

    private fun trimKeys(map: JSONObject, maxEntries: Int) {
        val keys = mutableListOf<String>()
        val it = map.keys()
        while (it.hasNext()) keys.add(it.next())
        if (keys.size > maxEntries) keys.take(keys.size - maxEntries).forEach { map.remove(it) }
    }
}
