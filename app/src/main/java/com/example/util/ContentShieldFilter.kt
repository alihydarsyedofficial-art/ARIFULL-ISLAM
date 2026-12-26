package com.example.util

import com.example.model.MediaItem
import com.example.model.SafetySettings

enum class ShieldBlockCategory(val labelBn: String, val labelEn: String) {
    SAFE("নিরাপদ", "Safe"),
    FAKE_THUMBNAIL("ফেক থাম্বনেইল বা ভুয়া মুভি", "Fake Thumbnail / Dummy Video"),
    TRAILER("ট্রেলার / টিজার", "Trailer / Teaser"),
    ROAST("রোস্টিং ভিডিও", "Roasting Video"),
    EXPLAIN_RECAP("এক্সপ্লেইন / রিক্যাপ ভিডিও", "Explain / Recap Video"),
    CLICKBAIT_HOOK("ভংচং / বিভ্রান্তিকর ভিডিও", "Misleading Clickbait Hook")
}

data class ShieldVerdict(
    val videoId: String,
    val category: ShieldBlockCategory,
    val confidence: Float,
    val reasonBn: String,
    val source: String = "rule",
    val detectedAtMs: Long = System.currentTimeMillis(),
    val ttlMs: Long = 72L * 60L * 60L * 1000L
) {
    val isExpired: Boolean get() = (System.currentTimeMillis() - detectedAtMs) > ttlMs
    val shouldBlock: Boolean get() = category != ShieldBlockCategory.SAFE && confidence >= 0.72f
}

data class ShieldFilterStats(
    val totalBlocked: Int = 0,
    val fakeBlocked: Int = 0,
    val trailerBlocked: Int = 0,
    val roastBlocked: Int = 0,
    val explainBlocked: Int = 0
)

data class ShieldFilterResult(
    val allowed: List<MediaItem>,
    val stats: ShieldFilterStats
)

/**
 * Layer-1 zero-latency content shield across Feed, Search, Queue, and Quick Play.
 * Blocks fake/dummy videos, trailers/teasers (default ON), roasting videos (toggle),
 * and explain/recap/clickbait hooks (toggle) in Bengali, Hindi, Urdu, and English.
 */
object ContentShieldFilter {
    private val trailerRegex = Regex(
        "(?i)\\b(official\\s*trailer|final\\s*trailer|movie\\s*trailer|trailer|official\\s*teaser|teaser|concept\\s*trailer|fan\\s*made\\s*trailer|sneak\\s*peek|official\\s*promo|curtain\\s*raiser|theatrical\\s*trailer|trailer\\s*reaction|teaser\\s*review|upcoming\\s*movie\\s*trailer|motion\\s*poster)\\b|ট্রেলার|টিজার|প্রোমো|ফার্স্ট\\s*লুক|অফিশিয়াল\\s*ট্রেলার|ট্রেইলার|ट्रेलर|टीज़र|टीजर|प्रोमो|फ़र्स्ट\\s*लुक|ٹریلر|ٹیزر"
    )

    private val roastRegex = Regex(
        "(?i)\\b(roast|roasting|roasted|savage\\s*roast|roast\\s*video|roaster|diss\\s*track|troll\\s*video|cringe\\s*roast|funny\\s*roast|exposed\\s*roast|carryminati\\s*style|reaction\\s*roast|comedy\\s*roast|tiktok\\s*roast|reels\\s*roast)\\b|রোস্ট|রোস্টিং|রোস্ট\\s*ভিডিও|রোস্টার|ট্রল\\s*ভিডিও|কটাক্ষ|ফানি\\s*রোস্ট|रोस्ट|रोस्टिंग|रोस्ट\\s*वीडियो|रोस्टर|ट्रोल\\s*वीडियो|روسٹ|روسٹنگ"
    )

    private val explainClickbaitRegex = Regex(
        "(?i)\\b(movie\\s*explained|story\\s*explained|ending\\s*explained|full\\s*movie\\s*explained|film\\s*explained|explained\\s*in\\s*(bangla|bengali|hindi|urdu|english)|movie\\s*recap|story\\s*recap|plot\\s*explained|movie\\s*review|honest\\s*review|public\\s*review|spoiler\\s*explained|breakdown|full\\s*story\\s*in\\s*\\d+\\s*min|coming\\s*soon|watch\\s*before\\s*deleted|leaked\\s*full\\s*movie|full\\s*movie\\s*facts|scene\\s*explained)\\b|এক্সপ্লেইন|এক্সপ্লেইনড|গল্প\\s*ব্যাখ্যা|মুভি\\s*ব্যাখ্যা|রিক্যাপ|মুভি\\s*রিভিউ|রিভিউ\\s*ভিডিও|ভংচং|এখন\\s*আসছে|একটু\\s*পর\\s*আসবে|কাহিনি\\s*সংক্ষেপ|कहानी\\s*एक्सप्लेन|एक्सप्लेन|रीकैप|मूवी\\s*रिव्यू|समझाया|ایکسپلین|ریکیپ"
    )

    private val spamGibberishRegex = Regex(
        "(?i)\\b(bepaly|1xbet|melbet|mostbet|linebet|bet365|betwinner|parimatch|stake\\s*casino|online\\s*casino|slot\\s*jackpot|free\\s*spins\\s*bonus|sportsbook\\s*promo|crypto\\s*giveaway\\s*live|double\\s*your\\s*btc|elon\\s*musk\\s*live\\s*giveaway)\\b"
    )

    private val fakeDummyRegex = Regex(
        "(?i)\\b(fake\\s*full\\s*movie|fan\\s*made\\s*full\\s*movie|concept\\s*movie|dummy\\s*video|prank\\s*movie|full\\s*movie\\s*in\\s*hindi\\s*dubbed\\s*\\d{4}\\s*new\\s*leaked|clickbait|scam\\s*movie|wrong\\s*movie|edited\\s*thumbnail|ai\\s*generated\\s*movie|full\\s*movie\\s*part\\s*1\\s*whatsapp|status\\s*full\\s*movie|new\\s*release\\s*full\\s*movie\\s*leak)\\b|ফেক\\s*মুভি|ভুয়া\\s*মুভি|ভুয়া\\s*মুভি|ডামি\\s*ভিডিও|নকল\\s*মুভি|এডিটেড\\s*থাম্বনেইল|লিংক\\s*ডেসক্রিপশনে|फेक\\s*मूवी|नकली\\s*फिल्म|डमी\\s*वीडियो|गलत\\s*थंबनेल"
    )

    private val fullMovieClaimRegex = Regex(
        "(?i)\\b(full\\s*movie|complete\\s*movie|full\\s*film|full\\s*natok|full\\s*episode|full\\s*cinema)\\b|ফুল\\s*মুভি|পূর্ণ\\s*সিনেমা|ফুল\\s*নাটক|পর্ব\\s*সম্পূর্ণ|फुल\\s*मूवी|पूरी\\s*फिल्म"
    )

    private val authenticTitleRegex = Regex(
        "(?i)\\b(official\\s*full\\s*movie|official\\s*full\\s*natok|full\\s*hd\\s*movie|hd\\s*full\\s*movie)\\b"
    )

    fun evaluateItem(
        item: MediaItem,
        safety: SafetySettings,
        cachedVerdict: ShieldVerdict? = null,
        activeZoneId: String = "explore"
    ): ShieldBlockCategory {
        // 1. Honor valid cached AI/Cloud forensic verdict first
        if (cachedVerdict != null && !cachedVerdict.isExpired && cachedVerdict.shouldBlock) {
            return when (cachedVerdict.category) {
                ShieldBlockCategory.FAKE_THUMBNAIL ->
                    if (safety.blockFakeVideos) ShieldBlockCategory.FAKE_THUMBNAIL else ShieldBlockCategory.SAFE
                ShieldBlockCategory.TRAILER ->
                    if (safety.blockTrailers && activeZoneId != "trailers") ShieldBlockCategory.TRAILER else ShieldBlockCategory.SAFE
                ShieldBlockCategory.ROAST ->
                    if (safety.blockRoasting) ShieldBlockCategory.ROAST else ShieldBlockCategory.SAFE
                ShieldBlockCategory.EXPLAIN_RECAP, ShieldBlockCategory.CLICKBAIT_HOOK ->
                    if (safety.blockExplainClickbait || (safety.blockFakeVideos && cachedVerdict.confidence >= 0.90f)) {
                        cachedVerdict.category
                    } else {
                        ShieldBlockCategory.SAFE
                    }
                ShieldBlockCategory.SAFE -> ShieldBlockCategory.SAFE
            }
        }

        val combined = "${item.title} ${item.channel}"

        // 2. Total Fake & Dummy Video Block (default ON)
        if (safety.blockFakeVideos) {
            if (item.possibleFakeMismatch) {
                return ShieldBlockCategory.FAKE_THUMBNAIL
            }
            if (fakeDummyRegex.containsMatchIn(combined) || spamGibberishRegex.containsMatchIn(combined)) {
                return ShieldBlockCategory.FAKE_THUMBNAIL
            }
            // Bogus "Full Movie" claim under 12 minutes on an unverified channel is classic fake/bait
            val claimsFullMovie = fullMovieClaimRegex.containsMatchIn(item.title)
            if (claimsFullMovie &&
                !item.isVerifiedChannel &&
                !item.isOfficialChannel &&
                item.durationSec in 1L..720L &&
                !authenticTitleRegex.containsMatchIn(item.title)
            ) {
                return ShieldBlockCategory.FAKE_THUMBNAIL
            }
        }

        // 3. Trailers Off (default ON)
        if (safety.blockTrailers && activeZoneId != "trailers") {
            if (trailerRegex.containsMatchIn(combined)) {
                return ShieldBlockCategory.TRAILER
            }
        }

        // 4. Roasting Video Block Category (toggleable)
        if (safety.blockRoasting) {
            if (roastRegex.containsMatchIn(combined)) {
                return ShieldBlockCategory.ROAST
            }
        }

        // 5. Explain / Recap / Clickbait Hook Block (toggleable)
        if (safety.blockExplainClickbait) {
            if (explainClickbaitRegex.containsMatchIn(combined)) {
                return ShieldBlockCategory.EXPLAIN_RECAP
            }
        }

        return ShieldBlockCategory.SAFE
    }

    fun filterItems(
        items: List<MediaItem>,
        safety: SafetySettings,
        activeZoneId: String = "explore",
        verdictLookup: (String) -> ShieldVerdict? = { null }
    ): ShieldFilterResult {
        if (items.isEmpty()) return ShieldFilterResult(emptyList(), ShieldFilterStats())
        if (!safety.blockFakeVideos && !safety.blockTrailers && !safety.blockRoasting && !safety.blockExplainClickbait) {
            return ShieldFilterResult(items, ShieldFilterStats())
        }

        val allowed = ArrayList<MediaItem>(items.size)
        var fake = 0
        var trailer = 0
        var roast = 0
        var explain = 0

        for (item in items) {
            when (evaluateItem(item, safety, verdictLookup(item.id), activeZoneId)) {
                ShieldBlockCategory.SAFE -> allowed.add(item)
                ShieldBlockCategory.FAKE_THUMBNAIL -> fake++
                ShieldBlockCategory.TRAILER -> trailer++
                ShieldBlockCategory.ROAST -> roast++
                ShieldBlockCategory.EXPLAIN_RECAP, ShieldBlockCategory.CLICKBAIT_HOOK -> explain++
            }
        }

        if (allowed.isEmpty() && items.isNotEmpty()) {
            val nonFakeOnly = safety.copy(
                blockTrailers = false,
                blockRoasting = false,
                blockExplainClickbait = false
            )
            val nonFakeFallback = items.filter { item ->
                evaluateItem(item, nonFakeOnly, verdictLookup(item.id), activeZoneId) == ShieldBlockCategory.SAFE
            }
            if (nonFakeFallback.isNotEmpty()) {
                return ShieldFilterResult(
                    allowed = nonFakeFallback,
                    stats = ShieldFilterStats(
                        totalBlocked = items.size - nonFakeFallback.size,
                        fakeBlocked = fake,
                        trailerBlocked = 0,
                        roastBlocked = 0,
                        explainBlocked = 0
                    )
                )
            }
        }

        val total = fake + trailer + roast + explain
        return ShieldFilterResult(
            allowed = allowed,
            stats = ShieldFilterStats(
                totalBlocked = total,
                fakeBlocked = fake,
                trailerBlocked = trailer,
                roastBlocked = roast,
                explainBlocked = explain
            )
        )
    }

    fun isTrailerText(text: String): Boolean = trailerRegex.containsMatchIn(text)
    fun isRoastText(text: String): Boolean = roastRegex.containsMatchIn(text)
    fun isExplainText(text: String): Boolean = explainClickbaitRegex.containsMatchIn(text)
    fun isSpamOrGibberishText(text: String): Boolean = spamGibberishRegex.containsMatchIn(text)
    fun isFakeDummyText(text: String): Boolean = fakeDummyRegex.containsMatchIn(text) || spamGibberishRegex.containsMatchIn(text)
}
