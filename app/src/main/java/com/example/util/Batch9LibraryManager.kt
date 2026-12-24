package com.example.util

import android.content.Context
import com.example.data.OfflineMediaEntity
import com.example.data.WatchHistoryEntity
import com.example.model.MediaItem
import com.example.model.MediaSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmartPlaylistRule(
    val id: String,
    val name: String,
    val keyword: String,
    val maxDurationMin: Int = 0,
    val minStars: Int = 0
)

data class VideoRatingNote(
    val stars: Int,
    val note: String,
    val updatedAtMs: Long
)

data class OfflineIntegrityEntry(
    val sha256: String,
    val sizeBytes: Long,
    val recordedAtMs: Long
)

data class Batch9LibrarySettings(
    val watchLaterMaxDays: Int = 30,
    val queueAddedAtMs: Map<String, Long> = emptyMap(),
    val smartPlaylists: List<SmartPlaylistRule> = emptyList(),
    val ratings: Map<String, VideoRatingNote> = emptyMap(),
    val offlineHashes: Map<String, OfflineIntegrityEntry> = emptyMap()
)

data class IntegrityCheckSummary(
    val updatedSettings: Batch9LibrarySettings,
    val matched: Int,
    val recorded: Int,
    val mismatchedIds: List<String>,
    val missingIds: List<String>
)

data class HistoryDayGroup(
    val dateKey: String,
    val entries: List<WatchHistoryEntity>
)

object Batch9LibraryManager {
    private const val PREFS_NAME = "tricka4if_b9_library_v1"
    private const val KEY_JSON = "settings_json"

    fun loadSettings(context: Context): Batch9LibrarySettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return Batch9LibrarySettings()
        return runCatching {
            val obj = JSONObject(raw)
            val maxDays = obj.optInt("watchLaterMaxDays", 30).coerceIn(1, 365)

            val qMap = mutableMapOf<String, Long>()
            obj.optJSONObject("queueAddedAtMs")?.let { qo ->
                qo.keys().forEach { k -> qMap[k] = qo.optLong(k, 0L) }
            }

            val rules = mutableListOf<SmartPlaylistRule>()
            obj.optJSONArray("smartPlaylists")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    rules.add(
                        SmartPlaylistRule(
                            id = r.optString("id"),
                            name = r.optString("name"),
                            keyword = r.optString("keyword"),
                            maxDurationMin = r.optInt("maxDurationMin", 0),
                            minStars = r.optInt("minStars", 0)
                        )
                    )
                }
            }

            val ratings = mutableMapOf<String, VideoRatingNote>()
            obj.optJSONObject("ratings")?.let { ro ->
                ro.keys().forEach { k ->
                    val entry = ro.optJSONObject(k) ?: return@forEach
                    ratings[k] = VideoRatingNote(
                        stars = entry.optInt("stars", 1).coerceIn(1, 5),
                        note = entry.optString("note", ""),
                        updatedAtMs = entry.optLong("updatedAtMs", 0L)
                    )
                }
            }

            val hashes = mutableMapOf<String, OfflineIntegrityEntry>()
            obj.optJSONObject("offlineHashes")?.let { ho ->
                ho.keys().forEach { k ->
                    val entry = ho.optJSONObject(k) ?: return@forEach
                    hashes[k] = OfflineIntegrityEntry(
                        sha256 = entry.optString("sha256", ""),
                        sizeBytes = entry.optLong("sizeBytes", 0L),
                        recordedAtMs = entry.optLong("recordedAtMs", 0L)
                    )
                }
            }

            Batch9LibrarySettings(
                watchLaterMaxDays = maxDays,
                queueAddedAtMs = qMap,
                smartPlaylists = rules.take(30),
                ratings = ratings,
                offlineHashes = hashes
            )
        }.getOrDefault(Batch9LibrarySettings())
    }

    fun saveSettings(context: Context, settings: Batch9LibrarySettings) {
        val obj = JSONObject().apply {
            put("watchLaterMaxDays", settings.watchLaterMaxDays.coerceIn(1, 365))
            put("queueAddedAtMs", JSONObject().apply {
                settings.queueAddedAtMs.forEach { (k, v) -> put(k, v) }
            })
            put("smartPlaylists", JSONArray().apply {
                settings.smartPlaylists.take(30).forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("name", r.name)
                        put("keyword", r.keyword)
                        put("maxDurationMin", r.maxDurationMin)
                        put("minStars", r.minStars)
                    })
                }
            })
            put("ratings", JSONObject().apply {
                settings.ratings.forEach { (k, v) ->
                    put(k, JSONObject().apply {
                        put("stars", v.stars)
                        put("note", v.note)
                        put("updatedAtMs", v.updatedAtMs)
                    })
                }
            })
            put("offlineHashes", JSONObject().apply {
                settings.offlineHashes.forEach { (k, v) ->
                    put(k, JSONObject().apply {
                        put("sha256", v.sha256)
                        put("sizeBytes", v.sizeBytes)
                        put("recordedAtMs", v.recordedAtMs)
                    })
                }
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, obj.toString())
            .apply()
    }

    /** #82 Reorder helper */
    fun <T> moveItem(list: List<T>, fromIdx: Int, toIdx: Int): List<T> {
        if (fromIdx == toIdx || fromIdx !in list.indices || toIdx !in list.indices) return list
        val copy = list.toMutableList()
        val moved = copy.removeAt(fromIdx)
        copy.add(toIdx, moved)
        return copy
    }

    /** #83 Watch Later Cleanup Reminder */
    fun syncQueueTimestamps(
        context: Context,
        settings: Batch9LibrarySettings,
        queue: List<MediaItem>,
        nowMs: Long = System.currentTimeMillis()
    ): Batch9LibrarySettings {
        val activeIds = queue.map { it.id }.toSet()
        val nextMap = settings.queueAddedAtMs.filterKeys { it in activeIds }.toMutableMap()
        var changed = nextMap.size != settings.queueAddedAtMs.size
        queue.forEach { item ->
            if (item.id !in nextMap) {
                nextMap[item.id] = nowMs
                changed = true
            }
        }
        if (!changed) return settings
        return settings.copy(queueAddedAtMs = nextMap).also { saveSettings(context, it) }
    }

    fun getStaleQueueIds(
        queue: List<MediaItem>,
        settings: Batch9LibrarySettings,
        nowMs: Long = System.currentTimeMillis()
    ): Set<String> {
        val cutoff = nowMs - settings.watchLaterMaxDays.toLong() * 24L * 60L * 60L * 1000L
        return queue
            .filter { item ->
                val ts = settings.queueAddedAtMs[item.id] ?: 0L
                ts in 1L..cutoff
            }
            .map { it.id }
            .toSet()
    }

    /** #84 Rule-Based Smart Playlists */
    fun evaluateSmartPlaylist(
        rule: SmartPlaylistRule,
        pool: List<MediaItem>,
        ratings: Map<String, VideoRatingNote>
    ): List<MediaItem> {
        val kw = rule.keyword.trim().lowercase()
        val maxSec = if (rule.maxDurationMin > 0) rule.maxDurationMin * 60L else 0L
        return pool.distinctBy { it.id }.filter { item ->
            if (kw.isNotEmpty() && !"${item.title} ${item.channel}".lowercase().contains(kw)) {
                return@filter false
            }
            if (maxSec > 0L && item.durationSec > 0L && item.durationSec > maxSec) {
                return@filter false
            }
            if (rule.minStars > 0 && (ratings[item.id]?.stars ?: 0) < rule.minStars) {
                return@filter false
            }
            true
        }
    }

    /** #86 Export Playlist (.m3u / .txt / .csv) */
    fun formatPlaylistExport(name: String, items: List<MediaItem>, format: String): String {
        val url = { id: String -> "https://www.youtube.com/watch?v=$id" }
        return when (format.lowercase()) {
            "m3u" -> buildString {
                appendLine("#EXTM3U")
                appendLine("#PLAYLIST:$name")
                items.forEach { item ->
                    val dur = if (item.durationSec > 0L) item.durationSec else -1L
                    appendLine("#EXTINF:$dur,${item.channel} - ${item.title}")
                    appendLine(url(item.id))
                }
            }
            "csv" -> buildString {
                appendLine("Title,Channel,Duration,URL")
                items.forEach { item ->
                    val esc = { v: String -> "\"${v.replace("\"", "\"\"")}\"" }
                    appendLine("${esc(item.title)},${esc(item.channel)},${esc(item.durationText)},${esc(url(item.id))}")
                }
            }
            else -> items.mapIndexed { idx, item ->
                "${idx + 1}. ${item.title} (${item.channel}) - ${url(item.id)}"
            }.joinToString("\n")
        }
    }

    /** #87 Bulk URL Import */
    fun parseBulkYouTubeUrls(rawText: String): List<MediaItem> {
        val urlRegex = Regex(
            "(?:https?://)?(?:www\\.|m\\.)?(?:youtu\\.be/|youtube\\.com/(?:watch\\?[^#\\s]*v=|shorts/|embed/|live/))([A-Za-z0-9_-]{11})",
            RegexOption.IGNORE_CASE
        )
        val bareIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
        val seen = LinkedHashSet<String>()
        urlRegex.findAll(rawText).forEach { m ->
            m.groups[1]?.value?.let { seen.add(it) }
        }
        rawText.lineSequence().forEach { line ->
            val t = line.trim()
            if (bareIdRegex.matches(t)) seen.add(t)
        }
        return seen.take(100).map { id ->
            MediaItem(
                id = id,
                title = "YouTube Video ($id)",
                channel = "Imported URL",
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationSec = 0L,
                durationText = "",
                viewsText = "",
                viewsCount = 0L,
                uploadedTimestamp = System.currentTimeMillis(),
                source = MediaSource.YOUTUBE
            )
        }
    }

    /** #88 Private Star Rating & Review Note */
    fun setVideoRatingNote(
        context: Context,
        current: Batch9LibrarySettings,
        videoId: String,
        stars: Int,
        note: String
    ): Batch9LibrarySettings {
        val next = current.ratings.toMutableMap()
        if (stars <= 0 && note.isBlank()) {
            next.remove(videoId)
        } else {
            next[videoId] = VideoRatingNote(
                stars = stars.coerceIn(1, 5),
                note = note.trim().take(500),
                updatedAtMs = System.currentTimeMillis()
            )
        }
        return current.copy(ratings = next).also { saveSettings(context, it) }
    }

    /** #89 Watch History Calendar Grouping */
    fun groupHistoryByDate(entries: List<WatchHistoryEntity>): List<HistoryDayGroup> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val grouped = entries.groupBy { sdf.format(Date(it.watchedAt)) }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { HistoryDayGroup(it.key, it.value) }
    }

    /** #90 Real SHA-256 Offline File Integrity Check */
    fun computeFileSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            var read = fis.read(buf)
            while (read > 0) {
                digest.update(buf, 0, read)
                read = fis.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyOfflineIntegrity(
        context: Context,
        entities: List<OfflineMediaEntity>,
        current: Batch9LibrarySettings
    ): IntegrityCheckSummary {
        val nextHashes = current.offlineHashes.toMutableMap()
        var matched = 0
        var recorded = 0
        val mismatched = mutableListOf<String>()
        val missing = mutableListOf<String>()

        for (entity in entities) {
            val file = File(entity.filePath)
            if (!file.exists() || !file.isFile) {
                missing.add(entity.id)
                continue
            }
            val hex = runCatching { computeFileSha256Hex(file) }.getOrNull() ?: continue
            val existing = nextHashes[entity.id]
            if (existing == null) {
                nextHashes[entity.id] = OfflineIntegrityEntry(
                    sha256 = hex,
                    sizeBytes = file.length(),
                    recordedAtMs = System.currentTimeMillis()
                )
                recorded += 1
            } else if (existing.sha256 == hex) {
                matched += 1
            } else {
                mismatched.add(entity.id)
            }
        }
        val updated = current.copy(offlineHashes = nextHashes).also { saveSettings(context, it) }
        return IntegrityCheckSummary(
            updatedSettings = updated,
            matched = matched,
            recorded = recorded,
            mismatchedIds = mismatched,
            missingIds = missing
        )
    }
}
