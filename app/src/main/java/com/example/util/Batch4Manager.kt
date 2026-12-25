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
    val isMetered: Boolean,
    val isVpnActive: Boolean = false,
    val downMbps: Float = 0f,
    val upMbps: Float = 0f
)

data class DataUsageSnapshot(
    val totalRxBytes: Long,
    val speedBytesPerSec: Long,
    val totalTxBytes: Long = 0L,
    val txSpeedBytesPerSec: Long = 0L
) {
    val totalBytes: Long get() = totalRxBytes + totalTxBytes
    val totalSpeedBytesPerSec: Long get() = speedBytesPerSec + txSpeedBytesPerSec
}

data class StorageManagerSummary(
    val offlineBytes: Long,
    val freeDeviceBytes: Long,
    val totalDeviceBytes: Long,
    val watchedEntities: List<OfflineMediaEntity>,
    val watchedBytes: Long,
    val cacheBytes: Long = 0L
) {
    val usedDeviceBytes: Long get() = (totalDeviceBytes - freeDeviceBytes).coerceAtLeast(0L)
}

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
    private var prevTxBytes: Long = -1L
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

    /** #36 Real network type, VPN transport, metered state, & quality recommendation. */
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
            val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val downKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
            val upKbps = caps.linkUpstreamBandwidthKbps.coerceAtLeast(0)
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
            val vpnTag = if (isVpn) " · VPN" else ""
            val meteredTag = if (metered && !isCell) " · Metered" else ""
            val bwText = if (downKbps > 0) " · ${String.format(Locale.US, "%.1f", downKbps / 1000f)} Mbps" else ""
            NetworkQualityStatus(
                label = "$typeLabel$vpnTag$meteredTag$bwText",
                recommendedQuality = rec,
                isMetered = metered,
                isVpnActive = isVpn,
                downMbps = downKbps / 1000f,
                upMbps = upKbps / 1000f
            )
        }.getOrDefault(NetworkQualityStatus("Standard", "480p", false))
    }

    /** #37 Real app RX + TX byte counter and live throughput via TrafficStats. */
    fun sampleDataUsage(): DataUsageSnapshot {
        val uid = Process.myUid()
        val rx = TrafficStats.getUidRxBytes(uid).let { if (it < 0L) 0L else it }
        val tx = TrafficStats.getUidTxBytes(uid).let { if (it < 0L) 0L else it }
        val now = SystemClock.elapsedRealtime()
        var rxSpeed = 0L
        var txSpeed = 0L
        val elapsedMs = now - prevSampleElapsedMs
        if (prevSampleElapsedMs > 0L && elapsedMs > 0L) {
            if (prevRxBytes >= 0L && rx >= prevRxBytes) {
                rxSpeed = ((rx - prevRxBytes) * 1000L) / elapsedMs
            }
            if (prevTxBytes >= 0L && tx >= prevTxBytes) {
                txSpeed = ((tx - prevTxBytes) * 1000L) / elapsedMs
            }
        }
        prevRxBytes = rx
        prevTxBytes = tx
        prevSampleElapsedMs = now
        return DataUsageSnapshot(
            totalRxBytes = rx,
            speedBytesPerSec = rxSpeed,
            totalTxBytes = tx,
            txSpeedBytesPerSec = txSpeed
        )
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

    private fun computeDirBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        var visited = 0
        while (stack.isNotEmpty() && visited < 4000) {
            val current = stack.removeLast()
            visited++
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) stack.addLast(child)
                else total += child.length().coerceAtLeast(0L)
            }
        }
        return total
    }

    /** Real cache cleanup for internal and external app cache dirs (never deletes offline downloads). */
    fun clearAppCache(context: Context): Long {
        val appCtx = context.applicationContext
        val dirs = listOfNotNull(appCtx.cacheDir, appCtx.externalCacheDir)
        var freed = 0L
        for (dir in dirs) {
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.name.startsWith("trim_")) continue
                val size = if (child.isDirectory) computeDirBytes(child) else child.length().coerceAtLeast(0L)
                if (runCatching { child.deleteRecursively() }.getOrDefault(false)) {
                    freed += size
                }
            }
        }
        return freed
    }

    /** #39 Real device, cache & offline storage summary using StatFs + File traversal. */
    fun inspectStorage(
        context: Context,
        offlineItems: List<OfflineMediaEntity>,
        watchedIds: Set<String>
    ): StorageManagerSummary {
        val appCtx = context.applicationContext
        val stat = runCatching { StatFs(appCtx.filesDir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L
        val offlineBytes = offlineItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val cacheBytes = computeDirBytes(appCtx.cacheDir) + computeDirBytes(appCtx.externalCacheDir)
        val watchedEntities = offlineItems.filter { entity ->
            val baseId = entity.id.removeSuffix("_mp4").removeSuffix("_mp3")
            entity.id in watchedIds || baseId in watchedIds
        }
        return StorageManagerSummary(
            offlineBytes = offlineBytes,
            freeDeviceBytes = freeBytes,
            totalDeviceBytes = totalBytes,
            watchedEntities = watchedEntities,
            watchedBytes = watchedEntities.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            cacheBytes = cacheBytes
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
                trimMp3ByFrameSync(inputFile, tempFile, safeStart, endSec)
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

    /**
     * Real MPEG Audio frame-boundary MP3 trimmer:
     * skips ID3v2 tags, decodes MPEG-1/2/2.5 Layer III frame headers (bitrate, sample rate, padding),
     * and copies only whole valid audio frames matching [startSec, endSec].
     */
    private fun trimMp3ByFrameSync(input: File, output: File, startSec: Int, endSec: Int) {
        val bytes = input.readBytes()
        if (bytes.size < 10) error("MP3 file is too small or corrupted.")

        var offset = 0
        // Skip ID3v2 header if present (syncsafe 28-bit size)
        if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
                ((bytes[7].toInt() and 0x7F) shl 14) or
                ((bytes[8].toInt() and 0x7F) shl 7) or
                (bytes[9].toInt() and 0x7F)
            val footer = if ((bytes[5].toInt() and 0x10) != 0) 10 else 0
            offset = (10 + tagSize + footer).coerceIn(0, bytes.size)
        }

        val bitratesMpeg1L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
        val bitratesMpeg2L3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)
        val sampleRatesMpeg1 = intArrayOf(44100, 48000, 32000, 0)
        val sampleRatesMpeg2 = intArrayOf(22050, 24000, 16000, 0)
        val sampleRatesMpeg25 = intArrayOf(11025, 12000, 8000, 0)

        var elapsedSec = 0.0
        var framesWritten = 0
        var totalFramesSeen = 0
        val startTarget = startSec.toDouble()
        val endTarget = endSec.toDouble()

        FileOutputStream(output).use { fos ->
            while (offset + 4 <= bytes.size) {
                val b0 = bytes[offset].toInt() and 0xFF
                val b1 = bytes[offset + 1].toInt() and 0xFF
                if (b0 != 0xFF || (b1 and 0xE0) != 0xE0) {
                    // Stop cleanly if trailing ID3v1 tag reached
                    if (offset + 128 == bytes.size &&
                        bytes[offset] == 'T'.code.toByte() &&
                        bytes[offset + 1] == 'A'.code.toByte() &&
                        bytes[offset + 2] == 'G'.code.toByte()
                    ) {
                        break
                    }
                    offset++
                    continue
                }
                val b2 = bytes[offset + 2].toInt() and 0xFF
                val versionBits = (b1 shr 3) and 0x03
                val layerBits = (b1 shr 1) and 0x03
                val bitrateIdx = (b2 shr 4) and 0x0F
                val sampleIdx = (b2 shr 2) and 0x03
                val padding = (b2 shr 1) and 0x01

                if (versionBits == 1 || layerBits != 1 || bitrateIdx == 0 || bitrateIdx == 15 || sampleIdx == 3) {
                    offset++
                    continue
                }
                val isMpeg1 = versionBits == 3
                val bitrateKbps = if (isMpeg1) bitratesMpeg1L3[bitrateIdx] else bitratesMpeg2L3[bitrateIdx]
                val sampleRate = when (versionBits) {
                    3 -> sampleRatesMpeg1[sampleIdx]
                    2 -> sampleRatesMpeg2[sampleIdx]
                    else -> sampleRatesMpeg25[sampleIdx]
                }
                if (bitrateKbps <= 0 || sampleRate <= 0) {
                    offset++
                    continue
                }
                val samplesPerFrame = if (isMpeg1) 1152 else 576
                val frameLen = if (isMpeg1) {
                    ((144 * bitrateKbps * 1000) / sampleRate) + padding
                } else {
                    ((72 * bitrateKbps * 1000) / sampleRate) + padding
                }
                if (frameLen < 4 || offset + frameLen > bytes.size) {
                    break
                }
                totalFramesSeen++
                val frameDurSec = samplesPerFrame.toDouble() / sampleRate.toDouble()
                if (elapsedSec + frameDurSec >= startTarget && elapsedSec < endTarget) {
                    fos.write(bytes, offset, frameLen)
                    framesWritten++
                }
                elapsedSec += frameDurSec
                if (elapsedSec >= endTarget && framesWritten > 0) break
                offset += frameLen
            }
        }
        if (totalFramesSeen == 0) {
            error("No valid MPEG Layer III audio frames found in this file.")
        }
        if (framesWritten == 0) {
            error("Start time exceeds audio duration (${elapsedSec.toInt()}s).")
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
