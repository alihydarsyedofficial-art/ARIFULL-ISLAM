package com.example.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import com.example.data.OfflineMediaEntity
import com.example.model.MediaItem
import com.example.model.MediaSource
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.Locale

enum class HomeSectionId(val id: String, val label: String) {
    CONTINUE("continue", "Continue Watching"),
    SMART_TABS("smartTabs", "Smart Tabs"),
    SERIES("series", "Series Groups"),
    FEED("feed", "Video Feed");

    companion object {
        fun fromId(raw: String?): HomeSectionId? = entries.firstOrNull { it.id == raw }
    }
}

enum class MoodPreset(val id: String, val label: String) {
    ALL("all", "All"),
    RELAX("relax", "Relax"),
    FOCUS("focus", "Focus"),
    COMEDY("comedy", "Comedy"),
    LATE_NIGHT("late_night", "Late Night");

    companion object {
        fun fromId(raw: String?): MoodPreset = entries.firstOrNull { it.id == raw } ?: ALL
    }
}

enum class OfflineFolder(val label: String) {
    MOVIES("Movies"),
    SONGS("Songs"),
    NATOK("Natok"),
    ISLAMIC("Islamic"),
    OTHER("Other")
}

data class Batch4Settings(
    val dedupeEnabled: Boolean = true,
    val homeSectionOrder: List<HomeSectionId> = HomeSectionId.entries.toList(),
    val hiddenHomeSections: Set<HomeSectionId> = emptySet(),
    val moodPreset: MoodPreset = MoodPreset.ALL,
    val autoQualityByNetwork: Boolean = true,
    val maxConcurrentDownloads: Int = 2
)

data class NetworkQualityStatus(
    val label: String,
    val recommendedQuality: String,
    val isMetered: Boolean
)

data class DataUsageSnapshot(
    val totalRxBytes: Long,
    val speedBytesPerSec: Long
)

data class StorageManagerSummary(
    val offlineBytes: Long,
    val freeDeviceBytes: Long,
    val totalDeviceBytes: Long,
    val watchedEntities: List<OfflineMediaEntity>,
    val watchedBytes: Long
)

object Batch4Manager {
    private const val PREFS_NAME = "tricka4if_b4_prefs_v1"
    private const val KEY_SETTINGS = "settings_json"

    private val NOISE_WORDS_REGEX = Regex(
        """\b(official|video|hd|4k|1080p|720p|full|movie|new|latest|reupload|re-upload|lyrics?|audio|song|mv)\b""",
        RegexOption.IGNORE_CASE
    )
    private val NON_WORD_REGEX = Regex("""[^\p{L}\p{N}\s]+""")
    private val PLAYLIST_PARAM_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]{10,64})""")
    private val RAW_PLAYLIST_REGEX = Regex("""^(PL|OLAK|UU|RD|FL|LL)[A-Za-z0-9_-]{8,62}$""")

    private val MOOD_KEYWORDS: Map<MoodPreset, List<String>> = mapOf(
        MoodPreset.RELAX to listOf(
            "lofi", "lo-fi", "relax", "calm", "rain", "ambient", "sleep", "quran", "tilawat",
            "nasheed", "ghazal", "acoustic", "flute", "piano", "nature", "peaceful", "slowed",
            "গজল", "তিলাওয়াত", "শান্ত", "বৃষ্টি"
        ),
        MoodPreset.FOCUS to listOf(
            "study", "focus", "coding", "tutorial", "course", "lecture", "podcast", "documentary",
            "science", "tech", "programming", "deep work", "learn", "explained", "history",
            "টিউটোরিয়াল", "শিক্ষা", "ইতিহাস", "বিজ্ঞান"
        ),
        MoodPreset.COMEDY to listOf(
            "comedy", "funny", "natok", "standup", "stand-up", "roast", "prank", "memes", "hilarious",
            "hasir", "cartoon", "parody", "sitcom", "kapil", "cid", "taarak",
            "কমেডি", "হাসির", "নাটক", "ফানি"
        ),
        MoodPreset.LATE_NIGHT to listOf(
            "late night", "midnight", "sad", "chill", "story", "horror", "mystery", "crime patrol",
            "adaalat", "thriller", "soulful", "unplugged", "radio", "moonlight",
            "রাতের", "ভৌতিক", "গল্প", "রহস্য"
        )
    )

    private var prevRxBytes: Long = -1L
    private var prevSampleElapsedMs: Long = 0L

    fun loadSettings(context: Context): Batch4Settings {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SETTINGS, null) ?: return@runCatching Batch4Settings()
            val obj = JSONObject(raw)
            val savedOrder = mutableListOf<HomeSectionId>()
            obj.optJSONArray("homeSectionOrder")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = HomeSectionId.fromId(arr.optString(i))
                    if (s != null && s !in savedOrder) savedOrder.add(s)
                }
            }
            val mergedOrder = savedOrder + HomeSectionId.entries.filterNot { it in savedOrder }
            val hidden = mutableSetOf<HomeSectionId>()
            obj.optJSONArray("hiddenHomeSections")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = HomeSectionId.fromId(arr.optString(i))
                    if (s != null && s != HomeSectionId.FEED) hidden.add(s)
                }
            }
            val maxConc = obj.optInt("maxConcurrentDownloads", 2).coerceIn(1, 3)
            Batch4Settings(
                dedupeEnabled = obj.optBoolean("dedupeEnabled", true),
                homeSectionOrder = mergedOrder,
                hiddenHomeSections = hidden,
                moodPreset = MoodPreset.fromId(obj.optString("moodPreset", "all")),
                autoQualityByNetwork = obj.optBoolean("autoQualityByNetwork", true),
                maxConcurrentDownloads = maxConc
            )
        }.getOrDefault(Batch4Settings())
    }

    fun saveSettings(context: Context, settings: Batch4Settings) {
        runCatching {
            val obj = JSONObject().apply {
                put("dedupeEnabled", settings.dedupeEnabled)
                put("homeSectionOrder", JSONArray(settings.homeSectionOrder.map { it.id }))
                put("hiddenHomeSections", JSONArray(settings.hiddenHomeSections.map { it.id }))
                put("moodPreset", settings.moodPreset.id)
                put("autoQualityByNetwork", settings.autoQualityByNetwork)
                put("maxConcurrentDownloads", settings.maxConcurrentDownloads.coerceIn(1, 3))
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS, obj.toString())
                .apply()
        }
    }

    fun moveSection(order: List<HomeSectionId>, id: HomeSectionId, delta: Int): List<HomeSectionId> {
        val idx = order.indexOf(id)
        val target = idx + delta
        if (idx < 0 || target !in order.indices) return order
        val copy = order.toMutableList()
        val moved = copy.removeAt(idx)
        copy.add(target, moved)
        return copy
    }

    private fun tokenizeTitle(title: String): Set<String> {
        val cleaned = NON_WORD_REGEX.replace(NOISE_WORDS_REGEX.replace(title.lowercase(Locale.ROOT), " "), " ")
        return cleaned.split(Regex("\\s+")).filter { it.length >= 2 }.toSet()
    }

    /** #31 Deduplicate feed/search by video ID and normalized title similarity. */
    fun deduplicateFeedItems(items: List<MediaItem>): Pair<List<MediaItem>, Int> {
        val seenIds = mutableSetOf<String>()
        val kept = mutableListOf<Pair<MediaItem, Set<String>>>()
        var removed = 0
        for (item in items) {
            if (!seenIds.add(item.id)) {
                removed++
                continue
            }
            val tokens = tokenizeTitle(item.title)
            var dupIdx = -1
            if (tokens.size >= 4) {
                for (i in kept.indices) {
                    val prevTokens = kept[i].second
                    if (prevTokens.size >= 4) {
                        val inter = tokens.intersect(prevTokens).size
                        val union = tokens.union(prevTokens).size
                        if (union > 0 && inter.toDouble() / union.toDouble() >= 0.82) {
                            dupIdx = i
                            break
                        }
                    }
                }
            }
            if (dupIdx >= 0) {
                removed++
                val cur = kept[dupIdx].first
                val itemScore = (if (item.isVerifiedChannel) 2 else 0) + (if (item.isOfficialChannel) 2 else 0)
                val curScore = (if (cur.isVerifiedChannel) 2 else 0) + (if (cur.isOfficialChannel) 2 else 0)
                if (itemScore > curScore || (itemScore == curScore && item.viewsCount > cur.viewsCount)) {
                    kept[dupIdx] = item to tokens
                }
            } else {
                kept.add(item to tokens)
            }
        }
        return kept.map { it.first } to removed
    }

    /** #34 Mood-Based Feed Presets. */
    fun filterByMood(items: List<MediaItem>, mood: MoodPreset): List<MediaItem> {
        if (mood == MoodPreset.ALL) return items
        val kws = MOOD_KEYWORDS[mood] ?: return items
        return items.filter { item ->
            val hay = "${item.title} ${item.channel}".lowercase(Locale.ROOT)
            kws.any { hay.contains(it) }
        }
    }

    /** #35 Extract YouTube playlist ID from URL or raw ID. */
    fun extractPlaylistId(rawInput: String): String? {
        val input = rawInput.trim()
        if (input.isEmpty()) return null
        PLAYLIST_PARAM_REGEX.find(input)?.groupValues?.getOrNull(1)?.let { return it }
        return if (RAW_PLAYLIST_REGEX.matches(input)) input else null
    }

    /** #35 Fetch real public YouTube playlist items via Atom RSS (no api/yt.js edits needed). */
    fun resolveYouTubePlaylist(rawInput: String): Result<Pair<String, List<MediaItem>>> {
        val playlistId = extractPlaylistId(rawInput)
            ?: return Result.failure(IllegalArgumentException("Enter a valid YouTube playlist URL or PL... ID."))
        return runCatching {
            val url = URL("https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "TRICK-A4IF-TUBE/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Playlist feed returned HTTP $code (private or unavailable playlist).")
            }
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val items = parseAtomPlaylistXml(xml)
            if (items.isEmpty()) error("No public videos found in this playlist.")
            playlistId to items
        }
    }

    private fun parseAtomPlaylistXml(xml: String): List<MediaItem> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        val out = mutableListOf<MediaItem>()
        var inEntry = false
        var currentTag = ""
        var videoId = ""
        var title = ""
        var author = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    if (currentTag == "entry") {
                        inEntry = true
                        videoId = ""
                        title = ""
                        author = ""
                    }
                }
                XmlPullParser.TEXT -> if (inEntry) {
                    val txt = parser.text.orEmpty().trim()
                    if (txt.isNotEmpty()) {
                        when (currentTag) {
                            "yt:videoId", "videoId" -> if (videoId.isEmpty()) videoId = txt
                            "title" -> if (title.isEmpty()) title = txt
                            "name" -> if (author.isEmpty()) author = txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && inEntry) {
                        inEntry = false
                        if (videoId.length >= 6) {
                            out.add(
                                MediaItem(
                                    id = videoId,
                                    title = title.ifEmpty { "Untitled Video" },
                                    channel = author.ifEmpty { "YouTube" },
                                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                    viewsText = "Playlist",
                                    source = MediaSource.YOUTUBE
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return out
    }

    /** #36 Real network type & quality recommendation. */
    fun detectNetworkQuality(context: Context): NetworkQualityStatus {
        return runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
                ?: return@runCatching NetworkQualityStatus("Offline", "360p", true)
            val net = cm.activeNetwork
                ?: return@runCatching NetworkQualityStatus("Offline", "360p", true)
            val caps = cm.getNetworkCapabilities(net)
                ?: return@runCatching NetworkQualityStatus("Unknown", "480p", true)
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val isCell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val downKbps = caps.linkDownstreamBandwidthKbps
            val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            val rec = when {
                isWifi || isEth -> if (downKbps in 1..1500) "480p" else "HD"
                isCell -> if (downKbps > 8000 && !metered) "HD" else if (downKbps in 1..1800) "360p" else "480p"
                else -> "480p"
            }
            val typeLabel = when {
                isWifi -> "Wi-Fi"
                isEth -> "Ethernet"
                isCell -> "Cellular"
                else -> "Connected"
            }
            val bwText = if (downKbps > 0) " · ${String.format(Locale.US, "%.1f", downKbps / 1000f)} Mbps" else ""
            NetworkQualityStatus("$typeLabel$bwText", rec, metered)
        }.getOrDefault(NetworkQualityStatus("Standard", "480p", false))
    }

    /** #37 Real app RX byte counter via TrafficStats. */
    fun sampleDataUsage(): DataUsageSnapshot {
        val rx = TrafficStats.getUidRxBytes(Process.myUid()).let { if (it < 0L) 0L else it }
        val now = SystemClock.elapsedRealtime()
        var speed = 0L
        if (prevRxBytes >= 0L && now > prevSampleElapsedMs && rx >= prevRxBytes) {
            speed = ((rx - prevRxBytes) * 1000L) / (now - prevSampleElapsedMs)
        }
        prevRxBytes = rx
        prevSampleElapsedMs = now
        return DataUsageSnapshot(rx, speed)
    }

    /** #38 Auto-classify offline files into Movies / Songs / Natok / Islamic / Other. */
    fun classifyOfflineFolder(title: String, channel: String): OfflineFolder {
        val hay = "$title $channel".lowercase(Locale.ROOT)
        return when {
            Regex("(quran|tilawat|surah|waz|islamic|nasheed|hamd|naat|hadith|tafseer|gojol|কুরআন|তিলাওয়াত|ওয়াজ|সূরা|গজল|ইসলামিক|হাদিস)").containsMatchIn(hay) -> OfflineFolder.ISLAMIC
            Regex("(natok|telefilm|drama|episode|ep\\.?\\s*\\d|part\\s*\\d|cid|adaalat|crime patrol|পর্ব|নাটক|টেলিফিল্ম)").containsMatchIn(hay) -> OfflineFolder.NATOK
            Regex("(full movie|bengali movie|bangla movie|hindi movie|dubbed movie|film|cinema|trailer|মুভি|সিনেমা|পূর্ণদৈর্ঘ্য)").containsMatchIn(hay) -> OfflineFolder.MOVIES
            Regex("(song|music|mp3|audio|official video|mv\\b|lyrics|cover|remix|lofi|album|গান|সংগীত|মিউজিক)").containsMatchIn(hay) -> OfflineFolder.SONGS
            else -> OfflineFolder.OTHER
        }
    }

    /** #39 Real device & offline storage summary using StatFs. */
    fun inspectStorage(
        context: Context,
        offlineItems: List<OfflineMediaEntity>,
        watchedIds: Set<String>
    ): StorageManagerSummary {
        val stat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L
        val offlineBytes = offlineItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val watchedEntities = offlineItems.filter { entity ->
            val baseId = entity.id.removeSuffix("_mp4").removeSuffix("_mp3")
            entity.id in watchedIds || baseId in watchedIds
        }
        return StorageManagerSummary(
            offlineBytes = offlineBytes,
            freeDeviceBytes = freeBytes,
            totalDeviceBytes = totalBytes,
            watchedEntities = watchedEntities,
            watchedBytes = watchedEntities.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        )
    }

    /** #41 Real local media clip trimmer using MediaExtractor+MediaMuxer (MP4/M4A) or frame-safe byte trim (MP3). */
    fun trimLocalMediaClip(
        context: Context,
        entity: OfflineMediaEntity,
        startSec: Int,
        endSec: Int
    ): Result<String> {
        val safeStart = startSec.coerceAtLeast(0)
        if (endSec <= safeStart) {
            return Result.failure(IllegalArgumentException("End time must be greater than start time."))
        }
        val inputFile = File(entity.filePath)
        if (!inputFile.exists() || inputFile.length() <= 0L) {
            return Result.failure(IllegalStateException("Local file not found on device."))
        }
        val safeName = entity.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_').take(30).ifEmpty { "clip" }
        val isMp3 = entity.filePath.endsWith(".mp3", true) || entity.mimeType.equals("audio/mpeg", true)
        val ext = if (isMp3) "mp3" else if (entity.mimeType.startsWith("audio/")) "m4a" else "mp4"
        val outMime = if (isMp3) "audio/mpeg" else if (ext == "m4a") "audio/mp4" else "video/mp4"
        val outFilename = "${safeName}_${safeStart}s-${endSec}s.$ext"
        val tempFile = File(context.cacheDir, "trim_${System.currentTimeMillis()}.$ext")

        return runCatching {
            if (isMp3) {
                trimMp3ByEstimatedRate(inputFile, tempFile, safeStart, endSec)
            } else {
                muxTrimContainer(inputFile, tempFile, safeStart * 1_000_000L, endSec * 1_000_000L)
            }
            val msg = saveClipToDownloads(context, tempFile, outFilename, outMime)
            tempFile.delete()
            msg
        }.onFailure {
            tempFile.delete()
        }
    }

    private fun trimMp3ByEstimatedRate(input: File, output: File, startSec: Int, endSec: Int) {
        val extractor = MediaExtractor()
        extractor.setDataSource(input.absolutePath)
        var durationUs = 0L
        if (extractor.trackCount > 0) {
            val fmt = extractor.getTrackFormat(0)
            if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                durationUs = fmt.getLong(MediaFormat.KEY_DURATION)
            }
        }
        extractor.release()
        val totalLen = input.length()
        if (durationUs <= 0L) error("Could not read MP3 duration.")
        val durSec = durationUs / 1_000_000.0
        if (startSec >= durSec) error("Start time exceeds audio duration (${durSec.toInt()}s).")
        val startByte = ((startSec / durSec) * totalLen).toLong().coerceIn(0L, totalLen - 1L)
        val endByte = ((endSec / durSec) * totalLen).toLong().coerceIn(startByte + 1L, totalLen)
        FileInputStream(input).use { fis ->
            fis.skip(startByte)
            FileOutputStream(output).use { fos ->
                val buf = ByteArray(16 * 1024)
                var remaining = endByte - startByte
                while (remaining > 0L) {
                    val read = fis.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                    if (read <= 0) break
                    fos.write(buf, 0, read)
                    remaining -= read
                }
            }
        }
    }

    private fun muxTrimContainer(input: File, output: File, startUs: Long, endUs: Long) {
        val extractor = MediaExtractor()
        extractor.setDataSource(input.absolutePath)
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackMap = LinkedHashMap<Int, Int>()
        var maxBufSize = 256 * 1024
        try {
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(fmt)
                    if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufSize = maxOf(maxBufSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }
            if (trackMap.isEmpty()) error("No supported audio/video tracks found in file.")
            muxer.start()
            val buffer = ByteBuffer.allocate(maxBufSize)
            val info = MediaCodec.BufferInfo()
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            var wroteAny = false
            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val timeUs = extractor.sampleTime
                if (timeUs > endUs && wroteAny) break
                val outIdx = trackMap[trackIdx]
                if (outIdx == null) {
                    extractor.advance()
                    continue
                }
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                if (timeUs >= startUs) {
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = (timeUs - startUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(outIdx, buffer, info)
                    wroteAny = true
                }
                extractor.advance()
            }
            if (!wroteAny) error("No frames found in the requested time range.")
        } finally {
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }

    private fun saveClipToDownloads(context: Context, tempFile: File, filename: String, mime: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TRICK A4IF TUBE/Clips")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.applicationContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create clip output file.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { it.copyTo(out) }
            } ?: error("Unable to write clip file.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Saved $filename to Downloads/TRICK A4IF TUBE/Clips"
        }
        val dir = File(context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Clips")
        if (!dir.exists()) dir.mkdirs()
        val dest = File(dir, filename)
        tempFile.copyTo(dest, overwrite = true)
        return "Saved clip: ${dest.name}"
    }
}
