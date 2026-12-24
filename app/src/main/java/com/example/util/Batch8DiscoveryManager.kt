package com.example.util

import android.content.Context
import com.example.model.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

enum class UploadDateFilter(val id: String, val label: String) {
    ALL("ALL", "Any Time"),
    TODAY("TODAY", "Today"),
    WEEK("WEEK", "This Week"),
    MONTH("MONTH", "This Month"),
    YEAR("YEAR", "This Year")
}

enum class WatchedDisplayMode(val id: String, val label: String) {
    SHOW("SHOW", "Show"),
    DIM("DIM", "Dim"),
    HIDE("HIDE", "Hide")
}

data class Batch8DiscoverySettings(
    val uploadDateFilter: UploadDateFilter = UploadDateFilter.ALL, // #71
    val minDurationMin: Int = 0, // #75 (0..180)
    val maxDurationMin: Int = 180, // #75 (0..180; 180 means no upper limit)
    val regionMixEnabled: Boolean = false, // #74
    val bdRatioPct: Int = 60, // #74 (0..100)
    val pinnedQueries: List<String> = emptyList(), // #76
    val watchedMode: WatchedDisplayMode = WatchedDisplayMode.SHOW // #77
)

data class ParsedSearchOperators(
    val exactPhrases: List<String>,
    val excludedTerms: List<String>,
    val positiveTerms: List<String>,
    val apiQuery: String,
    val hasOperators: Boolean
)

data class RegionMixResult(
    val items: List<MediaItem>,
    val bdCount: Int,
    val inCount: Int,
    val otherCount: Int
)

object Batch8DiscoveryManager {
    private const val PREFS_NAME = "tricka4if_b8_discovery_v1"
    private const val KEY_JSON = "settings_json"

    private val BD_SIGNAL_REGEX = Regex(
        "(\\bbangla\\b|\\bbangladesh\\b|\\bdhaka\\b|\\bnatok\\b|\\bgojol\\b|\\bwaz\\b|\\bprothom alo\\b|\\bsomoy tv\\b|\\bjamuna tv\\b|\\bchannel i\\b|\\bchorki\\b|\\bhoichoi bd\\b|\\bবাংলা\\b|\\bবাংলাদেশ\\b)",
        RegexOption.IGNORE_CASE
    )
    private val IN_SIGNAL_REGEX = Regex(
        "(\\bhindi\\b|\\bindia\\b|\\bbollywood\\b|\\bkolkata\\b|\\btollywood\\b|\\bmumbai\\b|\\bdelhi\\b|\\baaj tak\\b|\\bzee\\b|\\bsony\\b|\\bt-series\\b|\\byrf\\b|\\bstar plus\\b|\\bhindustan\\b|\\bहिन्दी\\b|\\bहिंदी\\b)",
        RegexOption.IGNORE_CASE
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "about", "what", "when", "where",
        "how", "why", "who", "will", "have", "has", "had", "not", "but", "are", "was", "were", "been",
        "into", "out", "all", "can", "our", "more", "very", "just", "like", "video", "official", "full",
        "new", "best", "top", "live", "part", "episode", "ep", "hd", "4k", "1080p", "2024", "2025", "2026",
        "movie", "song", "music", "shorts", "short", "clip", "viral", "status", "reel", "reels",
        "ft", "vs", "by", "of", "in", "on", "at", "to", "is", "it", "be", "as", "an", "or", "no", "so"
    )

    fun loadSettings(context: Context): Batch8DiscoverySettings {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return Batch8DiscoverySettings()
        return runCatching {
            val obj = JSONObject(raw)
            val dateId = obj.optString("uploadDateFilter", "ALL")
            val watchedId = obj.optString("watchedMode", "SHOW")
            val minD = obj.optInt("minDurationMin", 0).coerceIn(0, 180)
            val maxD = obj.optInt("maxDurationMin", 180).coerceIn(minD, 180)
            val bdPct = obj.optInt("bdRatioPct", 60).coerceIn(0, 100)
            val arr = obj.optJSONArray("pinnedQueries") ?: JSONArray()
            val pins = buildList {
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.isNotEmpty()) add(q)
                }
            }.take(20)
            Batch8DiscoverySettings(
                uploadDateFilter = UploadDateFilter.entries.firstOrNull { it.id == dateId } ?: UploadDateFilter.ALL,
                minDurationMin = minD,
                maxDurationMin = maxD,
                regionMixEnabled = obj.optBoolean("regionMixEnabled", false),
                bdRatioPct = bdPct,
                pinnedQueries = pins,
                watchedMode = WatchedDisplayMode.entries.firstOrNull { it.id == watchedId } ?: WatchedDisplayMode.SHOW
            )
        }.getOrDefault(Batch8DiscoverySettings())
    }

    fun saveSettings(context: Context, settings: Batch8DiscoverySettings) {
        val obj = JSONObject().apply {
            put("uploadDateFilter", settings.uploadDateFilter.id)
            put("minDurationMin", settings.minDurationMin.coerceIn(0, 180))
            put("maxDurationMin", settings.maxDurationMin.coerceIn(settings.minDurationMin.coerceIn(0, 180), 180))
            put("regionMixEnabled", settings.regionMixEnabled)
            put("bdRatioPct", settings.bdRatioPct.coerceIn(0, 100))
            put("watchedMode", settings.watchedMode.id)
            put("pinnedQueries", JSONArray(settings.pinnedQueries.take(20)))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, obj.toString())
            .apply()
    }

    fun normalizeTimestampMs(ts: Long): Long {
        if (ts <= 0L) return 0L
        return if (ts < 1_000_000_000_000L) ts * 1000L else ts
    }

    /** #71 Upload Date Filter */
    fun filterByUploadDate(
        items: List<MediaItem>,
        filter: UploadDateFilter,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<List<MediaItem>, Int> {
        if (filter == UploadDateFilter.ALL) return items to 0
        val windowMs = when (filter) {
            UploadDateFilter.TODAY -> 24L * 60L * 60L * 1000L
            UploadDateFilter.WEEK -> 7L * 24L * 60L * 60L * 1000L
            UploadDateFilter.MONTH -> 30L * 24L * 60L * 60L * 1000L
            UploadDateFilter.YEAR -> 365L * 24L * 60L * 60L * 1000L
            UploadDateFilter.ALL -> return items to 0
        }
        val cutoff = nowMs - windowMs
        val out = mutableListOf<MediaItem>()
        var unknownCount = 0
        for (item in items) {
            val ts = normalizeTimestampMs(item.uploadedTimestamp)
            if (ts <= 0L) {
                unknownCount += 1
            } else if (ts >= cutoff) {
                out.add(item)
            }
        }
        return out to unknownCount
    }

    /** #72 Exact-Phrase & Exclude-Word Search Operators */
    fun parseSearchOperators(rawQuery: String): ParsedSearchOperators {
        val input = rawQuery.trim()
        val exact = mutableListOf<String>()
        val excluded = mutableListOf<String>()
        val positive = mutableListOf<String>()
        val regex = Regex("\"([^\"]+)\"|(-\\S+)|(\\S+)")
        for (m in regex.findAll(input)) {
            val g1 = m.groups[1]?.value?.trim()?.lowercase()
            val g2 = m.groups[2]?.value?.drop(1)?.trim('"')?.trim()?.lowercase()
            val g3 = m.groups[3]?.value?.trim()
            when {
                !g1.isNullOrEmpty() -> exact.add(g1)
                !g2.isNullOrEmpty() -> excluded.add(g2)
                !g3.isNullOrEmpty() -> positive.add(g3)
            }
        }
        val apiQuery = (positive + exact).joinToString(" ").trim().ifBlank { input }
        return ParsedSearchOperators(
            exactPhrases = exact,
            excludedTerms = excluded,
            positiveTerms = positive,
            apiQuery = apiQuery,
            hasOperators = exact.isNotEmpty() || excluded.isNotEmpty()
        )
    }

    fun matchesSearchOperators(item: MediaItem, parsed: ParsedSearchOperators): Boolean {
        if (!parsed.hasOperators) return true
        val hay = "${item.title} ${item.channel}".lowercase()
        for (phrase in parsed.exactPhrases) {
            if (!hay.contains(phrase)) return false
        }
        for (excl in parsed.excludedTerms) {
            if (excl.isNotEmpty() && hay.contains(excl)) return false
        }
        return true
    }

    /** #73 Smart Search Autocomplete (Fuzzy + History + Live Suggestions) */
    fun levenshteinDistance(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        if (abs(a.length - b.length) > 4) return 99
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    fun rankSmartSuggestions(
        query: String,
        history: List<String>,
        remoteSuggestions: List<String>,
        limit: Int = 10
    ): List<String> {
        val q = query.trim().lowercase()
        val seen = mutableSetOf<String>()
        val scored = mutableListOf<Pair<String, Int>>()

        fun addUnique(raw: String, score: Int) {
            val clean = raw.trim()
            val key = clean.lowercase()
            if (clean.isNotEmpty() && seen.add(key)) {
                scored.add(clean to score)
            }
        }

        for (h in history) {
            val hl = h.trim().lowercase()
            if (hl.isEmpty()) continue
            when {
                q.isEmpty() -> addUnique(h, 80)
                hl.startsWith(q) -> addUnique(h, 120)
                hl.contains(q) -> addUnique(h, 100)
                else -> {
                    var best = levenshteinDistance(q, hl)
                    for (w in hl.split(Regex("\\s+"))) {
                        if (abs(w.length - q.length) <= 2) {
                            best = min(best, levenshteinDistance(q, w))
                        }
                    }
                    if (best <= if (q.length >= 5) 2 else 1) {
                        addUnique(h, 92 - best * 10)
                    }
                }
            }
        }

        remoteSuggestions.forEachIndexed { idx, r ->
            val rl = r.trim().lowercase()
            if (rl.isNotEmpty()) {
                val base = (85 - idx * 3).coerceAtLeast(40)
                val boost = when {
                    q.isNotEmpty() && rl.startsWith(q) -> 15
                    q.isNotEmpty() && rl.contains(q) -> 6
                    else -> 0
                }
                addUnique(r, base + boost)
            }
        }

        return scored.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** #74 Multi-Region Feed Mixer */
    fun classifyRegion(item: MediaItem): String {
        val hay = "${item.title} ${item.channel}"
        val hasBengali = hay.any { it in '\u0980'..'\u09FF' }
        val hasDevanagari = hay.any { it in '\u0900'..'\u097F' }
        val isBd = hasBengali || BD_SIGNAL_REGEX.containsMatchIn(hay)
        val isIn = hasDevanagari || IN_SIGNAL_REGEX.containsMatchIn(hay)
        return when {
            isBd && !isIn -> "BD"
            isIn && !isBd -> "IN"
            isBd && isIn -> if (hay.contains("kolkata", ignoreCase = true) || hay.contains("tollywood", ignoreCase = true)) "IN" else "BD"
            else -> "OTHER"
        }
    }

    fun blendMultiRegion(items: List<MediaItem>, enabled: Boolean, bdRatioPct: Int): RegionMixResult {
        val bd = mutableListOf<MediaItem>()
        val ind = mutableListOf<MediaItem>()
        val other = mutableListOf<MediaItem>()
        for (item in items) {
            when (classifyRegion(item)) {
                "BD" -> bd.add(item)
                "IN" -> ind.add(item)
                else -> other.add(item)
            }
        }
        if (!enabled || (bd.isEmpty() && ind.isEmpty())) {
            return RegionMixResult(items, bd.size, ind.size, other.size)
        }
        val targetFrac = (bdRatioPct.coerceIn(0, 100)) / 100.0
        val out = mutableListOf<MediaItem>()
        var bi = 0
        var ii = 0
        var oi = 0
        while (bi < bd.size || ii < ind.size) {
            when {
                bi >= bd.size -> out.add(ind[ii++])
                ii >= ind.size -> out.add(bd[bi++])
                else -> {
                    val placed = bi + ii
                    val curFrac = if (placed == 0) 0.0 else bi.toDouble() / placed.toDouble()
                    if (curFrac <= targetFrac) out.add(bd[bi++]) else out.add(ind[ii++])
                }
            }
            if (oi < other.size && out.size % 4 == 0) {
                out.add(other[oi++])
            }
        }
        while (oi < other.size) out.add(other[oi++])
        return RegionMixResult(out, bd.size, ind.size, other.size)
    }

    /** #75 Duration Range Filter (minutes; max >= 180 means unlimited upper bound) */
    fun filterByDurationRange(items: List<MediaItem>, minMin: Int, maxMin: Int): List<MediaItem> {
        if (minMin <= 0 && maxMin >= 180) return items
        val minSec = minMin.coerceAtLeast(0) * 60L
        val hasMax = maxMin < 180
        val maxSec = maxMin * 60L
        return items.filter { item ->
            val sec = item.durationSec
            if (sec <= 0L) return@filter false
            if (sec < minSec) return@filter false
            if (hasMax && sec > maxSec) return@filter false
            true
        }
    }

    /** #76 Pinned Search Queries */
    fun togglePinnedQuery(context: Context, current: Batch8DiscoverySettings, rawQuery: String): Batch8DiscoverySettings {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return current
        val exists = current.pinnedQueries.any { it.equals(clean, ignoreCase = true) }
        val nextList = if (exists) {
            current.pinnedQueries.filterNot { it.equals(clean, ignoreCase = true) }
        } else {
            (listOf(clean) + current.pinnedQueries).take(20)
        }
        return current.copy(pinnedQueries = nextList).also { saveSettings(context, it) }
    }

    /** #79 Topic Tag Discovery */
    fun extractTopicTags(items: List<MediaItem>, maxTags: Int = 10): List<String> {
        val counts = mutableMapOf<String, Pair<String, Int>>()
        val splitter = Regex("[\\s|•·,.:;!?()\\[\\]{}\"'`~@#\$%^&*+=<>\\\\/]+")
        for (item in items) {
            val seen = mutableSetOf<String>()
            for (tok in item.title.split(splitter)) {
                val clean = tok.trim()
                if (clean.length < 3 || clean.all { it.isDigit() }) continue
                val key = clean.lowercase()
                if (key in STOP_WORDS || !seen.add(key)) continue
                val prev = counts[key]
                counts[key] = if (prev == null) clean to 1 else prev.first to (prev.second + 1)
            }
        }
        return counts.values
            .filter { it.second >= 2 }
            .sortedByDescending { it.second }
            .take(maxTags)
            .map { it.first }
    }

    /** #80 Random Good Pick ("Surprise Me") */
    fun pickSurpriseVideo(
        candidates: List<MediaItem>,
        watchedIds: Set<String>,
        blockedChannels: List<String>,
        blockedKeywords: List<String>
    ): MediaItem? {
        val bCh = blockedChannels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val bKw = blockedKeywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val safePool = candidates.filter { item ->
            if (item.channel.trim().lowercase() in bCh) return@filter false
            val hay = "${item.title} ${item.channel}".lowercase()
            bKw.none { hay.contains(it) }
        }
        if (safePool.isEmpty()) return null
        val unwatched = safePool.filterNot { it.id in watchedIds }
        val pool = if (unwatched.isNotEmpty()) unwatched else safePool
        return pool[Random.nextInt(pool.size)]
    }

    /** #78 Recent videos from a channel across loaded/cached sources */
    fun getChannelRecentVideos(channelName: String, sources: List<MediaItem>, limit: Int = 16): List<MediaItem> {
        val target = channelName.trim().lowercase()
        if (target.isEmpty()) return emptyList()
        return sources
            .filter { it.channel.trim().lowercase() == target }
            .distinctBy { it.id }
            .sortedByDescending { normalizeTimestampMs(it.uploadedTimestamp) }
            .take(limit)
    }
}
