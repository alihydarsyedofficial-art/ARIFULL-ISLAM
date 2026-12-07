package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AiChatMessage
import com.example.model.MediaItem
import org.json.JSONArray
import org.json.JSONObject

data class UserAiMemoryProfile(
    val userKey: String = DEFAULT_USER_KEY,
    val displayName: String = "",
    val preferredLanguage: String = "auto",
    val favoriteGenres: List<String> = emptyList(),
    val favoriteChannels: List<String> = emptyList(),
    val recentTopics: List<String> = emptyList(),
    val learnedFacts: List<String> = emptyList(),
    val conversationCount: Int = 0,
    val lastUpdatedMs: Long = 0L
) {
    companion object {
        const val DEFAULT_USER_KEY = "guest_default"
    }

    val totalSignals: Int
        get() = favoriteGenres.size + favoriteChannels.size + learnedFacts.size + recentTopics.size
}

/**
 * Per-user self-training conversational memory store.
 * Automatically learns user preferences, language style, movie/video tastes, and explicit facts
 * from every conversation turn, persisting locally per user profile so the AI continuously adapts.
 */
class UserAiMemoryStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedProfile: UserAiMemoryProfile = UserAiMemoryProfile()

    @Volatile
    private var activeUserKey: String = UserAiMemoryProfile.DEFAULT_USER_KEY

    fun hydrate(userKey: String = activeUserKey): UserAiMemoryProfile {
        val cleanKey = sanitizeUserKey(userKey)
        activeUserKey = cleanKey
        val loaded = loadProfileInternal(cleanKey)
        // If signing in for the first time with an empty profile, inherit pre-login guest learning
        if (cleanKey != UserAiMemoryProfile.DEFAULT_USER_KEY && loaded.conversationCount == 0 && loaded.learnedFacts.isEmpty()) {
            val guest = loadProfileInternal(UserAiMemoryProfile.DEFAULT_USER_KEY)
            if (guest.conversationCount > 0 || guest.learnedFacts.isNotEmpty()) {
                val merged = guest.copy(userKey = cleanKey, lastUpdatedMs = System.currentTimeMillis())
                saveProfileInternal(merged)
                cachedProfile = merged
                return merged
            }
        }
        cachedProfile = loaded
        return loaded
    }

    fun getCurrentProfile(): UserAiMemoryProfile = cachedProfile

    fun learnFromExchange(
        userPrompt: String,
        aiReply: String = "",
        mediaItems: List<MediaItem> = emptyList(),
        userKey: String = activeUserKey
    ): UserAiMemoryProfile {
        val cleanKey = sanitizeUserKey(userKey)
        val current = if (cachedProfile.userKey == cleanKey) cachedProfile else hydrate(cleanKey)
        val trimmedPrompt = userPrompt.trim()
        if (trimmedPrompt.isBlank()) return current

        val detectedLang = detectLanguagePreference(trimmedPrompt, current.preferredLanguage)
        val detectedName = extractUserName(trimmedPrompt).ifBlank { current.displayName }

        val updatedGenres = linkedSetOf<String>().apply {
            addAll(detectGenres(trimmedPrompt))
            mediaItems.take(4).forEach { addAll(detectGenres("${it.title} ${it.channel}")) }
            addAll(current.favoriteGenres)
        }.take(12)

        val updatedChannels = linkedSetOf<String>().apply {
            mediaItems
                .filter { it.isVerifiedChannel || it.isOfficialChannel }
                .map { it.channel.trim() }
                .filter { it.length in 2..48 }
                .take(4)
                .forEach { add(it) }
            addAll(current.favoriteChannels)
        }.take(12)

        val updatedFacts = linkedSetOf<String>().apply {
            addAll(extractPersonalFacts(trimmedPrompt))
            addAll(current.learnedFacts)
        }.take(24)

        val topicSnippet = extractTopicSnippet(trimmedPrompt)
        val updatedTopics = linkedSetOf<String>().apply {
            if (topicSnippet.isNotBlank()) add(topicSnippet)
            addAll(current.recentTopics)
        }.take(14)

        val updated = current.copy(
            userKey = cleanKey,
            displayName = detectedName,
            preferredLanguage = detectedLang,
            favoriteGenres = updatedGenres,
            favoriteChannels = updatedChannels,
            recentTopics = updatedTopics,
            learnedFacts = updatedFacts,
            conversationCount = current.conversationCount + 1,
            lastUpdatedMs = System.currentTimeMillis()
        )
        saveProfileInternal(updated)
        cachedProfile = updated
        return updated
    }

    fun addCustomFact(fact: String, userKey: String = activeUserKey): UserAiMemoryProfile {
        val cleanFact = fact.trim().take(180)
        val cleanKey = sanitizeUserKey(userKey)
        val current = if (cachedProfile.userKey == cleanKey) cachedProfile else hydrate(cleanKey)
        if (cleanFact.isBlank()) return current

        val updatedFacts = linkedSetOf(cleanFact).apply {
            addAll(current.learnedFacts)
        }.take(24)

        val updated = current.copy(
            learnedFacts = updatedFacts,
            lastUpdatedMs = System.currentTimeMillis()
        )
        saveProfileInternal(updated)
        cachedProfile = updated
        return updated
    }

    fun removeFact(fact: String, userKey: String = activeUserKey): UserAiMemoryProfile {
        val cleanKey = sanitizeUserKey(userKey)
        val current = if (cachedProfile.userKey == cleanKey) cachedProfile else hydrate(cleanKey)
        val updated = current.copy(
            learnedFacts = current.learnedFacts.filterNot { it.equals(fact, ignoreCase = true) },
            lastUpdatedMs = System.currentTimeMillis()
        )
        saveProfileInternal(updated)
        cachedProfile = updated
        return updated
    }

    fun clearMemory(userKey: String = activeUserKey): UserAiMemoryProfile {
        val cleanKey = sanitizeUserKey(userKey)
        val fresh = UserAiMemoryProfile(userKey = cleanKey, lastUpdatedMs = System.currentTimeMillis())
        saveProfileInternal(fresh)
        cachedProfile = fresh
        return fresh
    }

    fun buildSystemMemoryPrompt(profile: UserAiMemoryProfile = cachedProfile): String {
        if (profile.conversationCount == 0 && profile.learnedFacts.isEmpty() && profile.displayName.isBlank()) {
            return ""
        }
        return buildString {
            append("Per-User Self-Trained Memory Profile (adapt tone, language, and recommendations automatically):\n")
            if (profile.displayName.isNotBlank()) {
                append("- User Name: ${profile.displayName}\n")
            }
            if (profile.preferredLanguage != "auto") {
                val langDesc = when (profile.preferredLanguage) {
                    "bn" -> "Bengali (বাংলা) — prefer replying in natural Bengali unless asked otherwise"
                    "banglish" -> "Banglish / Bangla-English mix — reply warmly in natural Bengali or Banglish"
                    else -> "English"
                }
                append("- Learned Language Style: $langDesc\n")
            }
            if (profile.favoriteGenres.isNotEmpty()) {
                append("- Favorite Genres & Interests: ${profile.favoriteGenres.joinToString(", ")}\n")
            }
            if (profile.favoriteChannels.isNotEmpty()) {
                append("- Trusted/Liked Channels: ${profile.favoriteChannels.take(6).joinToString(", ")}\n")
            }
            if (profile.learnedFacts.isNotEmpty()) {
                append("- User-Specific Trained Facts & Preferences:\n")
                profile.learnedFacts.take(12).forEach { fact ->
                    append("  * $fact\n")
                }
            }
            if (profile.recentTopics.isNotEmpty()) {
                append("- Recent Conversation Topics: ${profile.recentTopics.take(6).joinToString("; ")}\n")
            }
            append("- Total Conversations Learned: ${profile.conversationCount}")
        }.trim()
    }

    fun saveChatHistory(messages: List<AiChatMessage>, userKey: String = activeUserKey) {
        val cleanKey = sanitizeUserKey(userKey)
        val toPersist = messages.takeLast(MAX_PERSISTED_MESSAGES)
        val arr = JSONArray()
        toPersist.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("isUser", msg.isUser)
                    put("text", msg.text.take(4000))
                    put("attachmentLabel", msg.attachmentLabel ?: "")
                    put("attachmentType", msg.attachmentType ?: "")
                    put("providerBadge", msg.providerBadge ?: "")
                    put("timestampMs", msg.timestampMs)
                    val itemsArr = JSONArray()
                    msg.candidates.take(6).forEach { item ->
                        itemsArr.put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("title", item.title)
                                put("channel", item.channel)
                                put("durationSec", item.durationSec)
                                put("durationText", item.durationText)
                                put("thumbnailUrl", item.thumbnailUrl)
                                put("viewsText", item.viewsText)
                                put("isVerifiedChannel", item.isVerifiedChannel)
                                put("isOfficialChannel", item.isOfficialChannel)
                            }
                        )
                    }
                    put("candidates", itemsArr)
                }
            )
        }
        prefs.edit().putString("$KEY_CHAT_PREFIX$cleanKey", arr.toString()).apply()
    }

    fun loadChatHistory(userKey: String = activeUserKey): List<AiChatMessage> {
        val cleanKey = sanitizeUserKey(userKey)
        val raw = prefs.getString("$KEY_CHAT_PREFIX$cleanKey", null)
            ?: if (cleanKey != UserAiMemoryProfile.DEFAULT_USER_KEY) {
                prefs.getString("$KEY_CHAT_PREFIX${UserAiMemoryProfile.DEFAULT_USER_KEY}", null)
            } else null
        if (raw.isNullOrBlank()) return emptyList()

        return runCatching {
            val arr = JSONArray(raw)
            val result = ArrayList<AiChatMessage>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemsArr = obj.optJSONArray("candidates") ?: obj.optJSONArray("mediaItems")
                val mediaItems = mutableListOf<MediaItem>()
                if (itemsArr != null) {
                    for (j in 0 until itemsArr.length()) {
                        val m = itemsArr.optJSONObject(j) ?: continue
                        val id = m.optString("id").trim()
                        if (id.isNotBlank()) {
                            mediaItems.add(
                                MediaItem(
                                    id = id,
                                    title = m.optString("title"),
                                    channel = m.optString("channel"),
                                    durationSec = m.optLong("durationSec", 0L),
                                    durationText = m.optString("durationText"),
                                    thumbnailUrl = m.optString("thumbnailUrl")
                                        .ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
                                    viewsText = m.optString("viewsText"),
                                    isVerifiedChannel = m.optBoolean("isVerifiedChannel", false),
                                    isOfficialChannel = m.optBoolean("isOfficialChannel", false)
                                )
                            )
                        }
                    }
                }
                val isUserFlag = if (obj.has("isUser")) {
                    obj.optBoolean("isUser", false)
                } else {
                    obj.optString("role", "assistant") == "user"
                }
                result.add(
                    AiChatMessage(
                        id = obj.optString("id").ifBlank { "msg_$i" },
                        isUser = isUserFlag,
                        text = obj.optString("text"),
                        candidates = mediaItems,
                        attachmentLabel = obj.optString("attachmentLabel").ifBlank { null },
                        attachmentType = obj.optString("attachmentType").ifBlank { null },
                        providerBadge = obj.optString("providerBadge").ifBlank { null },
                        timestampMs = obj.optLong("timestampMs", 0L)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun clearChatHistory(userKey: String = activeUserKey) {
        val cleanKey = sanitizeUserKey(userKey)
        prefs.edit().remove("$KEY_CHAT_PREFIX$cleanKey").apply()
    }

    private fun currentUtcDateKey(): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        return fmt.format(java.util.Date())
    }

    fun getDailyAiUsedCount(userKey: String = activeUserKey): Int {
        val cleanKey = sanitizeUserKey(userKey)
        val today = currentUtcDateKey()
        val storedDate = prefs.getString("${KEY_QUOTA_DATE_PREFIX}$cleanKey", "")
        if (storedDate != today) return 0
        return prefs.getInt("${KEY_QUOTA_COUNT_PREFIX}$cleanKey", 0).coerceAtLeast(0)
    }

    fun incrementDailyAiUsage(userKey: String = activeUserKey): Int {
        val cleanKey = sanitizeUserKey(userKey)
        val today = currentUtcDateKey()
        val current = getDailyAiUsedCount(cleanKey)
        val next = current + 1
        prefs.edit()
            .putString("${KEY_QUOTA_DATE_PREFIX}$cleanKey", today)
            .putInt("${KEY_QUOTA_COUNT_PREFIX}$cleanKey", next)
            .apply()
        return next
    }

    fun getRemainingDailyAiChats(dailyLimit: Int, userKey: String = activeUserKey): Int {
        if (dailyLimit <= 0) return Int.MAX_VALUE
        val used = getDailyAiUsedCount(userKey)
        return (dailyLimit - used).coerceAtLeast(0)
    }

    fun recordWatchHistory(item: MediaItem): List<MediaItem> {
        val existing = loadWatchHistory().filterNot { it.id == item.id }
        val updated = (listOf(item) + existing).take(MAX_WATCH_HISTORY)
        val arr = JSONArray()
        updated.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("channel", m.channel)
                    put("thumbnailUrl", m.thumbnailUrl)
                    put("durationSec", m.durationSec)
                    put("durationText", m.durationText)
                    put("viewsText", m.viewsText)
                    put("isVerifiedChannel", m.isVerifiedChannel)
                    put("isOfficialChannel", m.isOfficialChannel)
                }
            )
        }
        prefs.edit().putString(KEY_WATCH_HISTORY, arr.toString()).apply()
        return updated
    }

    fun loadWatchHistory(): List<MediaItem> {
        val raw = prefs.getString(KEY_WATCH_HISTORY, null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<MediaItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isNotBlank()) {
                    list.add(
                        MediaItem(
                            id = id,
                            title = obj.optString("title"),
                            channel = obj.optString("channel"),
                            thumbnailUrl = obj.optString("thumbnailUrl")
                                .ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
                            durationSec = obj.optLong("durationSec", 0L),
                            durationText = obj.optString("durationText"),
                            viewsText = obj.optString("viewsText"),
                            isVerifiedChannel = obj.optBoolean("isVerifiedChannel", false),
                            isOfficialChannel = obj.optBoolean("isOfficialChannel", false)
                        )
                    )
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun clearWatchHistory() {
        prefs.edit().remove(KEY_WATCH_HISTORY).apply()
    }

    private fun loadProfileInternal(cleanKey: String): UserAiMemoryProfile {
        val raw = prefs.getString("$KEY_PROFILE_PREFIX$cleanKey", null) ?: return UserAiMemoryProfile(userKey = cleanKey)
        return runCatching {
            val json = JSONObject(raw)
            UserAiMemoryProfile(
                userKey = cleanKey,
                displayName = json.optString("displayName", ""),
                preferredLanguage = json.optString("preferredLanguage", "auto"),
                favoriteGenres = json.optJSONArray("favoriteGenres").toStringList(),
                favoriteChannels = json.optJSONArray("favoriteChannels").toStringList(),
                recentTopics = json.optJSONArray("recentTopics").toStringList(),
                learnedFacts = json.optJSONArray("learnedFacts").toStringList(),
                conversationCount = json.optInt("conversationCount", 0),
                lastUpdatedMs = json.optLong("lastUpdatedMs", 0L)
            )
        }.getOrDefault(UserAiMemoryProfile(userKey = cleanKey))
    }

    private fun saveProfileInternal(profile: UserAiMemoryProfile) {
        val json = JSONObject().apply {
            put("userKey", profile.userKey)
            put("displayName", profile.displayName)
            put("preferredLanguage", profile.preferredLanguage)
            put("favoriteGenres", JSONArray(profile.favoriteGenres))
            put("favoriteChannels", JSONArray(profile.favoriteChannels))
            put("recentTopics", JSONArray(profile.recentTopics))
            put("learnedFacts", JSONArray(profile.learnedFacts))
            put("conversationCount", profile.conversationCount)
            put("lastUpdatedMs", profile.lastUpdatedMs)
        }
        prefs.edit().putString("$KEY_PROFILE_PREFIX${profile.userKey}", json.toString()).apply()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i).trim()
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    private fun sanitizeUserKey(raw: String): String {
        val clean = raw.trim().lowercase().replace(Regex("[^a-z0-9_@.-]"), "_")
        return clean.ifBlank { UserAiMemoryProfile.DEFAULT_USER_KEY }.take(64)
    }

    companion object {
        private const val PREFS_NAME = "trick_a4if_user_ai_memory_v2"
        private const val KEY_PROFILE_PREFIX = "memory_profile_"
        private const val KEY_CHAT_PREFIX = "chat_history_"
        private const val KEY_QUOTA_DATE_PREFIX = "ai_quota_date_"
        private const val KEY_QUOTA_COUNT_PREFIX = "ai_quota_count_"
        private const val KEY_WATCH_HISTORY = "watch_history_v1"
        private const val MAX_PERSISTED_MESSAGES = 300
        private const val MAX_WATCH_HISTORY = 40

        private val BANGLA_UNICODE_REGEX = Regex("[\\u0980-\\u09FF]")
        private val BANGLISH_MARKER_REGEX = Regex(
            "(?i)\\b(ami|amar|tumi|tomar|dao|de|koro|korbo|chai|lagbe|bhalo|valo|kemon|acho|kotha|natok|gaan|gan|chobi|cinema|mone\\s+rakho|pochondo)\\b"
        )

        private val NAME_PATTERNS = listOf(
            Regex("(?i)(?:my\\s+name\\s+is|call\\s+me|i\\s+am)\\s+([A-Za-z\\u0980-\\u09FF][A-Za-z\\u0980-\\u09FF ._-]{1,28})"),
            Regex("(?i)(?:amar\\s+nam|আমার\\s+নাম)\\s+([A-Za-z\\u0980-\\u09FF][A-Za-z\\u0980-\\u09FF ._-]{1,28})")
        )

        private val FACT_PATTERNS = listOf(
            Regex("(?i)(?:remember\\s+(?:that\\s+)?|mone\\s+rakho\\s+|মনে\\s+রাখো\\s+|মনে\\s+রাখবে\\s+)(.{4,140})"),
            Regex("(?i)(?:i\\s+(?:like|love|prefer|enjoy|watch|always\\s+want)\\s+)(.{3,120})"),
            Regex("(?i)(?:ami\\s+.{2,100}?(?:pochondo\\s+kori|valobashi|bhalobashi|dekhi|shuni))"),
            Regex("(?:আমি\\s+.{2,100}?(?:পছন্দ\\s+করি|ভালোবাসি|দেখি|শুনি))")
        )

        private val GENRE_RULES: List<Pair<String, Regex>> = listOf(
            "Bangla Movies" to Regex("(?i)(bangla\\s+movie|dhallywood|বাংলা\\s*মুভি|বাংলা\\s*সিনেমা|shakib\\s+khan)"),
            "Bollywood / Hindi" to Regex("(?i)(hindi\\s+movie|bollywood|হিন্দি\\s*মুভি|বলিউড)"),
            "South Indian" to Regex("(?i)(south\\s+indian|tamil|telugu|malayalam|সাউথ\\s*ইন্ডিয়ান|তামিল)"),
            "Hollywood" to Regex("(?i)(hollywood|english\\s+movie|হলিউড|ইংলিশ\\s*মুভি)"),
            "Bangla Natok" to Regex("(?i)(natok|নাটক|telefilm|টেলিফিল্ম)"),
            "Action & Thriller" to Regex("(?i)(action|thriller|suspense|mystery|অ্যাকশন|থ্রিলার)"),
            "Comedy" to Regex("(?i)(comedy|funny|কমেডি|হাসির)"),
            "Horror & Sci-Fi" to Regex("(?i)(horror|scary|sci-fi|science\\s+fiction|হরর|ভৌতিক)"),
            "Anime & Cartoons" to Regex("(?i)(anime|cartoon|অ্যানিমে|কার্টুন)"),
            "Islamic & Waz" to Regex("(?i)(islamic|waz|quran|nasheed|naat|ওয়াজ|ইসলামিক|কুরআন|গজল)"),
            "Music & Songs" to Regex("(?i)(song|music|gaan|gan|lofi|playlist|গান|মিউজিক)"),
            "Tech & Coding" to Regex("(?i)(coding|programming|android|kotlin|python|javascript|ai|tech|কোডিং|টেক)"),
            "Sports & Cricket" to Regex("(?i)(cricket|football|sports|highlights|ক্রিকেট|ফুটবল)")
        )

        internal fun detectLanguagePreference(prompt: String, previous: String): String {
            return when {
                BANGLA_UNICODE_REGEX.containsMatchIn(prompt) -> "bn"
                BANGLISH_MARKER_REGEX.containsMatchIn(prompt) -> "banglish"
                prompt.length >= 16 && previous == "auto" -> "en"
                else -> previous
            }
        }

        internal fun extractUserName(prompt: String): String {
            for (pattern in NAME_PATTERNS) {
                val match = pattern.find(prompt) ?: continue
                val candidate = match.groupValues.getOrNull(1)?.trim()
                    ?.split(Regex("[,\\.!?;\\n]"))?.firstOrNull()?.trim().orEmpty()
                val blocked = setOf("a", "an", "the", "looking", "searching", "asking", "trying", "from", "here")
                if (candidate.length in 2..28 && candidate.lowercase() !in blocked) {
                    return candidate
                }
            }
            return ""
        }

        internal fun detectGenres(text: String): List<String> {
            return GENRE_RULES.mapNotNull { (label, regex) ->
                if (regex.containsMatchIn(text)) label else null
            }
        }

        internal fun extractPersonalFacts(prompt: String): List<String> {
            val found = linkedSetOf<String>()
            for (pattern in FACT_PATTERNS) {
                val match = pattern.find(prompt) ?: continue
                val snippet = match.value.trim().replace(Regex("\\s+"), " ").take(140)
                if (snippet.length >= 6) {
                    found.add(snippet)
                }
            }
            return found.toList()
        }

        internal fun extractTopicSnippet(prompt: String): String {
            val clean = prompt
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (clean.length < 4) return ""
            return clean.take(64)
        }
    }
}
