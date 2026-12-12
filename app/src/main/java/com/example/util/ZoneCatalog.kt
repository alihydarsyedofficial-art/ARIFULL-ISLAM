package com.example.util

import com.example.model.CountryFilter
import com.example.model.MediaItem
import com.example.model.SafetySettings
import com.example.model.ZoneDefinition

object ZoneCatalog {
    private val OFFICIAL_CHANNEL_REGEX = Regex(
        "\\b(vevo|t-series|tseries|sony\\s*music|sony\\s*liv|sony\\s*sab|sony\\s*pictures|set\\s*india|zee\\s*music|zee5|zee\\s*studios|yrf|yash\\s*raj|dharma\\s*productions|red\\s*chillies|eros\\s*now|tips\\s*official|saregama|shemaroo|goldmines|pen\\s*movies|aditya\\s*movies|sun\\s*nxt|svf|eskay\\s*movies|jaaz\\s*multimedia|chorki|hoichoi|bongobd|bongo|cmv|g\\s*series|cd\\s*choice|eagle\\s*music|sangeeta|laser\\s*vision|soundtek|dhruva\\s*music|sultan\\s*entertainment|ntv|atn\\s*bangla|channel\\s*i|somoy\\s*tv|jamuna\\s*tv|independent\\s*tv|dbc\\s*news|ekattor\\s*tv|bbc|cnn|al\\s*jazeera|national\\s*geographic|netflix|prime\\s*video|disney|hotstar|marvel|warner\\s*bros|universal\\s*pictures|paramount|muse\\s*asia|ani-one|crunchyroll|peace\\s*tv|assunnah|as-sunnah|dr\\.?\\s*zakir\\s*naik)\\b",
        RegexOption.IGNORE_CASE
    )

    private val FAKE_MOVIE_TITLE_REGEX = Regex(
        "\\b(full\\s*movie|full\\s*film|hd\\s*movie|new\\s*movie|leaked\\s*movie|hindi\\s*dubbed\\s*full|bangla\\s*dubbed\\s*full)\\b|পূর্ণদৈর্ঘ্য|ফুল\\s*মুভি",
        RegexOption.IGNORE_CASE
    )

    private val CLICKBAIT_FAKE_SIGNALS_REGEX = Regex(
        "\\b(download\\s*link|link\\s*in\\s*description|telegram\\s*link|watch\\s*on\\s*app|fake\\s*trailer|fan\\s*made|concept\\s*trailer|reaction\\s*video|explained\\s*in\\s*hindi|explained\\s*in\\s*bangla|story\\s*explained)\\b",
        RegexOption.IGNORE_CASE
    )

    private val OFFICIAL_TRAILER_TITLE_REGEX = Regex(
        "\\b(official\\s*(trailer|teaser|video|music\\s*video|audio|lyrical|song|full\\s*episode|full\\s*movie)|full\\s*episode)\\b",
        RegexOption.IGNORE_CASE
    )

    private val BD_REGION_SIGNAL_REGEX = Regex(
        "\\b(bangla|bengali|bangladesh|bangladeshi|dhaka|chittagong|sylhet|dhallywood|natok|telefilm|gaan|waz|mahfil|shakib\\s*khan|apurba|afran\\s*nisho|mosharraf\\s*karim|chorki|cmv|bongobd|bongo\\s*bd|g\\s*series|eagle\\s*music|cd\\s*choice|sangeeta|laser\\s*vision|soundtek|sultan\\s*entertainment|dhruva\\s*music|coke\\s*studio\\s*bangla|somoy\\s*tv|jamuna\\s*tv|channel\\s*i|ntv|atn\\s*bangla|dbc\\s*news|independent\\s*tv|ekattor\\s*tv|rtv|deepto\\s*tv|nagorik\\s*tv|banglavision|machranga|bd\\s*cricket|tigers)\\b|বাংলাদেশ|ঢাকা|নাটক|টেলিফিল্ম|ওয়াজ|মাহফিল|শাকিব\\s*খান|অপূর্ব|নিশো|সময়\\s*টিভি|যমুনা\\s*টিভি",
        RegexOption.IGNORE_CASE
    )

    private val BD_EXCLUSIVE_BLEED_REGEX = Regex(
        "\\b(bangladesh|bangladeshi|dhaka|dhallywood|bangla\\s*natok|new\\s*natok|eid\\s*natok|chorki|cmv|bongobd|g\\s*series|cd\\s*choice|eagle\\s*music|sangeeta|laser\\s*vision|soundtek|sultan\\s*entertainment|dhruva\\s*music|coke\\s*studio\\s*bangla|somoy\\s*tv|jamuna\\s*tv|channel\\s*i|ntv\\s*natok|ntv\\s*news|dbc\\s*news|independent\\s*tv|ekattor\\s*tv|rtv\\s*drama|atn\\s*bangla|deepto\\s*tv|nagorik\\s*tv|banglavision|machranga|shakib\\s*khan|apurba|afran\\s*nisho|mosharraf\\s*karim|mizanur\\s*rahman\\s*azhari|bangla\\s*waz)\\b|বাংলাদেশ|ঢাকা|নাটক|ওয়াজ|মাহফিল|শাকিব\\s*খান|অপূর্ব|নিশো|সময়\\s*টিভি|যমুনা\\s*টিভি",
        RegexOption.IGNORE_CASE
    )

    private val IN_REGION_SIGNAL_REGEX = Regex(
        "\\b(hindi|bollywood|india|indian|mumbai|delhi|hyderabad|chennai|bengaluru|telugu|tamil|kannada|malayalam|marathi|punjabi|bhojpuri|south\\s*indian|t-?series|tseries|zee\\s*music|zee5|zee\\s*tv|zee\\s*news|sony\\s*music\\s*india|sony\\s*liv|sony\\s*sab|sony\\s*pal|set\\s*india|yrf|yash\\s*raj|dharma\\s*productions|tips\\s*official|saregama|shemaroo|goldmines|pen\\s*movies|aaj\\s*tak|abp\\s*news|ndtv|republic\\s*bharat|indiatv|colors\\s*tv|starplus|cid|crime\\s*patrol|adaalat|taarak\\s*mehta|kapil\\s*sharma|arijit\\s*singh|ipl|bcci|team\\s*india|bharat)\\b|हिन्दी|हिंदी|बॉलीवुड|भारत|इंडिया",
        RegexOption.IGNORE_CASE
    )

    private val IN_EXCLUSIVE_BLEED_REGEX = Regex(
        "\\b(bollywood|india|indian|mumbai|delhi|t-?series|tseries|sony\\s*music\\s*india|sony\\s*liv|sony\\s*sab|sony\\s*pal|set\\s*india|zee\\s*music|zee5|zee\\s*tv|zee\\s*news|yrf|yash\\s*raj|dharma\\s*productions|tips\\s*official|saregama|shemaroo|goldmines|pen\\s*movies|aaj\\s*tak|abp\\s*news|ndtv|republic\\s*bharat|indiatv|colors\\s*tv|starplus|cid\\s*full|crime\\s*patrol|adaalat|taarak\\s*mehta|kapil\\s*sharma|punjabi|tamil|telugu|kannada|malayalam|marathi|bhojpuri|ipl|bcci|bharat)\\b|हिन्दी|हिंदी|बॉलीवुड|भारत|इंडिया",
        RegexOption.IGNORE_CASE
    )

    private val KOLKATA_IN_EXCEPTION_REGEX = Regex(
        "\\b(kolkata|west\\s*bengal|svf|hoichoi|zee\\s*bangla|star\\s*jalsha|tollywood|dev|jeet|prosenjit)\\b|কলকাতা|টলিউড",
        RegexOption.IGNORE_CASE
    )

    private val BENGALI_SCRIPT_REGEX = Regex("[\\u0980-\\u09FF]")
    private val DEVANAGARI_SCRIPT_REGEX = Regex("[\\u0900-\\u097F]")

    fun matchesCrossCountryBleed(
        haystack: String,
        countryFilter: CountryFilter,
        query: String = ""
    ): Boolean {
        val text = haystack.trim()
        if (text.isEmpty()) return false
        val q = query.trim()

        return when (countryFilter) {
            CountryFilter.IN -> {
                val queryAsksForBd = Regex(
                    "\\b(bangla|bangladesh|dhaka|natok|dhallywood|shakib|waz)\\b|বাংলা|বাংলাদেশ|নাটক",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(q)
                if (queryAsksForBd) false
                else BD_EXCLUSIVE_BLEED_REGEX.containsMatchIn(text) ||
                    (BENGALI_SCRIPT_REGEX.containsMatchIn(text) && !KOLKATA_IN_EXCEPTION_REGEX.containsMatchIn(text))
            }
            CountryFilter.BD -> {
                val queryAsksForIn = Regex(
                    "\\b(hindi|bollywood|india|indian|tamil|telugu|punjabi|cid|crime\\s*patrol|adaalat|ipl|arijit|t-?series|south)\\b|হিন্দি|বলিউড|ইন্ডিয়া|ভারত|हिन्दी|हिंदी",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(q)
                if (queryAsksForIn) false
                else (IN_EXCLUSIVE_BLEED_REGEX.containsMatchIn(text) && !BD_REGION_SIGNAL_REGEX.containsMatchIn(text)) ||
                    DEVANAGARI_SCRIPT_REGEX.containsMatchIn(text)
            }
            CountryFilter.ALL -> false
        }
    }

    fun countryTrendingSuggestions(
        countryFilter: CountryFilter,
        safety: SafetySettings = SafetySettings()
    ): List<String> {
        val yr = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        if (safety.islamicMode) {
            return when (countryFilter) {
                CountryFilter.IN -> listOf(
                    "Dr Zakir Naik Hindi Urdu lecture $yr",
                    "Mufti Tariq Masood new bayan $yr",
                    "Tilawat e Quran with Urdu translation",
                    "Islamic Naat Sharif official $yr",
                    "Maulana Tariq Jameel emotional bayan",
                    "Ramadan Dua & Wazifa Hindi",
                    "Seerat un Nabi full lecture Urdu",
                    "Islamic history documentary Hindi"
                )
                CountryFilter.ALL -> listOf(
                    "Mizanur Rahman Azhari new waz $yr",
                    "Dr Zakir Naik Bangla Hindi lecture $yr",
                    "Bangla Quran Tafsir & Tilawat",
                    "Shaykh Ahmadullah question answer",
                    "Mufti Tariq Masood new bayan $yr",
                    "Bangla Islamic Gojol & Naat official",
                    "Dua Mahfil & Monajat Bangla",
                    "Ramadan special Islamic waz $yr"
                )
                CountryFilter.BD -> listOf(
                    "Mizanur Rahman Azhari new waz $yr",
                    "Bangla new waz mahfil official $yr",
                    "Bangla Quran Tafsir full lecture",
                    "Shaykh Ahmadullah question answer",
                    "Bangla Islamic Gojol official $yr",
                    "Dua Mahfil & Monajat Bangla",
                    "Dr Zakir Naik Bangla lecture",
                    "Ramadan special Bangla waz"
                )
            }
        }
        if (safety.kidsZone) {
            return when (countryFilter) {
                CountryFilter.IN -> listOf(
                    "Motu Patlu new episode Hindi $yr",
                    "Chhota Bheem full episode Hindi",
                    "Hindi kids rhymes & poems",
                    "Science experiments for kids Hindi",
                    "Panchatantra moral stories Hindi",
                    "ABC phonics & numbers for kids",
                    "Drawing and craft for kids Hindi",
                    "Kids educational animation Hindi $yr"
                )
                CountryFilter.ALL -> listOf(
                    "Meena Cartoon Bangla full episode",
                    "Motu Patlu new episode Hindi $yr",
                    "Thakumar Jhuli Bangla cartoon",
                    "Chhota Bheem full episode Hindi",
                    "Bangla Chora Gaan & Hindi Rhymes",
                    "Kids science & drawing craft",
                    "Panchatantra & Rupkotha moral stories",
                    "Educational cartoons Bangla Hindi $yr"
                )
                CountryFilter.BD -> listOf(
                    "Meena Cartoon Bangla full episode",
                    "Thakumar Jhuli Bangla cartoon",
                    "Bangla Chora Gaan for kids",
                    "Bangla moral stories Rupkotha",
                    "Kids drawing & craft Bangla",
                    "Bangla alphabet Bornomala song",
                    "Educational cartoon Bangla $yr",
                    "Science fun for students Bangla"
                )
            }
        }
        return when (countryFilter) {
            CountryFilter.IN -> listOf(
                "Bollywood new songs $yr T-Series official",
                "South Indian Hindi dubbed full movie $yr",
                "Arijit Singh latest official hits $yr",
                "Indian cricket highlights IPL $yr",
                "CID new full episode Sony official",
                "India smartphone tech review Hindi $yr",
                "Indian standup comedy latest $yr",
                "Indian street food vlog Mumbai Delhi"
            )
            CountryFilter.ALL -> listOf(
                "Bangla new natok $yr CMV official",
                "Bollywood new songs $yr T-Series official",
                "Bangladeshi new song $yr official video",
                "South Indian Hindi dubbed full movie $yr",
                "Bangladesh & India cricket highlights $yr",
                "Arijit Singh & Coke Studio Bangla hits",
                "CID & Bangla comedy drama full episode",
                "Bangla & Hindi smartphone tech review $yr"
            )
            CountryFilter.BD -> listOf(
                "Bangla new natok $yr CMV official",
                "Bangladeshi new song $yr official video",
                "Shakib Khan Bangladeshi full movie",
                "Coke Studio Bangla official songs",
                "Bangladesh cricket highlights $yr",
                "Bangla tech & smartphone review $yr",
                "Dhaka street food & travel vlog",
                "Bangla new comedy drama telefilm $yr"
            )
        }
    }

    private val LATEST_MOVIE_NATOK_INCLUDE_REGEX = Regex(
        "\\b(full\\s*movie|new\\s*movie|latest\\s*movie|movie|film|cinema|natok|new\\s*natok|latest\\s*natok|telefilm|full\\s*drama|eid\\s*natok|web\\s*film|hindi\\s*dubbed|bangla\\s*dubbed)\\b|মুভি|সিনেমা|ছায়াছবি|নাটক|টেলিফিল্ম",
        RegexOption.IGNORE_CASE
    )
    private val LATEST_MOVIE_NATOK_EXCLUDE_REGEX = Regex(
        "\\b(trailer|teaser|shorts|#shorts|reaction|review|ringtone|status|breaking\\s*news|live\\s*news|waz|mahfil|vlog|vlogs|blog|blogs|daily\\s*vlog|travel\\s*vlog|food\\s*vlog|lifestyle\\s*vlog|podcast|interview|behind\\s*the\\s*scenes|making\\s*of|explained|recap|summary|roast|prank|gameplay|unboxing|public\\s*reaction|box\\s*office\\s*collection|shooting\\s*vlog)\\b|ট্রেলার|টিজার|ওয়াজ|সংবাদ|ভ্লগ|ব্লগ|রিভিউ|ইন্টারভিউ|পডকাস্ট",
        RegexOption.IGNORE_CASE
    )

    fun isLatestMovieOrNatok(item: MediaItem): Boolean {
        if (item.isShort) return false
        if (!UrlSecurity.isValidYouTubeId(item.id)) return false
        val hay = "${item.title} ${item.channel}"
        if (LATEST_MOVIE_NATOK_EXCLUDE_REGEX.containsMatchIn(hay)) return false
        if (!LATEST_MOVIE_NATOK_INCLUDE_REGEX.containsMatchIn(hay)) return false
        // Must either be >= 14 minutes long or have unknown duration (0s) with explicit full movie/natok wording
        return item.durationSec == 0L || item.durationSec >= 840L
    }

    fun annotateAuthenticity(item: MediaItem, query: String = ""): MediaItem {
        val title = item.title
        val channel = item.channel
        val isOfficial = item.isOfficialChannel || OFFICIAL_CHANNEL_REGEX.containsMatchIn(channel)
        val isVerified = item.isVerifiedChannel
        val isMovieClaim = FAKE_MOVIE_TITLE_REGEX.containsMatchIn(title)
        val hasFakeSignals = CLICKBAIT_FAKE_SIGNALS_REGEX.containsMatchIn(title)
        val shortFakeMovie = isMovieClaim && item.durationSec in 1L..1499L && !isVerified && !isOfficial
        val possibleFake = item.possibleFakeMismatch || shortFakeMovie || (hasFakeSignals && !isVerified && !isOfficial)

        var score = 45
        if (isVerified) score += 32
        if (isOfficial) score += 26
        if (OFFICIAL_TRAILER_TITLE_REGEX.containsMatchIn(title)) score += 6
        if (item.viewsCount >= 500_000L) score += 8
        else if (item.viewsCount >= 50_000L) score += 4
        if (isMovieClaim && item.durationSec >= 3600L) score += 10
        if (shortFakeMovie) score -= 42
        if (hasFakeSignals && !isVerified && !isOfficial) score -= 24
        if (isNoiseOrClickbait(title) && !isVerified && !isOfficial) score -= 14

        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.length >= 3 && title.lowercase().contains(cleanQuery)) {
            score += 6
        }

        return item.copy(
            isVerifiedChannel = isVerified,
            isOfficialChannel = isOfficial,
            authenticityScore = score.coerceIn(0, 100),
            possibleFakeMismatch = possibleFake
        )
    }

    fun rankAndFilterByAuthenticity(
        items: List<MediaItem>,
        verifiedOnly: Boolean = false,
        countryFilter: CountryFilter = CountryFilter.BD,
        query: String = ""
    ): List<MediaItem> {
        val annotated = items.map { annotateAuthenticity(it, query) }
        val verifiedFiltered = if (verifiedOnly) {
            val strict = annotated.filter { item ->
                !item.possibleFakeMismatch &&
                    (item.isVerifiedChannel || item.isOfficialChannel || item.authenticityScore >= 60)
            }
            strict.ifEmpty { annotated.filterNot { it.possibleFakeMismatch } }
        } else {
            annotated
        }

        val regionFiltered = if (countryFilter == CountryFilter.IN || countryFilter == CountryFilter.BD) {
            val clean = verifiedFiltered.filterNot { item ->
                matchesCrossCountryBleed("${item.title} ${item.channel}", countryFilter, query)
            }
            clean.ifEmpty { verifiedFiltered }
        } else {
            verifiedFiltered
        }

        return regionFiltered
            .mapIndexed { idx, item ->
                val hay = "${item.title} ${item.channel}"
                var rankScore = item.authenticityScore
                if (matchesCrossCountryBleed(hay, countryFilter, query)) {
                    rankScore -= 80
                }
                if (countryFilter == CountryFilter.BD && BD_REGION_SIGNAL_REGEX.containsMatchIn(hay)) {
                    rankScore += 28
                } else if (countryFilter == CountryFilter.IN && IN_REGION_SIGNAL_REGEX.containsMatchIn(hay)) {
                    rankScore += 28
                }
                if (item.possibleFakeMismatch) rankScore -= 30
                Triple(item, rankScore, idx)
            }
            .sortedWith(
                compareByDescending<Triple<MediaItem, Int, Int>> { it.second }
                    .thenBy { it.third }
            )
            .map { it.first }
    }
    val ZONES: List<ZoneDefinition> = listOf(
        ZoneDefinition(
            id = "explore",
            label = "Normal YouTube",
            query = "trending viral youtube videos music movies tech sports",
            keywords = emptyList(),
            isKidsSafe = false
        ),
        ZoneDefinition(
            id = "shorts",
            label = "Shorts",
            query = "viral trending youtube shorts #shorts",
            keywords = listOf("shorts", "#shorts", "#short", "short"),
            isKidsSafe = false
        ),
        ZoneDefinition(
            id = "new_movies",
            label = "New Movies & Natok",
            query = "new full movie 2026 2025 bangla hindi latest natok full drama hd",
            keywords = listOf(
                "new movie", "latest movie", "full movie", "new natok", "latest natok",
                "natok", "telefilm", "cinema", "film", "মুভি", "নতুন মুভি", "নাটক", "নতুন নাটক", "টেলিফিল্ম", "সিনেমা"
            ),
            requiredGroups = listOf(
                listOf(
                    "full movie", "movie", "film", "cinema", "natok", "telefilm", "drama",
                    "মুভি", "ছায়াছবি", "সিনেমা", "নাটক", "টেলিফিল্ম"
                )
            ),
            excludeKeywords = listOf(
                "trailer", "teaser", "reaction", "review", "shorts", "#shorts", "status", "ringtone",
                "waz", "ওয়াজ", "news", "সংবাদ", "live news",
                "vlog", "vlogs", "blog", "blogs", "daily vlog", "travel vlog", "food vlog",
                "podcast", "interview", "explained", "recap", "gameplay", "unboxing", "roast", "prank",
                "ভ্লগ", "ব্লগ", "রিভিউ"
            )
        ),
        ZoneDefinition(
            id = "movie_zone",
            label = "Movie Zone",
            query = "full movie hd cinema 2025 2026",
            keywords = listOf("full movie", "movie", "film", "cinema", "মুভি", "ছায়াছবি"),
            requiredGroups = listOf(
                listOf("full movie", "movie", "film", "cinema", "মুভি", "ছায়াছবি")
            ),
            excludeKeywords = listOf(
                "trailer", "teaser", "review", "reaction", "explained", "recap", "natok", "নাটক",
                "waz", "ওয়াজ", "news", "shorts", "status",
                "vlog", "vlogs", "blog", "blogs", "daily vlog", "podcast", "interview", "gameplay", "unboxing",
                "ভ্লগ", "ব্লগ", "রিভিউ"
            )
        ),
        ZoneDefinition(
            id = "bangla_movie",
            label = "বাংলা মুভি",
            query = "bangla full movie bengali cinema",
            keywords = listOf("bangla", "বাংলা", "bengali", "dhallywood", "tollywood", "movie", "মুভি", "ছায়াছবি"),
            requiredGroups = listOf(
                listOf("bangla", "বাংলা", "bengali", "dhallywood", "kolkata", "shakib", "dev", "jeet", "চঞ্চল", "শাকিব"),
                listOf("movie", "film", "cinema", "মুভি", "ছায়াছবি", "সিনেমা", "পূর্ণদৈর্ঘ্য")
            ),
            excludeKeywords = listOf("natok", "নাটক", "waz", "ওয়াজ", "news", "সংবাদ", "trailer", "teaser", "review", "reaction", "song", "gaan", "গান", "shorts", "status")
        ),
        ZoneDefinition(
            id = "hindi_movie",
            label = "হিন্দি মুভি",
            query = "bollywood hindi full movie",
            keywords = listOf("hindi", "bollywood", "হিন্দি", "movie", "film"),
            requiredGroups = listOf(
                listOf("hindi", "bollywood", "হিন্দি", "south hindi", "hindi dubbed"),
                listOf("movie", "film", "cinema", "মুভি", "full movie")
            ),
            excludeKeywords = listOf("bangla dubbed", "বাংলা ডাবিং", "trailer", "teaser", "review", "reaction", "song", "jukebox", "natok", "waz", "news", "shorts")
        ),
        ZoneDefinition(
            id = "hindi_bangla_dub",
            label = "হিন্দি বাংলা ডাবিং",
            query = "hindi movie bangla dubbed full movie",
            keywords = listOf("bangla dubbed", "bangla dub", "বাংলা ডাবিং", "ডাবিং", "dubbed in bangla"),
            requiredGroups = listOf(
                listOf("bangla dubbed", "bangla dub", "বাংলা ডাবিং", "ডাবিং", "dubbed in bangla", "bengali dubbed")
            ),
            excludeKeywords = listOf("trailer", "teaser", "review", "shorts", "waz", "news")
        ),
        ZoneDefinition(
            id = "bd_movies",
            label = "বাংলাদেশি মুভিজ",
            query = "bangladeshi full movie dhallywood shakib khan",
            keywords = listOf("bangladeshi", "dhallywood", "বাংলাদেশি", "shakib khan", "শাকিব খান", "bd movie"),
            requiredGroups = listOf(
                listOf("bangladeshi", "dhallywood", "বাংলাদেশি", "shakib", "শাকিব", "manna", "মান্না", "dipjol", "ডিপজল", "salman shah", "চঞ্চল", "bangla movie", "বাংলা মুভি"),
                listOf("movie", "film", "cinema", "মুভি", "ছায়াছবি", "সিনেমা", "dhallywood")
            ),
            excludeKeywords = listOf("kolkata", "tollywood", "natok", "নাটক", "waz", "ওয়াজ", "news", "trailer", "review", "song", "gaan", "গান", "shorts")
        ),
        ZoneDefinition(
            id = "indian_bangla_movie",
            label = "ভারতীয় বাংলা মুভি",
            query = "kolkata bangla full movie tollywood dev jeet",
            keywords = listOf("kolkata", "tollywood", "dev", "jeet", "prosenjit", "svf", "eskay", "ভারতীয় বাংলা", "কলকাতা"),
            requiredGroups = listOf(
                listOf("kolkata", "tollywood", "dev", "jeet", "prosenjit", "svf", "eskay", "ভারতীয়", "কলকাতা", "অঙ্কুশ", "সোহম", "মিমি", "কোয়েল"),
                listOf("movie", "film", "cinema", "মুভি", "সিনেমা", "bangla", "বাংলা")
            ),
            excludeKeywords = listOf("natok", "নাটক", "waz", "news", "trailer", "teaser", "review", "shorts")
        ),
        ZoneDefinition(
            id = "natok",
            label = "নাটক (Natok)",
            query = "bangla new natok full drama",
            keywords = listOf("natok", "নাটক", "telefilm", "টেলিফিল্ম"),
            requiredGroups = listOf(
                listOf("natok", "নাটক", "telefilm", "টেলিফিল্ম", "drama")
            ),
            excludeKeywords = listOf("full movie", "মুভি", "waz", "ওয়াজ", "news", "shorts", "status", "trailer")
        ),
        ZoneDefinition(
            id = "bajibala_natok",
            label = "বাজিবালা নাটক",
            query = "bajibala natok bangla বাজিবালা নাটক",
            keywords = listOf("bajibala", "বাজিবালা", "baji bala"),
            requiredGroups = listOf(
                listOf("bajibala", "বাজিবালা", "baji bala", "bajibalaa")
            ),
            excludeKeywords = listOf("waz", "news", "shorts")
        ),
        ZoneDefinition(
            id = "anime",
            label = "Anime",
            query = "anime full episode eng sub",
            keywords = listOf("anime", "naruto", "one piece", "demon slayer", "jujutsu", "dragon ball", "attack on titan", "bleach", "isekai", "muse asia", "ani-one"),
            requiredGroups = listOf(
                listOf("anime", "naruto", "one piece", "demon slayer", "jujutsu", "dragon ball", "attack on titan", "bleach", "isekai", "muse asia", "ani-one", "crunchyroll", "manga")
            ),
            excludeKeywords = listOf("natok", "waz", "news", "cid", "crime patrol", "bollywood", "bangla movie", "shorts")
        ),
        ZoneDefinition(
            id = "cid",
            label = "CID",
            query = "cid full episode acp pradyuman daya",
            keywords = listOf("cid", "acp pradyuman", "daya", "abhijeet", "freddy", "cid bangla", "cid bengali"),
            requiredGroups = listOf(
                listOf("cid", "c.i.d", "acp pradyuman", "inspector daya", "abhijeet", "cid bangla", "cid bengali")
            ),
            excludeKeywords = listOf("crime patrol", "adaalat", "savdhaan", "gopal bhar", "natok", "waz", "news", "shorts")
        ),
        ZoneDefinition(
            id = "gopal_bhar",
            label = "Gopal Bhar",
            query = "gopal bhar bangla cartoon full episode",
            keywords = listOf("gopal bhar", "গোপাল ভাঁড়", "gopal var", "গোপাল ভার"),
            requiredGroups = listOf(
                listOf("gopal bhar", "গোপাল ভাঁড়", "gopal var", "গোপাল ভার", "gopalbhar")
            ),
            excludeKeywords = listOf("cid", "crime patrol", "adaalat", "waz", "news", "shorts"),
            isKidsSafe = true
        ),
        ZoneDefinition(
            id = "adaalat",
            label = "Adaalat",
            query = "adaalat full episode kd pathak",
            keywords = listOf("adaalat", "kd pathak", "k.d. pathak", "আদালত"),
            requiredGroups = listOf(
                listOf("adaalat", "kd pathak", "k.d. pathak", "আদালত")
            ),
            excludeKeywords = listOf("cid", "crime patrol", "gopal bhar", "waz", "news", "shorts")
        ),
        ZoneDefinition(
            id = "crime_patrol",
            label = "Crime Patrol",
            query = "crime patrol full episode",
            keywords = listOf("crime patrol", "ক্রাইম পেট্রোল", "crime patrol satark", "crime patrol dastak"),
            requiredGroups = listOf(
                listOf("crime patrol", "ক্রাইম পেট্রোল")
            ),
            excludeKeywords = listOf("cid", "adaalat", "gopal bhar", "natok", "waz", "news", "shorts")
        ),
        ZoneDefinition(
            id = "cartoon_zone",
            label = "Cartoon Zone",
            query = "kids cartoon animation full episode",
            keywords = listOf("cartoon", "কার্টুন", "animation", "motu patlu", "doraemon", "oggy", "tom and jerry", "chhota bheem", "shinchan", "ben 10", "meena", "thakumar jhuli"),
            requiredGroups = listOf(
                listOf("cartoon", "কার্টুন", "animation", "motu patlu", "doraemon", "oggy", "tom and jerry", "chhota bheem", "shinchan", "ben 10", "meena", "thakumar jhuli", "রূপকথা", "gopal bhar")
            ),
            excludeKeywords = listOf("crime patrol", "cid", "adaalat", "horror", "18+", "waz", "news", "full movie", "shorts"),
            isKidsSafe = true
        ),
        ZoneDefinition(
            id = "b_praak",
            label = "B Praak (B Parak)",
            query = "B Praak hit songs official music video jukebox",
            keywords = listOf("b praak", "bpraak", "b parak", "bparak", "বি প্রাক", "বি পারাক", "filhall", "mann bharryaa", "teri mitti", "ranjha", "pachtaoge", "qismat", "jaani"),
            requiredGroups = listOf(
                listOf("b praak", "bpraak", "b parak", "bparak", "বি প্রাক", "বি পারাক", "filhall", "mann bharryaa", "teri mitti", "pachtaoge", "saari duniya jalaa denge", "ranjha")
            ),
            excludeKeywords = listOf("natok", "নাটক", "waz", "ওয়াজ", "ওয়াজ", "cartoon", "cid", "crime patrol", "shorts")
        ),
        ZoneDefinition(
            id = "old_is_gold",
            label = "Old Is Gold",
            query = "old is gold hindi bangla classic evergreen songs",
            keywords = listOf("old", "classic", "retro", "evergreen", "kishore kumar", "lata mangeshkar", "manna dey", "rafi", "asha bhosle", "hemanta", "পুরনো গান", "old is gold"),
            requiredGroups = listOf(
                listOf("old", "classic", "retro", "evergreen", "kishore", "lata", "manna", "rafi", "asha", "hemanta", "90s", "80s", "70s", "পুরনো", "gold"),
                listOf("song", "songs", "gaan", "গান", "music", "jukebox", "hits", "melody", "classic")
            ),
            excludeKeywords = listOf("natok", "waz", "news", "cid", "crime patrol", "trailer", "shorts"),
            isKidsSafe = true
        ),
        ZoneDefinition(
            id = "hindi_song",
            label = "Hindi Song",
            query = "latest hindi songs bollywood music video",
            keywords = listOf("hindi song", "bollywood song", "arijit singh", "atif aslam", "shreya ghoshal", "jubin nautiyal", "t-series", "jukebox"),
            requiredGroups = listOf(
                listOf("hindi", "bollywood", "arijit", "atif", "shreya", "jubin", "sonu nigam", "armaan", "darshan", "pritam", "t-series", "zee music", "tips"),
                listOf("song", "songs", "music", "jukebox", "audio", "lyrical", "video song", "hits", "lofi", "mashup")
            ),
            excludeKeywords = listOf("full movie", "natok", "waz", "news", "cid", "crime patrol", "cartoon", "shorts"),
            isKidsSafe = true
        ),
        ZoneDefinition(
            id = "bangla_natok",
            label = "Bangla Natok",
            query = "bangla natok 2025 2026 full drama",
            keywords = listOf("bangla natok", "বাংলা নাটক", "natok", "নাটক"),
            requiredGroups = listOf(
                listOf("bangla", "বাংলা", "bengali", "eid", "ঈদ", "cmv", "eagle", "cd choice", "g series", "sultan", "mosharraf", "apurba", "afran nisho", "farhan", "tawsif", "niloy"),
                listOf("natok", "নাটক", "telefilm", "টেলিফিল্ম", "drama")
            ),
            excludeKeywords = listOf("full movie", "মুভি", "waz", "ওয়াজ", "news", "song", "gaan", "গান", "shorts")
        ),
        ZoneDefinition(
            id = "bangla_gaan",
            label = "Bangla Gaan",
            query = "bangla gaan bengali music video song",
            keywords = listOf("bangla gaan", "বাংলা গান", "bangla song", "bengali song"),
            requiredGroups = listOf(
                listOf("bangla", "বাংলা", "bengali", "dhaka", "kolkata", "habib", "tahsan", "imran", "minar", "james", "ayub bachchu", "arnob", "anupam", "arijit bangla", "g series", "sangeeta"),
                listOf("gaan", "গান", "song", "songs", "music", "jukebox", "lyrical", "audio", "hits")
            ),
            excludeKeywords = listOf("full movie", "natok", "নাটক", "waz", "ওয়াজ", "news", "cid", "shorts"),
            isKidsSafe = true
        ),
        ZoneDefinition(
            id = "islamic_zone",
            label = "ইসলামিক জোন (Islamic)",
            query = "bangla islamic waz dua mahfil quran tilawat tafsir",
            keywords = listOf("islamic", "islam", "waz", "ওয়াজ", "ওয়াজ", "dua mahfil", "দোয়া মাহফিল", "দোয়া মাহফিল", "mahfil", "মাহফিল", "quran", "কুরআন", "কোরআন", "tilawat", "তেলাওয়াত", "tafsir", "তাফসীর", "হাদিস", "hadith", "monajat", "মোনাজাত"),
            requiredGroups = listOf(
                listOf("islamic", "islam", "ইসলামিক", "ইসলামী", "waz", "ওয়াজ", "ওয়াজ", "mahfil", "মাহফিল", "dua", "দোয়া", "দোয়া", "monajat", "মোনাজাত", "quran", "কুরআন", "কোরআন", "tafsir", "তাফসীর", "তাফসির", "bayan", "বয়ান", "বয়ান", "hadith", "হাদিস", "khutbah", "খুতবা", "mizanur", "azhari", "আযহারী", "ahmadullah", "আহমাদুল্লাহ", "zakir naik", "জাকির", "sayedee", "সাঈদী", "amir hamza", "আমির হামজা", "abu taha", "আবু ত্বহা", "mufti", "মুফতি", "maulana", "মাওলানা", "gojol", "গজল", "nasheed")
            ),
            excludeKeywords = listOf("full movie", "natok", "নাটক", "cid", "crime patrol", "cartoon", "bollywood", "hindi song", "bangla gaan", "item song", "dj remix", "shorts"),
            isKidsSafe = true,
            isIslamic = true
        ),
        ZoneDefinition(
            id = "waz_mahfil",
            label = "ওয়াজ মাহফিল (Waz)",
            query = "bangla new waz mahfil tafsir bayan islamic lecture",
            keywords = listOf("waz", "ওয়াজ", "ওয়াজ", "tafsir", "তাফসীর", "তাফসির", "bayan", "বয়ান", "বয়ান", "mahfil", "মাহফিল", "azhari"),
            requiredGroups = listOf(
                listOf("waz", "waaz", "ওয়াজ", "ওয়াজ", "tafsir", "তাফসীর", "তাফসির", "bayan", "বয়ান", "বয়ান", "khutbah", "খুতবা", "জলসা", "jalsa", "ওয়াজ মাহফিল", "ওয়াজ মাহফিল", "waz mahfil", "mizanur rahman", "azhari", "আযহারী", "আজহারী", "ahmadullah", "আহমাদুল্লাহ", "sayedee", "সাঈদী", "amir hamza", "আমির হামজা", "abu taha", "আবু ত্বহা", "mufti", "মুফতি", "maulana", "মাওলানা", "allama", "আল্লামা", "hujur", "হুজুর")
            ),
            excludeKeywords = listOf("full movie", "movie", "মুভি", "natok", "নাটক", "cid", "crime patrol", "adaalat", "cartoon", "কার্টুন", "gopal bhar", "anime", "b praak", "bollywood", "item song", "hindi song", "bangla gaan", "gaan", "গান", "music video", "dj remix", "prank", "roast", "comedy", "tiktok", "reels", "#shorts"),
            isKidsSafe = true,
            isIslamic = true
        ),
        ZoneDefinition(
            id = "dua_mahfil",
            label = "দোয়া মাহফিল (Dua Mahfil)",
            query = "bangla dua mahfil monajat munajat special dua",
            keywords = listOf("dua", "doa", "দোয়া", "দোয়া", "monajat", "munajat", "মোনাজাত", "মুনাজাত", "dua mahfil", "দোয়া মাহফিল", "দোয়া মাহফিল"),
            requiredGroups = listOf(
                listOf("dua", "doa", "দোয়া", "দোয়া", "monajat", "munajat", "মোনাজাত", "মুনাজাত", "dua mahfil", "doa mahfil", "দোয়া মাহফিল", "দোয়া মাহফিল", "দোয়ার মাহফিল", "দোয়ার মাহফিল")
            ),
            excludeKeywords = listOf("full movie", "movie", "মুভি", "natok", "নাটক", "cid", "crime patrol", "adaalat", "cartoon", "কার্টুন", "gopal bhar", "anime", "b praak", "bollywood", "item song", "hindi song", "bangla gaan", "gaan", "গান", "music video", "dj remix", "prank", "roast", "comedy", "tiktok", "reels", "#shorts"),
            isKidsSafe = true,
            isIslamic = true
        ),
        ZoneDefinition(
            id = "zakir_naik",
            label = "Dr. Zakir Naik (Bangla/Hindi)",
            query = "dr zakir naik bangla hindi lecture",
            keywords = listOf("zakir naik", "জাকির নায়েক", "dr zakir", "peace tv"),
            requiredGroups = listOf(
                listOf("zakir naik", "জাকির নায়েক", "dr zakir", "dr. zakir")
            ),
            excludeKeywords = listOf("song", "movie", "natok", "cid", "cartoon", "shorts"),
            isKidsSafe = true,
            isIslamic = true
        )
    )

    private val VLOG_CLICKBAIT_NOISE = listOf(
        "my daily vlog",
        "morning routine",
        "prank gone wrong",
        "reacting to",
        "#shorts",
        "shorts #",
        "unboxing",
        "clickbait",
        "gone sexual",
        "18+ hot",
        "kissing prank"
    )

    private val ADULT_BLOCK_TERMS = listOf(
        "18+",
        "১৮+",
        "nsfw",
        "xxx",
        "uncensored",
        "adult only",
        "hot video",
        "hot romance",
        "hot scene",
        "bold scene",
        "intimate scene",
        "bed scene",
        "nude",
        "nudity",
        "porn",
        "pornography",
        "erotic",
        "sex",
        "sexy",
        "bikini",
        "lingerie",
        "topless",
        "strip",
        "stripping",
        "camgirl",
        "onlyfans",
        "xvideos",
        "pornhub",
        "xhamster",
        "xnxx",
        "hentai",
        "ecchi",
        "bdsm",
        "fetish",
        "kissing prank",
        "gone sexual",
        "অশ্লীল",
        "হট সিন",
        "রোমান্টিক সিন"
    )

    private val KIDS_BLOCK_TERMS = listOf(
        "crime patrol", "horror", "murder", "blood", "kill", "18+", "hot", "scary", "ghost"
    )

    private val SEARCH_STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "this", "that", "new", "best", "top", "latest",
        "full", "hd", "4k", "video", "official", "2024", "2025", "2026"
    )

    private val ASCII_TERM_RE = Regex("^[a-z0-9\\s.'+\\-#]+$", RegexOption.IGNORE_CASE)
    private val WORD_REGEX_CACHE = HashMap<String, Regex>()

    fun containsTerm(haystackLower: String, rawTerm: String): Boolean {
        val term = rawTerm.trim().lowercase()
        if (term.isEmpty()) return false
        if (!ASCII_TERM_RE.matches(term) || term.contains('+') || term.startsWith('#')) {
            return haystackLower.contains(term)
        }
        val regex = synchronized(WORD_REGEX_CACHE) {
            WORD_REGEX_CACHE.getOrPut(term) {
                val parts = term.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val escaped = parts.joinToString("\\s+") { Regex.escape(it) }
                Regex("(?<![a-z0-9])(?:$escaped)(?![a-z0-9])", RegexOption.IGNORE_CASE)
            }
        }
        return regex.containsMatchIn(haystackLower)
    }

    fun findById(id: String): ZoneDefinition {
        val normalized = if (id == "b_farak") "b_praak" else id
        return ZONES.firstOrNull { it.id == normalized } ?: ZONES.first()
    }

    fun isNoiseOrClickbait(title: String): Boolean {
        val lower = title.lowercase()
        return VLOG_CLICKBAIT_NOISE.any { containsTerm(lower, it) }
    }

    fun isAdultOrExplicitText(haystackLower: String): Boolean {
        if (haystackLower.isBlank()) return false
        if (ADULT_BLOCK_TERMS.any { containsTerm(haystackLower, it) }) return true
        return Regex("(?:^|[^a-z0-9])(?:18|21)\\s*\\+(?=$|[^a-z0-9])|\\b(?:18|21)\\s*plus\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(haystackLower)
    }

    fun passesSafetyFilter(item: MediaItem, safety: SafetySettings): Boolean {
        val hay = "${item.title} ${item.channel}".lowercase()

        if (safety.safe18Plus && isAdultOrExplicitText(hay)) {
            return false
        }

        if (safety.kidsZone && (KIDS_BLOCK_TERMS.any { containsTerm(hay, it) } || !KidsModeFilter.isAllowed(item))) {
            return false
        }

        if (safety.islamicMode && !IslamicModeFilter.isAllowed(item)) {
            return false
        }

        if (safety.verifiedOnly) {
            val checked = annotateAuthenticity(item)
            if (checked.possibleFakeMismatch) return false
            if (!checked.isVerifiedChannel && !checked.isOfficialChannel && checked.authenticityScore < 60) {
                return false
            }
        }

        return true
    }

    data class SafetyQueryCheck(
        val allowed: Boolean,
        val isIslamic: Boolean,
        val isKidsSafe: Boolean,
        val reason: String? = null
    )

    private val GENERIC_MUSIC_QUERY_TERMS = listOf(
        "song", "songs", "gaan", "গান", "music", "dj", "remix", "bollywood", "hindi song",
        "bangla song", "bangla gaan", "b praak", "b parak", "arijit", "atif aslam", "movie",
        "cinema", "natok", "নাটক", "drama", "item song", "party song", "dance", "rap"
    )

    private val ISLAMIC_CONTEXT_QUERY_TERMS = listOf(
        "islam", "islamic", "waz", "waaz", "dua", "doa", "mahfil", "tafsir", "bayan", "quran",
        "qur'an", "surah", "hadith", "naat", "nasheed", "hamd", "gojol", "azhari", "zakir",
        "ahmadullah", "sayedee", "mufti", "maulana", "khutbah", "namaz", "ramadan", "monajat",
        "ওয়াজ", "দোয়া", "মাহফিল", "মোনাজাত", "কুরআন", "কোরআন", "গজল",
        "তাফসীর", "হাদিস", "ইসলামিক", "ইসলামী", "সূরা"
    )

    fun validateSafetySearchQuery(
        query: String,
        safety: SafetySettings,
        zoneId: String = "explore"
    ): SafetyQueryCheck {
        val clean = query.trim().lowercase()
        val effectiveZoneId = safety.lockedCategoryId.trim().ifBlank { zoneId }
        val zone = findById(effectiveZoneId)
        val isIslamic = safety.islamicMode || zone.isIslamic
        val isKidsSafe = safety.kidsZone || zone.isKidsSafe

        if (clean.isEmpty()) {
            return SafetyQueryCheck(allowed = true, isIslamic = isIslamic, isKidsSafe = isKidsSafe)
        }

        if (safety.safe18Plus && isAdultOrExplicitText(clean)) {
            return SafetyQueryCheck(
                allowed = false,
                isIslamic = isIslamic,
                isKidsSafe = isKidsSafe,
                reason = "Blocked by 18+ Safety Shield: Adult or explicit queries are disabled."
            )
        }

        if (isIslamic) {
            val blockedByVisualOrMusic =
                IslamicModeFilter.PROHIBITED_VISUAL_BLACKLIST.any { containsTerm(clean, it) } ||
                    IslamicModeFilter.PROHIBITED_MUSICAL_BLACKLIST.any { containsTerm(clean, it) }
            val hasMusicOrMovieTerm = GENERIC_MUSIC_QUERY_TERMS.any { containsTerm(clean, it) }
            val hasIslamicContext = ISLAMIC_CONTEXT_QUERY_TERMS.any { containsTerm(clean, it) }
            if (blockedByVisualOrMusic || (hasMusicOrMovieTerm && !hasIslamicContext)) {
                return SafetyQueryCheck(
                    allowed = false,
                    isIslamic = true,
                    isKidsSafe = isKidsSafe,
                    reason = "Blocked by Islamic Mode: Only verified Islamic, Quran, Waz, Dua Mahfil & Nasheed searches are allowed."
                )
            }
        }

        if (isKidsSafe && (KIDS_BLOCK_TERMS.any { containsTerm(clean, it) } ||
                KidsModeFilter.isKidsBlocked(clean))) {
            return SafetyQueryCheck(
                allowed = false,
                isIslamic = isIslamic,
                isKidsSafe = true,
                reason = "Blocked by Kids Safe Zone: Only kid-friendly & cartoon searches are allowed."
            )
        }

        if (zone.id != "explore" && zone.excludeKeywords.any { containsTerm(clean, it) }) {
            return SafetyQueryCheck(
                allowed = false,
                isIslamic = isIslamic,
                isKidsSafe = isKidsSafe,
                reason = "Blocked by ${zone.label} lock: Query conflicts with active category rules."
            )
        }

        return SafetyQueryCheck(allowed = true, isIslamic = isIslamic, isKidsSafe = isKidsSafe)
    }

    fun matchesZoneCategory(
        item: MediaItem,
        zoneId: String,
        customTopicLock: String,
        safety: SafetySettings
    ): Boolean {
        if (!passesSafetyFilter(item, safety)) return false

        val hay = "${item.title} ${item.channel}".lowercase()

        val topic = customTopicLock.trim()
        if (topic.isNotEmpty()) {
            val tokens = topic.lowercase().split(Regex("[\\s,]+")).filter { it.length >= 2 }
            if (tokens.isNotEmpty() && tokens.any { !containsTerm(hay, it) }) {
                return false
            }
        }

        val effectiveZoneId = safety.lockedCategoryId.trim().ifBlank { zoneId }
        if (effectiveZoneId == "explore") return true
        if (effectiveZoneId == "shorts") {
            return item.isShort ||
                (item.durationSec in 1L..75L) ||
                item.durationText.equals("SHORTS", ignoreCase = true) ||
                containsTerm(hay, "#shorts") ||
                containsTerm(hay, "#short") ||
                containsTerm(hay, "shorts")
        }

        val zone = findById(effectiveZoneId)
        if (zone.excludeKeywords.any { ex -> containsTerm(hay, ex) }) {
            return false
        }
        if (zone.requiredGroups.isNotEmpty()) {
            return zone.requiredGroups.all { group ->
                group.any { term -> containsTerm(hay, term) }
            }
        }
        if (zone.keywords.isEmpty()) return true
        return zone.keywords.any { kw -> containsTerm(hay, kw) }
    }

    private fun normalizePhoneticToken(raw: String): String {
        return raw.lowercase()
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("sh", "s")
            .replace("ee", "i")
            .replace("ea", "i")
            .replace("oo", "u")
            .replace(Regex("([a-z])\\1+"), "$1")
    }

    private fun editDistanceWithin(a: String, b: String, maxDist: Int): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > maxDist) return false
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                val v = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDist) return false
            val swap = prev
            prev = curr
            curr = swap
        }
        return prev[n] <= maxDist
    }

    /**
     * Strictly scopes search results to active safety locks (Kids / Islamic)
     * and custom topic lock, then ranks against the user's query using exact,
     * phonetic, and fuzzy matching without wiping YouTube spell-corrected results.
     */
    fun filterAndRankSearchResults(
        items: List<MediaItem>,
        query: String,
        safety: SafetySettings,
        activeZoneId: String = "explore",
        customTopicLock: String = ""
    ): List<MediaItem> {
        val categoryScoped = items
            .map { annotateAuthenticity(it, query) }
            .filter { matchesZoneCategory(it, activeZoneId, customTopicLock, safety) }
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty() || categoryScoped.isEmpty()) {
            return rankAndFilterByAuthenticity(categoryScoped, safety.verifiedOnly, safety.countryFilter, query)
        }

        val allTokens = cleanQuery.split(Regex("[\\s,._/+|()-]+")).filter { it.length >= 2 }
        val coreTokens = allTokens.filterNot { it in SEARCH_STOP_WORDS }.ifEmpty { allTokens }
        if (coreTokens.isEmpty()) {
            return rankAndFilterByAuthenticity(categoryScoped, safety.verifiedOnly, safety.countryFilter, query)
        }

        val scored = categoryScoped.mapIndexed { idx, item ->
            val titleLower = item.title.lowercase()
            val chanLower = item.channel.lowercase()
            val hay = "$titleLower $chanLower"
            val hayWords = hay.split(Regex("[\\s,._/+|()\\[\\]!?-]+")).filter { it.length >= 2 }
            val phoneticWords = hayWords.map { normalizePhoneticToken(it) }
            var score = 0
            val phraseHit = cleanQuery.length >= 3 && titleLower.contains(cleanQuery)
            if (phraseHit) score += 12
            var matchedTokens = 0
            for (tok in coreTokens) {
                if (titleLower.contains(tok)) {
                    score += 4
                    matchedTokens++
                } else if (chanLower.contains(tok)) {
                    score += 2
                    matchedTokens++
                } else if (tok.length >= 4 && hay.contains(tok.dropLast(1))) {
                    score += 1
                    matchedTokens++
                } else {
                    val pTok = normalizePhoneticToken(tok)
                    val maxDist = when {
                        tok.length >= 7 -> 2
                        tok.length >= 4 -> 1
                        else -> 0
                    }
                    val fuzzyHit = (pTok.length >= 3 && phoneticWords.any { it.contains(pTok) || pTok.contains(it) }) ||
                        (maxDist > 0 && (
                            hayWords.any { editDistanceWithin(tok, it, maxDist) } ||
                                phoneticWords.any { editDistanceWithin(pTok, it, maxDist) }
                            ))
                    if (fuzzyHit) {
                        score += 2
                        matchedTokens++
                    }
                }
            }
            if (item.isVerifiedChannel) score += 5
            if (item.isOfficialChannel) score += 4
            if (item.possibleFakeMismatch) score -= 12
            if (isNoiseOrClickbait(item.title) && !item.isVerifiedChannel && !item.isOfficialChannel) score -= 4
            Triple(item, Triple(score, matchedTokens, phraseHit), idx)
        }

        val minRequiredTokens = if (coreTokens.size >= 3) 2 else 1
        val strong = scored.filter {
            it.second.first > 0 && (it.second.third || it.second.second >= minRequiredTokens)
        }
        val anyMatch = scored.filter { it.second.second > 0 }
        // Never wipe YouTube's spell-corrected or cross-script (Banglish/Bangla) results to empty!
        val chosen = when {
            strong.isNotEmpty() -> strong
            anyMatch.isNotEmpty() -> anyMatch
            else -> scored
        }
        return chosen
            .sortedWith(
                compareByDescending<Triple<MediaItem, Triple<Int, Int, Boolean>, Int>> { it.second.first }
                    .thenByDescending { it.first.authenticityScore }
                    .thenBy { it.third }
            )
            .map { it.first }
    }
}

/**
 * Dedicated Kids Zone filter blocking mature, movie, romance, crime, and clickbait content.
 */
object KidsModeFilter {
    private val KIDS_WHITELIST = listOf(
        "cartoon", "কার্টুন", "kids", "child", "children", "anime", "gopal bhar", "গোপাল",
        "motu patlu", "doraemon", "tom and jerry", "oggy", "chhota bheem", "shinchan",
        "animation", "nursery", "rhymes", "abc", "phonics", "moral story", "fairy tale",
        "rupkotha", "thakurmar jhuli", "ঠাকুরমার ঝুলি", "education", "learning", "science for kids",
        "nasheed", "quran", "waz", "zakir naik", "math", "drawing", "craft", "toy", "lego",
        "dua", "doa", "mahfil", "tafsir", "bayan", "monajat", "munajat", "islamic", "islam",
        "ওয়াজ", "ওয়াজ", "দোয়া", "দোয়া", "মাহফিল", "মোনাজাত", "মুনাজাত", "ইসলামিক", "ইসলামী", "কুরআন",
        "naruto", "one piece", "jujutsu", "demon slayer", "dragon ball", "bleach", "manga", "amv", "boruto", "solo leveling"
    )

    private val KIDS_BLACKLIST = listOf(
        "18+", "nsfw", "xxx", "adult", "uncensored", "crime", "murder", "horror", "blood",
        "gun", "violence", "thriller", "scary", "ghost", "kill", "kiss", "romance", "romantic",
        "bikini", "hot scene", "item song", "alcohol", "gambling", "natok", "নাটক",
        "gossip", "roast", "prank", "bollywood", "crime patrol", "adaalat"
    )

    fun isKidsBlocked(haystackLower: String): Boolean {
        return KIDS_BLACKLIST.any { ZoneCatalog.containsTerm(haystackLower, it) }
    }

    fun isAllowed(item: MediaItem): Boolean {
        val hay = "${item.title} ${item.channel}".lowercase()
        if (ZoneCatalog.isAdultOrExplicitText(hay)) return false
        if (isKidsBlocked(hay)) return false
        return KIDS_WHITELIST.any { ZoneCatalog.containsTerm(hay, it) }
    }
}

/**
 * Dedicated Islamic Mode filter module enforcing an educational/Islamic whitelist
 * and a strict blacklist for prohibited musical genres and visual categories.
 */
object IslamicModeFilter {
    val EDUCATIONAL_ISLAMIC_WHITELIST = listOf(
        "quran", "qur'an", "tilawat", "recitation", "surah", "tafsir", "hadith", "seerah",
        "sunnah", "islamic", "islam", "waz", "waaz", "mahfil", "khutbah", "bayan", "dua", "doa", "dhikr",
        "dua mahfil", "doa mahfil", "monajat", "munajat", "jalsa", "maulana", "mufti", "allama",
        "shaykh", "shaikh", "sheikh", "hujur", "islamic waz", "bangla waz", "namaz", "salah",
        "zakir naik", "mufti menk", "nouman ali khan", "omar suleiman", "yasir qadhi",
        "mizanur rahman", "azhari", "ahmadullah", "ahmad ullah", "delwar hossain", "sayedee",
        "amir hamza", "abu taha", "nasheed", "hamd", "naat",
        "gojol", "islamic song", "dawah", "ramadan", "hajj", "fiqh", "aqeedah",
        "ওয়াজ", "ওয়াজ", "মাহফিল", "দোয়া", "দোয়া", "দোয়া মাহফিল", "দোয়া মাহফিল", "মোনাজাত", "মুনাজাত",
        "কুরআন", "কোরআন", "তেলাওয়াত", "তেলাওয়াত", "সূরা", "তাফসীর", "তাফসির", "বয়ান", "বয়ান",
        "হাদিস", "গজল", "ইসলামিক", "ইসলামী", "ইসলাম", "জাকির নায়েক", "মিজানুর", "আযহারী", "আজহারী",
        "আহমাদুল্লাহ", "আমির হামজা", "আবু ত্বহা", "সাঈদী", "দেলোয়ার", "মুফতি", "মাওলানা", "আল্লামা",
        "হুজুর", "খুতবা", "জলসা", "নামাজ", "রমজান", "জান্নাত", "জাহান্নাম", "আল্লাহ", "নবী", "রাসূল",
        "islamic history", "quran learning", "arabic learning"
    )

    val PROHIBITED_MUSICAL_BLACKLIST = listOf(
        "dj", "dj remix", "club mix", "edm", "trap beat", "hip hop", "hip-hop", "rap battle",
        "rock concert", "heavy metal", "punk rock", "item song", "party song", "dance song",
        "dance video", "music video", "official video song", "bollywood song", "hindi song",
        "bangla gaan", "mashup", "lofi beats", "bass boosted", "nightcore", "karaoke",
        "disco", "rave", "pop song", "reggaeton", "salsa dance", "t-series", "gaana",
        "full movie", "natok", "নাটক", "telefilm", "bollywood", "tollywood", "dhallywood"
    )

    val PROHIBITED_VISUAL_BLACKLIST = listOf(
        "18+", "uncensored", "hot scene", "romantic scene", "kissing", "kiss scene",
        "bikini", "swimsuit", "glamour", "belly dance", "pole dance", "nightclub",
        "bar fight", "casino", "gambling", "alcohol", "vodka", "whiskey", "nude",
        "sexy", "erotic", "fashion runway", "lingerie", "intimate", "bold scene",
        "horror", "ghost", "vampire", "occult", "tiktok", "reels", "roast", "prank", "vlog", "dating"
    )

    fun isAllowed(item: MediaItem): Boolean {
        val hay = "${item.title} ${item.channel}".lowercase()

        if (ZoneCatalog.isAdultOrExplicitText(hay)) return false
        if (PROHIBITED_VISUAL_BLACKLIST.any { ZoneCatalog.containsTerm(hay, it) }) {
            return false
        }
        if (PROHIBITED_MUSICAL_BLACKLIST.any { ZoneCatalog.containsTerm(hay, it) }) {
            return false
        }

        return EDUCATIONAL_ISLAMIC_WHITELIST.any { ZoneCatalog.containsTerm(hay, it) }
    }
}
