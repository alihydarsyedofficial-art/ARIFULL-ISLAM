package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SponsorSegment(
    val uuid: String,
    val startSec: Double,
    val endSec: Double,
    val category: String
) {
    val label: String
        get() = when (category.lowercase()) {
            "sponsor" -> "Sponsor"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "selfpromo" -> "Self-Promo"
            "interaction" -> "Subscribe Reminder"
            "music_offtopic" -> "Non-Music"
            else -> "Skipped Segment"
        }
}

/**
 * Real SponsorBlock client calling https://sponsor.ajay.app/api/skipSegments
 * (with optional backend proxy fallback when ISP blocks direct access).
 * In-memory 15-minute cache per video ID.
 */
object SponsorBlockClient {

    private const val CACHE_TTL_MS = 15 * 60 * 1000L
    private const val DIRECT_BASE = "https://sponsor.ajay.app/api/skipSegments"

    private data class CacheEntry(val savedAtMs: Long, val segments: List<SponsorSegment>)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    val DEFAULT_CATEGORIES = listOf("sponsor", "intro", "outro", "selfpromo", "interaction", "music_offtopic")

    private val SEGMENT_PAIR_REGEX = Regex("\"segment\"\\s*:\\s*\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)")
    private val UUID_FIELD_REGEX = Regex("\"UUID\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val CATEGORY_FIELD_REGEX = Regex("\"category\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val SEGMENTS_KEY_REGEX = Regex("\"segments\"\\s*:\\s*\\[")

    private fun extractTopLevelObjects(arrayText: String): List<String> {
        val objects = ArrayList<String>()
        var inString = false
        var escaped = false
        var depth = 0
        var objStart = -1

        for (i in arrayText.indices) {
            val ch = arrayText[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) objStart = i
                    depth++
                }
                '}' -> {
                    if (depth > 0) {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            objects.add(arrayText.substring(objStart, i + 1))
                            objStart = -1
                        }
                    }
                }
            }
        }
        return objects
    }

    private fun extractArraySlice(rawJson: String): String {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith("[")) return trimmed
        if (!trimmed.startsWith("{")) return ""
        val keyMatch = SEGMENTS_KEY_REGEX.find(trimmed) ?: return ""
        val openIdx = keyMatch.range.last
        var inString = false
        var escaped = false
        var depth = 0
        for (i in openIdx until trimmed.length) {
            val ch = trimmed[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) return trimmed.substring(openIdx, i + 1)
                }
            }
        }
        return ""
    }

    private fun unescapeSimpleJsonString(value: String): String {
        return value
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
    }

    fun parseSegmentsJson(rawJson: String): List<SponsorSegment> {
        if (rawJson.isBlank()) return emptyList()
        val arrayText = extractArraySlice(rawJson)
        if (arrayText.isEmpty()) return emptyList()
        return buildList {
            extractTopLevelObjects(arrayText).forEachIndexed { index, objText ->
                val pairMatch = SEGMENT_PAIR_REGEX.find(objText) ?: return@forEachIndexed
                val start = pairMatch.groupValues[1].toDoubleOrNull() ?: return@forEachIndexed
                val end = pairMatch.groupValues[2].toDoubleOrNull() ?: return@forEachIndexed
                if (!start.isFinite() || !end.isFinite() || end <= start + 0.5) return@forEachIndexed
                val uuid = UUID_FIELD_REGEX.find(objText)?.groupValues?.get(1)
                    ?.let(::unescapeSimpleJsonString)
                    ?.takeIf { it.isNotBlank() }
                    ?: "sb_$index"
                val category = CATEGORY_FIELD_REGEX.find(objText)?.groupValues?.get(1)
                    ?.let(::unescapeSimpleJsonString)
                    ?.takeIf { it.isNotBlank() }
                    ?: "sponsor"
                add(
                    SponsorSegment(
                        uuid = uuid,
                        startSec = start,
                        endSec = end,
                        category = category
                    )
                )
            }
        }.sortedBy { it.startSec }
    }

    fun findActiveSegment(
        segments: List<SponsorSegment>,
        currentSec: Double,
        alreadySkippedUuids: Set<String>
    ): SponsorSegment? {
        return segments.firstOrNull { seg ->
            seg.uuid !in alreadySkippedUuids &&
                currentSec >= seg.startSec &&
                currentSec < seg.endSec - 0.35
        }
    }

    suspend fun fetchSegments(
        videoId: String,
        categories: List<String> = DEFAULT_CATEGORIES,
        proxyBaseUrl: String? = null
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (!Regex("^[A-Za-z0-9_-]{11}$").matches(cleanId)) return@withContext emptyList()
        val now = System.currentTimeMillis()
        cache[cleanId]?.let { entry ->
            if (now - entry.savedAtMs < CACHE_TTL_MS) return@withContext entry.segments
        }

        val catJson = categories.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        val encodedCats = URLEncoder.encode(catJson, "UTF-8")
        val urls = buildList {
            add("$DIRECT_BASE?videoID=$cleanId&categories=$encodedCats")
            if (!proxyBaseUrl.isNullOrBlank()) {
                val base = proxyBaseUrl.trimEnd('/')
                add("$base/api/yt?action=sponsorblock&videoId=$cleanId")
            }
        }

        var segments: List<SponsorSegment> = emptyList()
        for (url in urls) {
            val res = runCatching {
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 404) return@use emptyList<SponsorSegment>()
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    parseSegmentsJson(body)
                }
            }.getOrNull()
            if (res != null) {
                segments = res
                break
            }
        }
        cache[cleanId] = CacheEntry(now, segments)
        segments
    }
}
