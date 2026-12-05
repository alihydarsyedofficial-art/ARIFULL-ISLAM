package com.example.util

import com.example.data.StreamCandidate

enum class MediaContainer {
    MP4,
    MP3,
    AAC,
    WEBM,
    OGG,
    MPEG_TS,
    UNKNOWN
}

data class ResolvedMediaFormat(
    val mimeType: String,
    val extension: String,
    val isAudio: Boolean,
    val container: MediaContainer,
    val qualityLabel: String
)

data class DownloadCandidatePlan(
    val progressive: List<StreamCandidate>,
    val hls: List<StreamCandidate>
)

/**
 * Single source of truth for mapping download requests (MP3 audio vs MP4 video) to
 * strictly matching stream candidates and verifying the final binary container, MIME type,
 * and file extension so offline library playback never hits format/header mismatches.
 */
object DownloadFormatResolver {

    private val AUDIO_ONLY_ITAGS = setOf("139", "140", "141", "249", "250", "251", "599", "600")
    private val MUXED_VIDEO_ITAGS = setOf("18", "22", "37", "38", "43", "59", "78")

    fun isHlsCandidate(url: String, mimeType: String?): Boolean {
        val m = mimeType.orEmpty().lowercase()
        val u = url.lowercase()
        return m.contains("mpegurl") || u.contains(".m3u8") || u.contains("/hls_playlist")
    }

    fun isAudioCandidate(url: String, mimeType: String?, isAudioOnlyFlag: Boolean): Boolean {
        if (isHlsCandidate(url, mimeType)) return false
        val m = normalizeMime(mimeType.orEmpty())
        val urlMime = inferMimeFromUrl(url)
        if (m.startsWith("video/") || urlMime.startsWith("video/")) return false
        val lowerUrl = url.lowercase()
        if (lowerUrl.contains("mime=video") || lowerUrl.contains("mime%3dvideo")) return false
        val itag = extractItag(lowerUrl)
        if (itag != null && itag in MUXED_VIDEO_ITAGS) return false
        if (m.startsWith("audio/") || urlMime.startsWith("audio/")) return true
        if (lowerUrl.contains("mime=audio") || lowerUrl.contains("mime%3daudio")) return true
        if (itag != null && itag in AUDIO_ONLY_ITAGS) return true
        return isAudioOnlyFlag && (m.isEmpty() || m == "application/octet-stream")
    }

    fun isAudioCandidate(candidate: StreamCandidate): Boolean =
        isAudioCandidate(candidate.url, candidate.mimeType, candidate.isAudioOnly)

    fun isVideoCandidate(candidate: StreamCandidate): Boolean {
        if (isHlsCandidate(candidate.url, candidate.mimeType)) return false
        if (isAudioCandidate(candidate)) return false
        val m = normalizeMime(candidate.mimeType)
        val urlMime = inferMimeFromUrl(candidate.url)
        if (m.startsWith("audio/") || urlMime.startsWith("audio/")) return false
        if (m.isNotEmpty() && !m.startsWith("video/") && m != "application/octet-stream") return false
        if (m.startsWith("video/") || urlMime.startsWith("video/")) return true
        val itag = extractItag(candidate.url.lowercase())
        if (itag != null && itag in MUXED_VIDEO_ITAGS) return true
        return !candidate.isAudioOnly
    }

    fun normalizeMime(mimeType: String): String {
        val clean = mimeType.substringBefore(";").trim().lowercase()
        return when (clean) {
            "audio/mp3", "audio/x-mpeg", "audio/mpeg3" -> "audio/mpeg"
            "audio/x-m4a", "audio/m4a" -> "audio/mp4"
            "audio/x-aac" -> "audio/aac"
            else -> clean
        }
    }

    fun hasAudioOnlyCodecParam(rawMimeType: String): Boolean {
        val codecMatch = Regex("codecs\\s*=\\s*[\"']?([^\"';]+)", RegexOption.IGNORE_CASE)
            .find(rawMimeType)
            ?.groupValues
            ?.getOrNull(1)
            ?: return false
        val codecs = codecMatch.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (codecs.isEmpty()) return false
        val hasVideoCodec = codecs.any {
            Regex("^(avc[13]|hev1|hvc1|vp0?8|vp0?9|av01|mp4v|theora)").containsMatchIn(it)
        }
        if (hasVideoCodec) return false
        return codecs.any {
            Regex("^(mp4a|opus|vorbis|aac|mp3|ac-3|ec-3|flac)").containsMatchIn(it)
        }
    }

    fun containerForMime(mimeType: String): MediaContainer = when (normalizeMime(mimeType)) {
        "audio/mpeg" -> MediaContainer.MP3
        "audio/aac" -> MediaContainer.AAC
        "audio/mp4", "video/mp4" -> MediaContainer.MP4
        "audio/webm", "video/webm" -> MediaContainer.WEBM
        "audio/ogg", "video/ogg" -> MediaContainer.OGG
        "video/mp2t" -> MediaContainer.MPEG_TS
        else -> MediaContainer.UNKNOWN
    }

    fun inferMimeFromUrl(url: String): String {
        val lower = url.lowercase()
        val mimeMatch = Regex("[?&]mime=([^&]+)").find(lower)?.groupValues?.getOrNull(1)
        if (!mimeMatch.isNullOrBlank()) {
            val decoded = runCatching { java.net.URLDecoder.decode(mimeMatch, "UTF-8") }
                .getOrDefault(mimeMatch)
                .substringBefore(";")
                .trim()
                .lowercase()
            if (decoded.startsWith("audio/") || decoded.startsWith("video/")) return decoded
        }
        return when (extractItag(lower)) {
            "139", "140", "141", "599" -> "audio/mp4"
            "249", "250", "251", "600" -> "audio/webm"
            "18", "22", "37", "38", "59", "78" -> "video/mp4"
            "43" -> "video/webm"
            else -> ""
        }
    }

    private fun extractItag(lowerUrl: String): String? =
        Regex("[?&]itag=(\\d+)").find(lowerUrl)?.groupValues?.getOrNull(1)

    fun estimateAudioBitrate(candidate: StreamCandidate): Int {
        if (candidate.bitrate > 0) {
            return if (candidate.bitrate < 1000) candidate.bitrate * 1000 else candidate.bitrate
        }
        val label = candidate.qualityLabel
        Regex("(\\d{2,3})\\s*k(?:bps)?", RegexOption.IGNORE_CASE).find(label)?.groupValues?.getOrNull(1)
            ?.toIntOrNull()?.let { return it * 1000 }
        val upper = label.uppercase()
        if (upper.contains("AUDIO_QUALITY_HIGH")) return 256_000
        if (upper.contains("AUDIO_QUALITY_MEDIUM")) return 128_000
        if (upper.contains("AUDIO_QUALITY_LOW")) return 48_000
        return when (extractItag(candidate.url.lowercase())) {
            "141" -> 256_000
            "251" -> 160_000
            "140" -> 128_000
            "250" -> 70_000
            "249" -> 50_000
            "139" -> 48_000
            "600" -> 35_000
            "599" -> 32_000
            else -> 0
        }
    }

    fun isM4aAacCandidate(candidate: StreamCandidate): Boolean {
        val raw = candidate.mimeType.lowercase()
        val norm = normalizeMime(raw.ifBlank { inferMimeFromUrl(candidate.url) })
        if (norm == "audio/mp4" || norm == "audio/aac" || raw.contains("mp4a") || raw.contains("m4a") || raw.contains("aac")) {
            return true
        }
        val urlMime = inferMimeFromUrl(candidate.url)
        if (urlMime == "audio/mp4" || urlMime == "audio/aac") return true
        val label = candidate.qualityLabel.lowercase()
        return !norm.startsWith("video/") && (label.contains("m4a") || label.contains("aac"))
    }

    /**
     * Ranks audio candidates deterministically for both MP3 playback and MP3 downloads:
     * High-Bitrate M4A/AAC -> MP3 -> WebM -> Ogg (direct URLs before local=true proxies).
     */
    fun rankAudioCandidates(candidates: List<StreamCandidate>): List<StreamCandidate> {
        val audioRank: (StreamCandidate) -> Int = { c ->
            val m = c.mimeType.lowercase().ifBlank { inferMimeFromUrl(c.url) }
            when {
                isM4aAacCandidate(c) -> 0
                m.contains("audio/mpeg") || m.contains("mp3") -> 1
                m.contains("audio/webm") -> 2
                m.contains("audio/ogg") -> 3
                else -> 4
            }
        }
        return candidates.sortedWith(
            compareBy<StreamCandidate>(
                { audioRank(it) },
                { if (it.url.contains("local=true", ignoreCase = true)) 1 else 0 },
                { -estimateAudioBitrate(it) }
            )
        )
    }

    /**
     * Maps stream candidates to the requested format:
     * - MP3 (wantAudio = true): pure audio streams prioritized High-Bitrate M4A/AAC -> MP3 -> WebM -> Ogg.
     *   Only when zero pure-audio candidates exist and allowMuxedFallback = true, falls back to lowest-res muxed MP4.
     * - MP4 (wantAudio = false): progressive video+audio streams prioritized MP4 (<= maxHeight, highest res) ->
     *   MP4 (> maxHeight) -> WebM, with HLS manifests separated into the `hls` fallback list.
     */
    fun selectCandidatesForFormat(
        wantAudio: Boolean,
        preResolved: List<StreamCandidate>,
        audioPool: List<StreamCandidate>,
        videoPool: List<StreamCandidate>,
        maxHeight: Int,
        allowMuxedFallback: Boolean = false
    ): DownloadCandidatePlan {
        val seen = LinkedHashSet<String>()
        val progressive = mutableListOf<StreamCandidate>()
        val hls = mutableListOf<StreamCandidate>()

        fun addUnique(c: StreamCandidate, target: MutableList<StreamCandidate>) {
            val normalized = c.url.trim()
            if (!normalized.startsWith("https://")) return
            if (seen.add(normalized)) {
                target.add(c.copy(url = normalized))
            }
        }

        if (wantAudio) {
            val combinedAudio = rankAudioCandidates(
                (preResolved + audioPool).filter { isAudioCandidate(it) }
            )
            combinedAudio.forEach { addUnique(it, progressive) }
            if (progressive.isEmpty() && allowMuxedFallback) {
                val muxedFallback = (videoPool + preResolved)
                    .filter { isVideoCandidate(it) }
                    .sortedWith(
                        compareBy<StreamCandidate>(
                            { if (it.mimeType.lowercase().contains("mp4")) 0 else 1 },
                            { if (it.heightPx > 0) it.heightPx else Int.MAX_VALUE }
                        )
                    )
                muxedFallback.forEach { addUnique(it, progressive) }
            }
            // Never map video HLS playlists to MP3 audio downloads
            return DownloadCandidatePlan(progressive = progressive, hls = emptyList())
        } else {
            val videoRank: (StreamCandidate) -> Int = { c ->
                val m = c.mimeType.lowercase().ifBlank { inferMimeFromUrl(c.url) }
                when {
                    m.contains("video/mp4") -> 0
                    m.contains("video/webm") -> 1
                    else -> 2
                }
            }
            val allVideo = preResolved + videoPool
            val progressiveVideos = allVideo
                .filter { isVideoCandidate(it) }
                .sortedWith(
                    compareBy<StreamCandidate>(
                        { videoRank(it) },
                        { if (it.url.contains("local=true", ignoreCase = true)) 1 else 0 },
                        { if (it.heightPx in 1..maxHeight) 0 else 1 },
                        { if (it.heightPx in 1..maxHeight) -it.heightPx else it.heightPx }
                    )
                )
            progressiveVideos.forEach { addUnique(it, progressive) }

            allVideo
                .filter { isHlsCandidate(it.url, it.mimeType) }
                .forEach { addUnique(it, hls) }

            return DownloadCandidatePlan(progressive = progressive, hls = hls)
        }
    }

    /**
     * Inspects the leading magic bytes of downloaded media to verify the true container format.
     */
    fun sniffContainer(headerBytes: ByteArray, length: Int = headerBytes.size): MediaContainer {
        val len = minOf(length, headerBytes.size)
        if (len < 4) return MediaContainer.UNKNOWN

        val b0 = headerBytes[0].toInt() and 0xFF
        val b1 = headerBytes[1].toInt() and 0xFF
        val b2 = headerBytes[2].toInt() and 0xFF
        val b3 = headerBytes[3].toInt() and 0xFF

        // MP3 with ID3v2 tag ("ID3")
        if (b0 == 0x49 && b1 == 0x44 && b2 == 0x33) return MediaContainer.MP3

        // Raw ADTS AAC frame sync (0xFFF0..0xFFF1 or 0xFFF8..0xFFF9, layer bits == 00)
        if (b0 == 0xFF && (b1 and 0xF6) == 0xF0) return MediaContainer.AAC

        // MP3 raw MPEG audio frame sync (11 set bits: 0xFF followed by 0xE0..0xFF, valid MPEG version & layer)
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0 && (b1 and 0x18) != 0x08 && (b1 and 0x06) != 0x00) {
            return MediaContainer.MP3
        }

        // ISO BMFF / MP4 / M4A ("ftyp" at offset 4..7)
        if (len >= 8 &&
            headerBytes[4].toInt() == 0x66 &&
            headerBytes[5].toInt() == 0x74 &&
            headerBytes[6].toInt() == 0x79 &&
            headerBytes[7].toInt() == 0x70
        ) {
            return MediaContainer.MP4
        }

        // WebM / Matroska EBML header (1A 45 DF A3)
        if (b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3) return MediaContainer.WEBM

        // Ogg container ("OggS")
        if (b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53) return MediaContainer.OGG

        // MPEG Transport Stream (0x47 sync byte, verified at offset 188 when available)
        if (b0 == 0x47 && (len < 189 || (headerBytes[188].toInt() and 0xFF) == 0x47)) {
            return MediaContainer.MPEG_TS
        }

        return MediaContainer.UNKNOWN
    }

    fun parseMp4FtypBrands(headerBytes: ByteArray, length: Int = headerBytes.size): List<String> {
        val len = minOf(length, headerBytes.size, 96)
        if (len < 12) return emptyList()
        if (headerBytes[4].toInt() != 0x66 ||
            headerBytes[5].toInt() != 0x74 ||
            headerBytes[6].toInt() != 0x79 ||
            headerBytes[7].toInt() != 0x70
        ) {
            return emptyList()
        }
        val brands = mutableListOf<String>()
        brands.add(String(headerBytes, 8, 4, Charsets.US_ASCII).uppercase())
        val rawBoxSize = ((headerBytes[0].toInt() and 0xFF) shl 24) or
            ((headerBytes[1].toInt() and 0xFF) shl 16) or
            ((headerBytes[2].toInt() and 0xFF) shl 8) or
            (headerBytes[3].toInt() and 0xFF)
        val ftypEnd = if (rawBoxSize in 16..len) rawBoxSize else len
        var off = 16
        while (off + 4 <= ftypEnd) {
            brands.add(String(headerBytes, off, 4, Charsets.US_ASCII).uppercase())
            off += 4
        }
        return brands
    }

    fun hasAudioOnlyMp4Brand(headerBytes: ByteArray, length: Int = headerBytes.size): Boolean {
        val brands = parseMp4FtypBrands(headerBytes, length)
        return brands.any { it == "M4A " || it == "M4B " }
    }

    fun hasDashMp4Brand(headerBytes: ByteArray, length: Int = headerBytes.size): Boolean {
        val brands = parseMp4FtypBrands(headerBytes, length)
        return brands.any { it == "DASH" || it == "ISO5" || it == "ISO6" || it == "MP42" || it == "ISOM" }
    }

    /**
     * Resolves the authoritative final MIME type, file extension, and offline player mode
     * from sniffed container magic bytes + HTTP Content-Type + candidate metadata.
     * Guarantees saved file extension & metadata headers ALWAYS reflect the actual binary payload.
     */
    fun resolveFinalFormat(
        wantAudio: Boolean,
        candidateMime: String,
        responseContentType: String,
        headerBytes: ByteArray,
        headerLength: Int = headerBytes.size,
        fallbackQualityLabel: String = ""
    ): ResolvedMediaFormat {
        val cleanResponseCt = normalizeMime(responseContentType)
        val cleanCandMime = normalizeMime(candidateMime)
        val container = sniffContainer(headerBytes, headerLength)
        val audioOnlyMp4 = container == MediaContainer.MP4 && hasAudioOnlyMp4Brand(headerBytes, headerLength)
        val audioOnlyRespCodec = hasAudioOnlyCodecParam(responseContentType)
        val audioOnlyCandCodec = hasAudioOnlyCodecParam(candidateMime)
        val isMislabeledDashM4a = container == MediaContainer.MP4 &&
            wantAudio &&
            (cleanCandMime.startsWith("audio/") || audioOnlyCandCodec) &&
            (cleanResponseCt == "video/mp4" || cleanResponseCt == "application/octet-stream" || cleanResponseCt.isEmpty()) &&
            hasDashMp4Brand(headerBytes, headerLength)

        val responseSaysAudio = cleanResponseCt.startsWith("audio/")
        val responseSaysVideo = cleanResponseCt.startsWith("video/")
        val candSaysAudio = cleanCandMime.startsWith("audio/")
        val effectiveAudio = when {
            container == MediaContainer.MP3 || container == MediaContainer.AAC || container == MediaContainer.OGG || audioOnlyMp4 -> true
            container == MediaContainer.MPEG_TS -> false
            audioOnlyRespCodec || isMislabeledDashM4a -> true
            responseSaysAudio -> true
            responseSaysVideo -> false
            else -> wantAudio || candSaysAudio
        }

        return when (container) {
            MediaContainer.MP3 -> ResolvedMediaFormat(
                mimeType = "audio/mpeg",
                extension = "mp3",
                isAudio = true,
                container = MediaContainer.MP3,
                qualityLabel = "MP3 Audio"
            )
            MediaContainer.AAC -> ResolvedMediaFormat(
                mimeType = "audio/aac",
                extension = "aac",
                isAudio = true,
                container = MediaContainer.AAC,
                qualityLabel = "AAC Audio"
            )
            MediaContainer.MP4 -> if (effectiveAudio) {
                ResolvedMediaFormat(
                    mimeType = "audio/mp4",
                    extension = "m4a",
                    isAudio = true,
                    container = MediaContainer.MP4,
                    qualityLabel = "M4A Audio"
                )
            } else {
                ResolvedMediaFormat(
                    mimeType = "video/mp4",
                    extension = "mp4",
                    isAudio = false,
                    container = MediaContainer.MP4,
                    qualityLabel = fallbackQualityLabel.ifBlank { "MP4" }
                )
            }
            MediaContainer.WEBM -> if (effectiveAudio) {
                ResolvedMediaFormat(
                    mimeType = "audio/webm",
                    extension = "webm",
                    isAudio = true,
                    container = MediaContainer.WEBM,
                    qualityLabel = "WebM Audio"
                )
            } else {
                ResolvedMediaFormat(
                    mimeType = "video/webm",
                    extension = "webm",
                    isAudio = false,
                    container = MediaContainer.WEBM,
                    qualityLabel = fallbackQualityLabel.ifBlank { "WebM" }
                )
            }
            MediaContainer.OGG -> ResolvedMediaFormat(
                mimeType = "audio/ogg",
                extension = "ogg",
                isAudio = true,
                container = MediaContainer.OGG,
                qualityLabel = "OGG Audio"
            )
            MediaContainer.MPEG_TS -> ResolvedMediaFormat(
                mimeType = "video/mp2t",
                extension = "ts",
                isAudio = false,
                container = MediaContainer.MPEG_TS,
                qualityLabel = fallbackQualityLabel.ifBlank { "TS Video" }
            )
            MediaContainer.UNKNOWN -> {
                val chosenMime = when {
                    cleanResponseCt.startsWith("audio/") || cleanResponseCt.startsWith("video/") -> cleanResponseCt
                    cleanCandMime.startsWith("audio/") || cleanCandMime.startsWith("video/") -> cleanCandMime
                    effectiveAudio -> "audio/mpeg"
                    else -> "video/mp4"
                }
                val isAudioFinal = chosenMime.startsWith("audio/")
                val ext = extensionForMime(chosenMime)
                ResolvedMediaFormat(
                    mimeType = chosenMime,
                    extension = ext,
                    isAudio = isAudioFinal,
                    container = containerForMime(chosenMime),
                    qualityLabel = if (isAudioFinal) ext.uppercase() + " Audio" else fallbackQualityLabel.ifBlank { ext.uppercase() }
                )
            }
        }
    }

    fun extensionForMime(mimeType: String): String {
        val m = mimeType.substringBefore(";").trim().lowercase()
        return when {
            m.contains("audio/mpeg") || m == "audio/mp3" -> "mp3"
            m.contains("audio/mp4") || m.contains("m4a") || m.contains("aac") -> "m4a"
            m.contains("audio/webm") -> "webm"
            m.contains("audio/ogg") -> "ogg"
            m.contains("audio/wav") -> "wav"
            m.contains("video/webm") -> "webm"
            m.contains("video/mp2t") -> "ts"
            m.contains("video/x-matroska") -> "mkv"
            else -> "mp4"
        }
    }
}
