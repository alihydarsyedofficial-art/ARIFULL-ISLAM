package com.example.util

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.DubbedCue
import com.example.model.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class SubtitleVerticalPos(val id: String, val label: String) {
    BOTTOM("bottom", "Bottom"),
    LOWER_MID("lower_mid", "Mid"),
    TOP("top", "Top");

    companion object {
        fun fromId(raw: String?): SubtitleVerticalPos =
            entries.firstOrNull { it.id == raw } ?: BOTTOM
    }
}

data class SmartCategory(
    val id: String,
    val label: String,
    val keywords: List<String>
)

data class ContinueWatchingEntry(
    val mediaId: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String,
    val sourceName: String,
    val positionSec: Int,
    val durationSec: Int,
    val updatedAtMs: Long
)

data class SeriesEpisodeGroup(
    val key: String,
    val seriesTitle: String,
    val episodes: List<Pair<MediaItem, Int>>
)

data class Batch3PlayerSettings(
    val subtitleFontSizeSp: Float = 14f, // 12..26
    val subtitleColorHex: Long = 0xFFFFFFFFL,
    val subtitleBgOpacity: Float = 0.78f, // 0..0.95
    val subtitlePosition: SubtitleVerticalPos = SubtitleVerticalPos.BOTTOM,
    val nightDimmerPct: Float = 0f, // 0..75
    val warmTintPct: Float = 0f, // 0..45
    val autoHideDelaySec: Int = 4 // 2, 4, 6, or 0 (Never)
)

data class Batch3FeedSettings(
    val smartCategories: List<SmartCategory> = emptyList(),
    val blockedChannels: List<String> = emptyList(),
    val blockedKeywords: List<String> = emptyList(),
    val seriesGroupingEnabled: Boolean = false,
    val searchHistoryPaused: Boolean = false,
    val searchHistory: List<String> = emptyList()
)

object Batch3StudioStore {
    private const val PREFS_NAME = "tricka4if_b3_studio_prefs_v1"
    private const val KEY_PLAYER = "player_settings_json"
    private const val KEY_FEED = "feed_settings_json"
    private const val KEY_CONTINUE = "continue_watching_json"
    private const val MAX_CONTINUE = 24
    private const val MAX_SEARCH = 30

    val AUTO_HIDE_OPTIONS = listOf(2, 4, 6, 0)
    val SUBTITLE_COLOR_PRESETS = listOf(
        "White" to 0xFFFFFFFFL,
        "Yellow" to 0xFFFDE047L,
        "Cyan" to 0xFF67E8F9L,
        "Green" to 0xFF86EFACL
    )

    private val EPISODE_REGEX = Regex(
        """(?:episode|ep\.?|part|পর্ব|s\d+\s*e)\s*[-:#.]?\s*(\d{1,4})""",
        RegexOption.IGNORE_CASE
    )

    fun loadPlayerSettings(context: Context): Batch3PlayerSettings {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PLAYER, null) ?: return@runCatching Batch3PlayerSettings()
            val obj = JSONObject(raw)
            val hide = obj.optInt("autoHideDelaySec", 4).let { if (it in AUTO_HIDE_OPTIONS) it else 4 }
            Batch3PlayerSettings(
                subtitleFontSizeSp = obj.optDouble("subtitleFontSizeSp", 14.0).toFloat().coerceIn(12f, 26f),
                subtitleColorHex = obj.optLong("subtitleColorHex", 0xFFFFFFFFL),
                subtitleBgOpacity = obj.optDouble("subtitleBgOpacity", 0.78).toFloat().coerceIn(0f, 0.95f),
                subtitlePosition = SubtitleVerticalPos.fromId(obj.optString("subtitlePosition", "bottom")),
                nightDimmerPct = obj.optDouble("nightDimmerPct", 0.0).toFloat().coerceIn(0f, 75f),
                warmTintPct = obj.optDouble("warmTintPct", 0.0).toFloat().coerceIn(0f, 45f),
                autoHideDelaySec = hide
            )
        }.getOrDefault(Batch3PlayerSettings())
    }

    fun savePlayerSettings(context: Context, settings: Batch3PlayerSettings) {
        runCatching {
            val obj = JSONObject().apply {
                put("subtitleFontSizeSp", settings.subtitleFontSizeSp.toDouble())
                put("subtitleColorHex", settings.subtitleColorHex)
                put("subtitleBgOpacity", settings.subtitleBgOpacity.toDouble())
                put("subtitlePosition", settings.subtitlePosition.id)
                put("nightDimmerPct", settings.nightDimmerPct.toDouble())
                put("warmTintPct", settings.warmTintPct.toDouble())
                put("autoHideDelaySec", settings.autoHideDelaySec)
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PLAYER, obj.toString())
                .apply()
        }
    }

    fun loadFeedSettings(context: Context): Batch3FeedSettings {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_FEED, null) ?: return@runCatching Batch3FeedSettings()
            val obj = JSONObject(raw)
            val cats = mutableListOf<SmartCategory>()
            obj.optJSONArray("smartCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONObject(i) ?: continue
                    val id = c.optString("id").trim()
                    val label = c.optString("label").trim()
                    val kws = mutableListOf<String>()
                    c.optJSONArray("keywords")?.let { kArr ->
                        for (j in 0 until kArr.length()) {
                            val k = kArr.optString(j).trim()
                            if (k.isNotEmpty()) kws.add(k)
                        }
                    }
                    if (id.isNotEmpty() && label.isNotEmpty() && kws.isNotEmpty()) {
                        cats.add(SmartCategory(id, label, kws))
                    }
                }
            }
            fun readStrList(key: String, max: Int): List<String> {
                val out = mutableListOf<String>()
                obj.optJSONArray(key)?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) out.add(s)
                    }
                }
                return out.take(max)
            }
            Batch3FeedSettings(
                smartCategories = cats.take(20),
                blockedChannels = readStrList("blockedChannels", 100),
                blockedKeywords = readStrList("blockedKeywords", 100),
                seriesGroupingEnabled = obj.optBoolean("seriesGroupingEnabled", false),
                searchHistoryPaused = obj.optBoolean("searchHistoryPaused", false),
                searchHistory = readStrList("searchHistory", MAX_SEARCH)
            )
        }.getOrDefault(Batch3FeedSettings())
    }

    fun saveFeedSettings(context: Context, settings: Batch3FeedSettings) {
        runCatching {
            val catsArr = JSONArray()
            settings.smartCategories.take(20).forEach { c ->
                val kwArr = JSONArray()
                c.keywords.forEach { kwArr.put(it) }
                catsArr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("label", c.label)
                        put("keywords", kwArr)
                    }
                )
            }
            val obj = JSONObject().apply {
                put("smartCategories", catsArr)
                put("blockedChannels", JSONArray(settings.blockedChannels))
                put("blockedKeywords", JSONArray(settings.blockedKeywords))
                put("seriesGroupingEnabled", settings.seriesGroupingEnabled)
                put("searchHistoryPaused", settings.searchHistoryPaused)
                put("searchHistory", JSONArray(settings.searchHistory.take(MAX_SEARCH)))
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FEED, obj.toString())
                .apply()
        }
    }

    fun loadContinueWatching(context: Context): List<ContinueWatchingEntry> {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CONTINUE, null) ?: return@runCatching emptyList()
            val arr = JSONArray(raw)
            val out = mutableListOf<ContinueWatchingEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("mediaId").trim()
                val pos = o.optInt("positionSec", 0)
                if (id.isEmpty() || pos < 5) continue
                out.add(
                    ContinueWatchingEntry(
                        mediaId = id,
                        title = o.optString("title", ""),
                        channel = o.optString("channel", ""),
                        thumbnailUrl = o.optString("thumbnailUrl", ""),
                        sourceName = o.optString("sourceName", "YOUTUBE"),
                        positionSec = pos,
                        durationSec = o.optInt("durationSec", 0).coerceAtLeast(0),
                        updatedAtMs = o.optLong("updatedAtMs", 0L)
                    )
                )
            }
            out.sortedByDescending { it.updatedAtMs }.take(MAX_CONTINUE)
        }.getOrDefault(emptyList())
    }

    fun recordContinueWatching(
        context: Context,
        media: MediaItem,
        positionSec: Int,
        durationSec: Int
    ) {
        val safePos = positionSec.coerceAtLeast(0)
        val safeDur = durationSec.coerceAtLeast(0)
        val existing = loadContinueWatching(context).filterNot { it.mediaId == media.id }
        val isFinished = safeDur > 20 && safePos >= (safeDur * 0.95f)
        val updated = if (isFinished || safePos < 10) {
            existing
        } else {
            listOf(
                ContinueWatchingEntry(
                    mediaId = media.id,
                    title = media.title.take(140),
                    channel = media.channel.take(80),
                    thumbnailUrl = media.thumbnailUrl,
                    sourceName = media.source.name,
                    positionSec = safePos,
                    durationSec = safeDur,
                    updatedAtMs = System.currentTimeMillis()
                )
            ) + existing
        }.take(MAX_CONTINUE)
        persistContinueWatching(context, updated)
    }

    fun removeContinueWatching(context: Context, mediaId: String): List<ContinueWatchingEntry> {
        val updated = loadContinueWatching(context).filterNot { it.mediaId == mediaId }
        persistContinueWatching(context, updated)
        return updated
    }

    private fun persistContinueWatching(context: Context, items: List<ContinueWatchingEntry>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("mediaId", e.mediaId)
                        put("title", e.title)
                        put("channel", e.channel)
                        put("thumbnailUrl", e.thumbnailUrl)
                        put("sourceName", e.sourceName)
                        put("positionSec", e.positionSec)
                        put("durationSec", e.durationSec)
                        put("updatedAtMs", e.updatedAtMs)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CONTINUE, arr.toString())
                .apply()
        }
    }

    fun addSmartCategory(
        context: Context,
        current: Batch3FeedSettings,
        label: String,
        rawKeywords: String
    ): Batch3FeedSettings {
        val cleanLabel = label.trim().take(24)
        val kws = rawKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(8)
        if (cleanLabel.isEmpty() || kws.isEmpty()) return current
        val next = current.copy(
            smartCategories = (current.smartCategories + SmartCategory(UUID.randomUUID().toString().take(8), cleanLabel, kws)).take(20)
        )
        saveFeedSettings(context, next)
        return next
    }

    fun addSearchHistory(
        context: Context,
        current: Batch3FeedSettings,
        query: String
    ): Batch3FeedSettings {
        val q = query.trim()
        if (q.isEmpty() || current.searchHistoryPaused) return current
        val deduped = (listOf(q) + current.searchHistory.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_SEARCH)
        val next = current.copy(searchHistory = deduped)
        saveFeedSettings(context, next)
        return next
    }

    fun filterBlockedItems(items: List<MediaItem>, settings: Batch3FeedSettings): List<MediaItem> {
        val chB = settings.blockedChannels.map { it.lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        val kwB = settings.blockedKeywords.map { it.lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        if (chB.isEmpty() && kwB.isEmpty()) return items
        return items.filter { item ->
            val ch = item.channel.lowercase(Locale.ROOT)
            val title = item.title.lowercase(Locale.ROOT)
            chB.none { ch.contains(it) } && kwB.none { title.contains(it) || ch.contains(it) }
        }
    }

    fun filterBySmartCategory(items: List<MediaItem>, category: SmartCategory?): List<MediaItem> {
        if (category == null || category.keywords.isEmpty()) return items
        val kws = category.keywords.map { it.lowercase(Locale.ROOT).trim() }.filter { it.isNotEmpty() }
        if (kws.isEmpty()) return items
        return items.filter { item ->
            val hay = "${item.title} ${item.channel}".lowercase(Locale.ROOT)
            kws.any { hay.contains(it) }
        }
    }

    fun groupSeriesEpisodes(items: List<MediaItem>): List<SeriesEpisodeGroup> {
        val buckets = LinkedHashMap<String, Pair<String, MutableList<Pair<MediaItem, Int>>>>()
        for (item in items) {
            val match = EPISODE_REGEX.find(item.title) ?: continue
            val epNum = match.groupValues.getOrNull(1)?.toIntOrNull() ?: continue
            if (epNum <= 0) continue
            val prefix = item.title.substring(0, match.range.first)
                .trimEnd(' ', '-', '|', ':', '\u2013', '\u2014', '[', ']', '(', ')')
                .trim()
            val baseTitle = if (prefix.length >= 2) prefix else item.channel.trim()
            if (baseTitle.length < 2) continue
            val key = baseTitle.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            val entry = buckets.getOrPut(key) { baseTitle to mutableListOf() }
            if (entry.second.none { it.first.id == item.id }) {
                entry.second.add(item to epNum)
            }
        }
        return buckets.entries
            .filter { it.value.second.size >= 2 }
            .map { (k, pair) ->
                SeriesEpisodeGroup(
                    key = k,
                    seriesTitle = pair.first,
                    episodes = pair.second.sortedBy { it.second }
                )
            }
            .sortedByDescending { it.episodes.size }
    }

    private fun formatCueTime(sec: Int, sep: Char): String {
        val safe = sec.coerceAtLeast(0)
        val hrs = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d%c000", hrs, mins, secs, sep)
    }

    fun exportSubtitlesToDownloads(
        context: Context,
        videoTitle: String,
        cues: List<DubbedCue>,
        format: String,
        bilingual: Boolean
    ): Result<String> {
        if (cues.isEmpty()) {
            return Result.failure(IllegalStateException("Load captions / Auto-Dub subtitles first."))
        }
        val ext = if (format.equals("vtt", ignoreCase = true)) "vtt" else "srt"
        val sep = if (ext == "vtt") '.' else ','
        val content = buildString {
            if (ext == "vtt") append("WEBVTT\n\n")
            cues.forEachIndexed { idx, cue ->
                val tr = cue.dubbedText.trim()
                val orig = cue.originalText.trim()
                val text = if (bilingual && orig.isNotEmpty() && !orig.equals(tr, ignoreCase = true)) {
                    "$orig\n$tr"
                } else {
                    tr.ifEmpty { orig }
                }
                if (ext == "srt") append("${idx + 1}\n")
                append("${formatCueTime(cue.startSec, sep)} --> ${formatCueTime(cue.endSec.coerceAtLeast(cue.startSec + 1), sep)}\n")
                append("$text\n\n")
            }
        }
        val safeName = videoTitle.replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_').take(36).ifEmpty { "subtitles" }
        val filename = "${safeName}.$ext"
        val mime = if (ext == "vtt") "text/vtt" else "application/x-subrip"

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, filename)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TRICK A4IF TUBE")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.applicationContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create subtitle file.")
                resolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    ?: error("Unable to write subtitle file.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved $filename to Downloads/TRICK A4IF TUBE"
            } else {
                val dir = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: error("Downloads storage unavailable.")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, filename)
                FileOutputStream(file).use { it.write(content.toByteArray(Charsets.UTF_8)) }
                "Saved: ${file.name}"
            }
        }
    }
}
