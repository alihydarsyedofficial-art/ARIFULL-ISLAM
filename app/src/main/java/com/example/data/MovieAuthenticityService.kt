package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.firebase.CloudForensicRegistryRepository
import com.example.firebase.CommunityReportSubmissionResult
import com.example.model.AppLanguage
import com.example.model.ChannelReputation
import com.example.model.ChannelTrustStatus
import com.example.model.CommunityFakeReasonCode
import com.example.model.MediaItem
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict
import com.example.model.ViewerComment
import com.example.util.UrlSecurity
import com.example.util.ZoneCatalog
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 100% Free Zero-Key Forensic Movie & Natok Authenticity Verifier + Channel Fake-Uploader Auditor.
 *
 * Forensic Multi-Frame Pipeline (24h–72h / 3-Day Persistent Cache):
 * 1. Inspects 4 visual images: Uploader Custom Thumbnail (hqdefault.jpg) vs 3 ACTUAL inside-video
 *    YouTube frames (1.jpg @25%, 2.jpg @50%, 3.jpg @75%) to catch hero/poster swaps.
 * 2. Fetches real YouTube videoDetails (category, shortDescription, channelId, author) via InnerTube
 *    to expose vlogs/blogs/podcasts/gaming disguised as movies.
 * 3. Fetches real YouTube viewer comments (InnerTube + Piped + Invidious) + free web cross-check
 *    (Wikipedia EN/BN, iTunes Movie DB, DuckDuckGo).
 * 4. Runs strict zero-trust multimodal Firebase AI Logic vision audit (gemini-4-hydrogen ->
 *    gemini-3.5-flash-lite) and permanently flags deceptive uploader accounts as
 *    FAKE_UPLOADER_CHANNEL for 72 hours across app restarts.
 */
class MovieAuthenticityService(
    context: Context? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val FORENSIC_AUDIT_TTL_MS: Long = 72L * 60L * 60L * 1000L // 3 days (72 hours)
        private const val PREFS_NAME = "tricka4if_forensic_movie_audit_v2"
        private const val KEY_VIDEO_AUDITS = "video_audits_json"
        private const val KEY_CHANNEL_TRUST = "channel_trust_json"
    }

    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cloudRegistry: CloudForensicRegistryRepository? =
        context?.applicationContext?.let { CloudForensicRegistryRepository(it) }
    private val backgroundSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val videoAuditCache = ConcurrentHashMap<String, MovieVerificationState>()
    private val channelTrustCache = ConcurrentHashMap<String, ChannelReputation>()

    private val strictOfficialStudioRegex = Regex(
        "(?i)\\b(t-series|tseries|sony\\s*music|sony\\s*liv|sony\\s*sab|sony\\s*pictures|set\\s*india|zee\\s*music|zee5|zee\\s*studios|yrf|yash\\s*raj|dharma\\s*productions|red\\s*chillies|eros\\s*now|tips\\s*official|saregama|shemaroo|goldmines|pen\\s*movies|aditya\\s*movies|sun\\s*nxt|svf|eskay\\s*movies|jaaz\\s*multimedia|chorki|hoichoi|bongobd|bongo|cmv|g\\s*series|cd\\s*choice|eagle\\s*music|sangeeta|laser\\s*vision|soundtek|dhruva\\s*music|sultan\\s*entertainment|ntv|atn\\s*bangla|channel\\s*i|rtv\\s*drama|deepto\\s*tv|netflix|prime\\s*video|disney|hotstar|marvel|warner\\s*bros|universal\\s*pictures|paramount)\\b"
    )

    private val blockbusterFakeBaitRegex = Regex(
        "(?i)\\b(pushpa\\s*2|pushpa\\s*3|kgf\\s*3|salaar\\s*2|jawan|pathaan|animal\\s*full|dunki|kalki\\s*2898|stree\\s*2|singham\\s*again|bhool\\s*bhulaiyaa\\s*3|devara|game\\s*changer|sikandar|toxic|taandob|toofan|priyotoma|borbaad|rajkumar|dunki|war\\s*2|baaghi\\s*4|kantara\\s*2|coolie|chhaava)\\b|তুফান|বরবাদ|প্রিয়তমা|তাণ্ডব|পুষ্পা\\s*২"
    )

    private val nonMovieBlogVlogRegex = Regex(
        "(?i)\\b(vlog|vlogs|daily\\s*vlog|travel\\s*vlog|food\\s*vlog|lifestyle\\s*vlog|my\\s*blog|blog\\s*video|podcast|interview|reaction\\s*video|public\\s*reaction|review|movie\\s*explained|story\\s*explained|recap|unboxing|gameplay|pubg|free\\s*fire|gta|roast|prank|people\\s*&\\s*blogs|howto\\s*&\\s*style|gaming)\\b|ভ্লগ|ব্লগ|রিভিউ|ইন্টারভিউ|পডকাস্ট"
    )

    private val fakeCommentRegex = Regex(
        "(?i)\\b(fake|clickbait|wrong\\s*movie|different\\s*movie|other\\s*movie|old\\s*movie|not\\s*full|thumbnail\\s*fake|edited\\s*thumbnail|wrong\\s*thumbnail|fake\\s*thumbnail|wrong\\s*hero|different\\s*hero|scam|fraud|duplicate|re-?upload|purano|purono|vuya|bhuya|bhua|nakol|jhooth|jhoot|dhoka|bewakoof|real\\s*name|actual\\s*movie|original\\s*movie\\s*name|report\\s*this\\s*channel)\\b|ভুয়া|ভুয়া|ফেক|পুরানো|পুরনো|মিথ্যা|নকল|অন্য\\s*মুভি|আসল\\s*নাম|আসল\\s*মুভি|থাম্বনেইল\\s*ফেক|ধোঁকা|ফালতু|অন্য\\s*নায়ক|फेक|पुरानी\\s*फिल्म|गलत\\s*नाम|असली\\s*नाम"
    )

    private val realCommentRegex = Regex(
        "(?i)\\b(real\\s*movie|original|authentic|nice\\s*movie|great\\s*movie|awesome\\s*movie|superb|amazing\\s*natok|best\\s*natok|full\\s*hd|loved\\s*it|masterpiece|osadharon|darun|sundor|josh|khub\\s*valo)\\b|অসাধারণ|দারুণ|দারুন|সেরা\\s*নাটক|সেরা\\s*মুভি|খুব\\s*ভালো|ভালো\\s*লেগেছে|জোস|সুন্দর|আসল\\s*মুভি|अच्छी\\s*फिल्म|शानदार"
    )

    private val realTitleHintRegex = Regex(
        "(?i)(?:real\\s*(?:movie\\s*)?name|actual\\s*(?:movie\\s*)?name|original\\s*(?:movie\\s*)?name|movie\\s*name\\s*(?:is|:|-)|আসল\\s*নাম|আসল\\s*মুভি(?:র\\s*নাম)?|असली\\s*नाम)\\s*[:=\\-–—]?\\s*([^\\n,.!?()]{2,65})"
    )

    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.r4fo.com",
        "https://api.piped.private.coffee"
    )

    private val invidiousInstances = listOf(
        "https://inv.nadeko.net",
        "https://yewtu.be",
        "https://invidious.nerdvpn.de"
    )

    init {
        hydratePersistentCaches()
    }

    private fun channelKey(name: String, channelId: String = ""): String {
        val cleanId = channelId.trim()
        if (cleanId.startsWith("UC") && cleanId.length >= 16) return cleanId
        return name.lowercase().replace(Regex("[^a-z0-9\\u0980-\\u09FF]+"), "").take(48)
    }

    private fun hydratePersistentCaches() {
        val sp = prefs ?: return
        val now = System.currentTimeMillis()
        runCatching {
            val chJson = sp.getString(KEY_CHANNEL_TRUST, null)
            if (!chJson.isNullOrBlank()) {
                val obj = JSONObject(chJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optJSONObject(k) ?: continue
                    val expires = v.optLong("expiresAtMs", 0L)
                    if (expires > now) {
                        val status = runCatching {
                            ChannelTrustStatus.valueOf(v.optString("status", "NEUTRAL"))
                        }.getOrDefault(ChannelTrustStatus.NEUTRAL)
                        val reasons = mutableListOf<String>()
                        val arr = v.optJSONArray("reasons")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val r = arr.optString(i, "").trim()
                                if (r.isNotBlank()) reasons.add(r)
                            }
                        }
                        channelTrustCache[k] = ChannelReputation(
                            channelName = v.optString("channelName", ""),
                            channelId = v.optString("channelId", ""),
                            status = status,
                            label = v.optString("label", ""),
                            fakeUploadCount = v.optInt("fakeUploadCount", 0),
                            verifiedUploadCount = v.optInt("verifiedUploadCount", 0),
                            inspectedVideoCount = v.optInt("inspectedVideoCount", 0),
                            communityReportCount = v.optInt("communityReportCount", 0),
                            reasons = reasons,
                            auditedAtMs = v.optLong("auditedAtMs", 0L),
                            expiresAtMs = expires
                        )
                    }
                }
            }
        }
        runCatching {
            val vJson = sp.getString(KEY_VIDEO_AUDITS, null)
            if (!vJson.isNullOrBlank()) {
                val obj = JSONObject(vJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val vid = keys.next()
                    val v = obj.optJSONObject(vid) ?: continue
                    val expires = v.optLong("expiresAtMs", 0L)
                    if (expires > now) {
                        val verdict = runCatching {
                            MovieVerifyVerdict.valueOf(v.optString("verdict", "UNKNOWN"))
                        }.getOrDefault(MovieVerifyVerdict.UNKNOWN)
                        val chName = v.optString("channelName", "")
                        val chId = v.optString("channelId", "")
                        val chRep = channelTrustCache[channelKey(chName, chId)]
                        videoAuditCache[vid] = MovieVerificationState(
                            videoId = vid,
                            isExpanded = false,
                            isLoading = false,
                            verdict = verdict,
                            detectedRealTitle = v.optString("detectedRealTitle", ""),
                            uploadedTitle = v.optString("uploadedTitle", ""),
                            fakeTitleDetected = v.optBoolean("fakeTitleDetected", verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE),
                            thumbnailVsVideoMismatch = v.optBoolean("thumbnailVsVideoMismatch", false),
                            heroMismatchDetected = v.optBoolean("heroMismatchDetected", false),
                            isNonMovieBlogOrVlog = v.optBoolean("isNonMovieBlogOrVlog", false),
                            inVideoFramesChecked = v.optInt("inVideoFramesChecked", 0),
                            videoCategory = v.optString("videoCategory", ""),
                            channelId = chId,
                            channelReputation = chRep,
                            verifiedAtMs = v.optLong("verifiedAtMs", 0L),
                            expiresAtMs = expires,
                            thumbnailMatchSummary = v.optString("thumbnailMatchSummary", ""),
                            commentSummary = v.optString("commentSummary", ""),
                            webCrossCheckSummary = v.optString("webCrossCheckSummary", ""),
                            confidencePercent = v.optInt("confidencePercent", 80),
                            fakeCommentCount = v.optInt("fakeCommentCount", 0),
                            realCommentCount = v.optInt("realCommentCount", 0),
                            communityFakeReports = v.optInt("communityFakeReports", 0),
                            communityFlagged = v.optBoolean("communityFlagged", false),
                            fromCloudCache = v.optBoolean("fromCloudCache", false),
                            providerLabel = v.optString("providerLabel", "72h Forensic Cache")
                        )
                    }
                }
            }
        }
    }

    private fun persistCaches() {
        val sp = prefs ?: return
        val now = System.currentTimeMillis()
        runCatching {
            val chOut = JSONObject()
            channelTrustCache.entries
                .filter { it.value.expiresAtMs > now }
                .sortedByDescending { it.value.auditedAtMs }
                .take(120)
                .forEach { (k, rep) ->
                    chOut.put(
                        k,
                        JSONObject()
                            .put("channelName", rep.channelName)
                            .put("channelId", rep.channelId)
                            .put("status", rep.status.name)
                            .put("label", rep.label)
                            .put("fakeUploadCount", rep.fakeUploadCount)
                            .put("verifiedUploadCount", rep.verifiedUploadCount)
                            .put("inspectedVideoCount", rep.inspectedVideoCount)
                            .put("communityReportCount", rep.communityReportCount)
                            .put("reasons", JSONArray(rep.reasons.take(4)))
                            .put("auditedAtMs", rep.auditedAtMs)
                            .put("expiresAtMs", rep.expiresAtMs)
                    )
                }

            val vidOut = JSONObject()
            videoAuditCache.entries
                .filter { it.value.expiresAtMs > now && it.value.verdict != MovieVerifyVerdict.UNKNOWN }
                .sortedByDescending { it.value.verifiedAtMs }
                .take(100)
                .forEach { (vid, st) ->
                    vidOut.put(
                        vid,
                        JSONObject()
                            .put("verdict", st.verdict.name)
                            .put("detectedRealTitle", st.detectedRealTitle)
                            .put("uploadedTitle", st.uploadedTitle)
                            .put("fakeTitleDetected", st.fakeTitleDetected)
                            .put("thumbnailVsVideoMismatch", st.thumbnailVsVideoMismatch)
                            .put("heroMismatchDetected", st.heroMismatchDetected)
                            .put("isNonMovieBlogOrVlog", st.isNonMovieBlogOrVlog)
                            .put("inVideoFramesChecked", st.inVideoFramesChecked)
                            .put("videoCategory", st.videoCategory)
                            .put("channelId", st.channelId)
                            .put("channelName", st.channelReputation?.channelName.orEmpty())
                            .put("verifiedAtMs", st.verifiedAtMs)
                            .put("expiresAtMs", st.expiresAtMs)
                            .put("thumbnailMatchSummary", st.thumbnailMatchSummary)
                            .put("commentSummary", st.commentSummary)
                            .put("webCrossCheckSummary", st.webCrossCheckSummary)
                            .put("confidencePercent", st.confidencePercent)
                            .put("fakeCommentCount", st.fakeCommentCount)
                            .put("realCommentCount", st.realCommentCount)
                            .put("communityFakeReports", st.communityFakeReports)
                            .put("communityFlagged", st.communityFlagged)
                            .put("fromCloudCache", st.fromCloudCache)
                            .put("providerLabel", st.providerLabel)
                    )
                }

            sp.edit()
                .putString(KEY_CHANNEL_TRUST, chOut.toString())
                .putString(KEY_VIDEO_AUDITS, vidOut.toString())
                .apply()
        }
    }

    fun getAllCachedVerifications(): Map<String, MovieVerificationState> {
        val now = System.currentTimeMillis()
        return videoAuditCache.filterValues { it.expiresAtMs > now && it.verdict != MovieVerifyVerdict.UNKNOWN }
    }

    fun getCachedVerification(videoId: String): MovieVerificationState? {
        val cached = videoAuditCache[videoId] ?: return null
        return if (cached.expiresAtMs > System.currentTimeMillis()) cached else null
    }

    fun getChannelReputation(channelName: String, channelId: String = ""): ChannelReputation? {
        val key = channelKey(channelName, channelId)
        val cached = channelTrustCache[key] ?: return null
        return if (cached.expiresAtMs > System.currentTimeMillis()) cached else null
    }

    fun getReportedFakeVideoIds(): Set<String> =
        cloudRegistry?.getLocalReportedVideoIds() ?: emptySet()

    suspend fun submitCommunityFakeReport(
        item: MediaItem,
        reasonCode: CommunityFakeReasonCode,
        note: String = ""
    ): CommunityReportSubmissionResult {
        val existingChannelId = videoAuditCache[item.id]?.channelId.orEmpty()
        val repo = cloudRegistry ?: return CommunityReportSubmissionResult(
            ok = true,
            syncedToCloud = false,
            communityFakeReports = 1,
            communityFlagged = false,
            channelStatus = ChannelTrustStatus.SUSPICIOUS
        )
        return repo.submitCommunityFakeReport(
            videoId = item.id,
            videoTitle = item.title,
            channelName = item.channel,
            channelId = existingChannelId,
            reasonCode = reasonCode,
            note = note
        )
    }

    fun patchCachedMovieCommunityReport(
        item: MediaItem,
        communityFakeReports: Int,
        communityFlagged: Boolean,
        channelStatus: ChannelTrustStatus,
        reasonSummary: String
    ): MovieVerificationState {
        val now = System.currentTimeMillis()
        val prev = videoAuditCache[item.id]
        val chId = prev?.channelId.orEmpty()
        val chKey = channelKey(item.channel, chId)
        val prevCh = channelTrustCache[chKey]
        val updatedCh = ChannelReputation(
            channelName = item.channel.ifBlank { prevCh?.channelName.orEmpty() },
            channelId = chId.ifBlank { prevCh?.channelId.orEmpty() },
            status = channelStatus,
            label = when (channelStatus) {
                ChannelTrustStatus.FAKE_UPLOADER_CHANNEL -> "Fake Uploader Channel"
                ChannelTrustStatus.SUSPICIOUS -> "Suspicious Channel"
                ChannelTrustStatus.TRUSTED_OFFICIAL -> "Official Studio"
                ChannelTrustStatus.NEUTRAL -> "Standard Channel"
            },
            fakeUploadCount = prevCh?.fakeUploadCount ?: 0,
            verifiedUploadCount = prevCh?.verifiedUploadCount ?: 0,
            inspectedVideoCount = prevCh?.inspectedVideoCount ?: 0,
            communityReportCount = maxOf((prevCh?.communityReportCount ?: 0) + 1, communityFakeReports),
            reasons = listOf("Community flagged ($communityFakeReports report${if (communityFakeReports > 1) "s" else ""}).") +
                (prevCh?.reasons?.take(3) ?: emptyList()),
            auditedAtMs = now,
            expiresAtMs = now + FORENSIC_AUDIT_TTL_MS
        )
        channelTrustCache[chKey] = updatedCh

        val updated = if (prev != null) {
            prev.copy(
                verdict = if (communityFlagged) MovieVerifyVerdict.NON_VERIFIED_FAKE else prev.verdict,
                communityFakeReports = communityFakeReports,
                communityFlagged = communityFlagged,
                channelReputation = updatedCh,
                expiresAtMs = now + FORENSIC_AUDIT_TTL_MS
            )
        } else {
            MovieVerificationState(
                videoId = item.id,
                isExpanded = false,
                isLoading = false,
                verdict = MovieVerifyVerdict.NON_VERIFIED_FAKE,
                detectedRealTitle = "",
                uploadedTitle = item.title,
                fakeTitleDetected = true,
                thumbnailVsVideoMismatch = true,
                heroMismatchDetected = false,
                isNonMovieBlogOrVlog = false,
                inVideoFramesChecked = 0,
                channelId = chId,
                channelReputation = updatedCh,
                verifiedAtMs = now,
                expiresAtMs = now + FORENSIC_AUDIT_TTL_MS,
                thumbnailMatchSummary = reasonSummary.ifBlank {
                    "Reported by viewer ($communityFakeReports report${if (communityFakeReports > 1) "s" else ""})."
                },
                commentSummary = "$communityFakeReports community fake report(s) recorded.",
                webCrossCheckSummary = "",
                confidencePercent = if (communityFlagged) 85 else 70,
                communityFakeReports = communityFakeReports,
                communityFlagged = communityFlagged,
                fromCloudCache = false,
                providerLabel = "Community Fake Report"
            )
        }
        videoAuditCache[item.id] = updated
        persistCaches()
        return updated
    }

    private fun updateChannelTrustRecord(
        channelName: String,
        channelId: String,
        isOfficial: Boolean,
        isFakeUpload: Boolean,
        reason: String
    ): ChannelReputation {
        val now = System.currentTimeMillis()
        val key = channelKey(channelName, channelId)
        val prev = channelTrustCache[key]?.takeIf { it.expiresAtMs > now }
        val fakeCount = (prev?.fakeUploadCount ?: 0) + if (isFakeUpload) 1 else 0
        val verifiedCount = (prev?.verifiedUploadCount ?: 0) + if (!isFakeUpload) 1 else 0
        val reasons = buildList {
            if (reason.isNotBlank()) add(reason)
            prev?.reasons?.forEach { if (it.isNotBlank() && it != reason) add(it) }
        }.take(4)

        val status = when {
            isOfficial && fakeCount == 0 -> ChannelTrustStatus.TRUSTED_OFFICIAL
            fakeCount >= 1 && !isOfficial -> ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
            fakeCount >= 2 -> ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
            isFakeUpload -> ChannelTrustStatus.SUSPICIOUS
            verifiedCount >= 1 && isOfficial -> ChannelTrustStatus.TRUSTED_OFFICIAL
            else -> ChannelTrustStatus.NEUTRAL
        }

        val label = when (status) {
            ChannelTrustStatus.FAKE_UPLOADER_CHANNEL -> "🚫 Fake Uploader Channel (ফেক চ্যানেল)"
            ChannelTrustStatus.SUSPICIOUS -> "⚠ Suspicious Uploader Channel"
            ChannelTrustStatus.TRUSTED_OFFICIAL -> "✓ Official Verified Studio"
            ChannelTrustStatus.NEUTRAL -> "Unverified Uploader Account"
        }

        val updated = ChannelReputation(
            channelName = channelName.ifBlank { prev?.channelName ?: "Unknown Channel" },
            channelId = channelId.ifBlank { prev?.channelId.orEmpty() },
            status = status,
            label = label,
            fakeUploadCount = fakeCount,
            verifiedUploadCount = verifiedCount,
            inspectedVideoCount = maxOf((prev?.inspectedVideoCount ?: 0) + 1, fakeCount + verifiedCount),
            reasons = reasons,
            auditedAtMs = now,
            expiresAtMs = now + FORENSIC_AUDIT_TTL_MS
        )
        if (key.isNotBlank()) {
            channelTrustCache[key] = updated
        }
        return updated
    }

    private data class YouTubeVideoDetails(
        val author: String = "",
        val channelId: String = "",
        val category: String = "",
        val shortDescription: String = "",
        val keywords: List<String> = emptyList(),
        val lengthSeconds: Long = 0L
    )

    /**
     * Fetches real YouTube videoDetails (category, channelId, shortDescription, keywords) via InnerTube
     * to catch non-movie vlogs/blogs/gaming/podcasts masquerading as movies.
     */
    private fun fetchYouTubeVideoDetails(videoId: String): YouTubeVideoDetails = runCatching {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return@runCatching YouTubeVideoDetails()
        val payload = JSONObject()
            .put("videoId", videoId)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20260201.00.00")
                        .put("hl", "en")
                        .put("gl", "US")
                )
            )
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            )
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use YouTubeVideoDetails()
            val root = JSONObject(res.body?.string().orEmpty())
            val vd = root.optJSONObject("videoDetails") ?: return@use YouTubeVideoDetails()
            val micro = root.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")
            val kwArr = vd.optJSONArray("keywords")
            val keywords = mutableListOf<String>()
            if (kwArr != null) {
                for (i in 0 until minOf(kwArr.length(), 16)) {
                    val kw = kwArr.optString(i, "").trim()
                    if (kw.isNotBlank()) keywords.add(kw)
                }
            }
            YouTubeVideoDetails(
                author = vd.optString("author", "").trim(),
                channelId = vd.optString("channelId", "").trim(),
                category = micro?.optString("category", "").orEmpty().trim(),
                shortDescription = vd.optString("shortDescription", "").trim().take(700),
                keywords = keywords,
                lengthSeconds = vd.optString("lengthSeconds", "0").toLongOrNull() ?: 0L
            )
        }
    }.getOrDefault(YouTubeVideoDetails())

    /**
     * Fetches real YouTube viewer comments for a video using 100% free zero-key sources.
     */
    suspend fun fetchVideoComments(videoId: String, maxCount: Int = 25): List<ViewerComment> =
        withContext(Dispatchers.IO) {
            if (!UrlSecurity.isValidYouTubeId(videoId)) return@withContext emptyList()
            val innerTube = runCatching { fetchCommentsInnerTube(videoId, maxCount) }.getOrDefault(emptyList())
            if (innerTube.isNotEmpty()) return@withContext innerTube

            val piped = runCatching { fetchCommentsPiped(videoId, maxCount) }.getOrDefault(emptyList())
            if (piped.isNotEmpty()) return@withContext piped

            runCatching { fetchCommentsInvidious(videoId, maxCount) }.getOrDefault(emptyList())
        }

    private fun fetchCommentsInnerTube(videoId: String, maxCount: Int): List<ViewerComment> {
        val nextBody = postYouTubeNext(videoId = videoId, continuation = null) ?: return emptyList()
        val root = runCatching { JSONObject(nextBody) }.getOrNull() ?: return emptyList()
        val commentToken = findCommentsContinuationToken(root) ?: return emptyList()
        val commentsBody = postYouTubeNext(videoId = null, continuation = commentToken) ?: return emptyList()
        val commentsRoot = runCatching { JSONObject(commentsBody) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<ViewerComment>()
        val seen = HashSet<String>()
        collectCommentsFromJson(commentsRoot, results, seen, maxCount)
        return results
    }

    private fun postYouTubeNext(videoId: String?, continuation: String?): String? {
        val payload = JSONObject().apply {
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else if (!videoId.isNullOrBlank()) {
                put("videoId", videoId)
            }
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20260201.00.00")
                        .put("hl", "en")
                        .put("gl", "US")
                )
            )
        }
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            )
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
            .build()
        return httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) null else res.body?.string()
        }
    }

    private fun findCommentsContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val sectionId = node.optString("sectionIdentifier", "")
                val targetId = node.optString("targetId", "")
                if (sectionId.contains("comment", ignoreCase = true) ||
                    targetId.contains("comment", ignoreCase = true)
                ) {
                    val direct = extractFirstContinuationToken(node)
                    if (!direct.isNullOrBlank()) return direct
                }
                if (node.has("commentsEntryPointHeaderRenderer")) {
                    val tok = extractFirstContinuationToken(node)
                    if (!tok.isNullOrBlank()) return tok
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val found = findCommentsContinuationToken(node.opt(key))
                    if (!found.isNullOrBlank()) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findCommentsContinuationToken(node.opt(i))
                    if (!found.isNullOrBlank()) return found
                }
            }
        }
        return null
    }

    private fun extractFirstContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val cmd = node.optJSONObject("continuationCommand")
                if (cmd != null) {
                    val token = cmd.optString("token", "")
                    if (token.length > 16) return token
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = extractFirstContinuationToken(node.opt(keys.next()))
                    if (!found.isNullOrBlank()) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = extractFirstContinuationToken(node.opt(i))
                    if (!found.isNullOrBlank()) return found
                }
            }
        }
        return null
    }

    private fun collectCommentsFromJson(
        node: Any?,
        out: MutableList<ViewerComment>,
        seen: MutableSet<String>,
        maxCount: Int
    ) {
        if (out.size >= maxCount || node == null) return
        when (node) {
            is JSONObject -> {
                val entity = node.optJSONObject("commentEntityPayload")
                if (entity != null) {
                    val props = entity.optJSONObject("properties")
                    val contentText = props?.optJSONObject("content")?.optString("content", "").orEmpty().trim()
                    val author = entity.optJSONObject("author")?.optString("displayName", "").orEmpty()
                        .ifBlank { "Viewer" }
                    val published = props?.optString("publishedTime", "").orEmpty()
                    val likes = entity.optJSONObject("toolbar")?.optString("likeCountNotliked", "").orEmpty()
                    if (contentText.isNotBlank() && seen.add(contentText.take(80))) {
                        out.add(buildViewerComment(author, contentText, likes, published))
                    }
                    return
                }
                val legacy = node.optJSONObject("commentRenderer")
                if (legacy != null) {
                    val contentText = extractYtText(legacy.optJSONObject("contentText")).trim()
                    val author = extractYtText(legacy.optJSONObject("authorText")).ifBlank { "Viewer" }
                    val published = extractYtText(legacy.optJSONObject("publishedTimeText"))
                    val likes = extractYtText(legacy.optJSONObject("voteCount"))
                    if (contentText.isNotBlank() && seen.add(contentText.take(80))) {
                        out.add(buildViewerComment(author, contentText, likes, published))
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < maxCount) {
                    collectCommentsFromJson(node.opt(keys.next()), out, seen, maxCount)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= maxCount) break
                    collectCommentsFromJson(node.opt(i), out, seen, maxCount)
                }
            }
        }
    }

    private fun extractYtText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        }
        return sb.toString()
    }

    private fun fetchCommentsPiped(videoId: String, maxCount: Int): List<ViewerComment> {
        for (base in pipedInstances) {
            val resList = runCatching {
                val req = Request.Builder()
                    .url("$base/comments/$videoId")
                    .header("User-Agent", "TrickA4ifTube-Android/2.6")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val arr = obj.optJSONArray("comments") ?: return@use emptyList()
                    val list = mutableListOf<ViewerComment>()
                    for (i in 0 until minOf(arr.length(), maxCount)) {
                        val c = arr.optJSONObject(i) ?: continue
                        val text = c.optString("commentText", "").trim()
                        if (text.isBlank()) continue
                        val author = c.optString("author", "Viewer").ifBlank { "Viewer" }
                        val likes = c.optInt("likeCount", 0).let { if (it > 0) it.toString() else "" }
                        val published = c.optString("commentedTime", "")
                        list.add(buildViewerComment(author, text, likes, published))
                    }
                    list
                }
            }.getOrDefault(emptyList())
            if (resList.isNotEmpty()) return resList
        }
        return emptyList()
    }

    private fun fetchCommentsInvidious(videoId: String, maxCount: Int): List<ViewerComment> {
        for (base in invidiousInstances) {
            val resList = runCatching {
                val req = Request.Builder()
                    .url("$base/api/v1/comments/$videoId")
                    .header("User-Agent", "TrickA4ifTube-Android/2.6")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val arr = obj.optJSONArray("comments") ?: return@use emptyList()
                    val list = mutableListOf<ViewerComment>()
                    for (i in 0 until minOf(arr.length(), maxCount)) {
                        val c = arr.optJSONObject(i) ?: continue
                        val text = c.optString("content", "").trim()
                        if (text.isBlank()) continue
                        val author = c.optString("author", "Viewer").ifBlank { "Viewer" }
                        val likes = c.optInt("likeCount", 0).let { if (it > 0) it.toString() else "" }
                        val published = c.optString("publishedText", "")
                        list.add(buildViewerComment(author, text, likes, published))
                    }
                    list
                }
            }.getOrDefault(emptyList())
            if (resList.isNotEmpty()) return resList
        }
        return emptyList()
    }

    private fun buildViewerComment(
        author: String,
        text: String,
        likes: String,
        published: String
    ): ViewerComment {
        val cleanText = text.replace(Regex("\\s+"), " ").trim().take(340)
        return ViewerComment(
            author = author.trim().take(48),
            text = cleanText,
            likesText = likes.trim(),
            publishedText = published.trim(),
            flagsFake = fakeCommentRegex.containsMatchIn(cleanText),
            flagsReal = realCommentRegex.containsMatchIn(cleanText)
        )
    }

    fun cleanMovieTitleForLookup(rawTitle: String): String {
        val stripped = rawTitle
            .replace(Regex("\\[[^\\]]*]|\\([^)]*\\)"), " ")
            .replace(
                Regex("(?i)\\b(new|latest|full\\s*movie|full\\s*film|hd\\s*movie|4k|1080p|720p|hindi\\s*dubbed|bangla\\s*dubbed|south\\s*indian|official|blockbuster|superhit|action\\s*movie|comedy\\s*movie|romantic\\s*movie|bangla\\s*natok|new\\s*natok|eid\\s*natok|full\\s*drama|202[0-9]|201[0-9])\\b"),
                " "
            )
            .replace(Regex("[|#•—–:/\\\\]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.take(70).ifBlank { rawTitle.take(60).trim() }
    }

    suspend fun fetchWebMovieCrossCheck(rawTitle: String, comments: List<ViewerComment>): String =
        withContext(Dispatchers.IO) {
            val cleaned = cleanMovieTitleForLookup(rawTitle)
            val commentHints = comments.mapNotNull { c ->
                realTitleHintRegex.find(c.text)?.groupValues?.getOrNull(1)?.trim()?.take(50)
            }.distinct().take(2)
            val primaryQuery = commentHints.firstOrNull()?.takeIf { it.length >= 3 } ?: cleaned
            if (primaryQuery.length < 2) return@withContext ""

            coroutineScope {
                val enWiki = async { fetchWikipediaSummary("en", "$primaryQuery film") }
                val bnWiki = async { fetchWikipediaSummary("bn", primaryQuery) }
                val itunes = async { fetchItunesMovies(primaryQuery) }
                val ddg = async { fetchDuckDuckGoSummary("$primaryQuery movie") }

                val chunks = listOfNotNull(
                    itunes.await().takeIf { it.isNotBlank() }?.let { "iTunes Movie DB: $it" },
                    enWiki.await().takeIf { it.isNotBlank() }?.let { "Wikipedia EN: $it" },
                    bnWiki.await().takeIf { it.isNotBlank() }?.let { "Wikipedia BN: $it" },
                    ddg.await().takeIf { it.isNotBlank() }?.let { "Web Fact: $it" }
                )
                chunks.joinToString("\n").take(1400)
            }
        }

    private fun fetchWikipediaSummary(lang: String, query: String): String = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$enc&format=json&srlimit=3"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TrickA4ifTube/2.6 (Android Movie Verifier)")
            .get()
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use ""
            val arr = JSONObject(res.body?.string().orEmpty())
                .optJSONObject("query")
                ?.optJSONArray("search") ?: return@use ""
            val lines = mutableListOf<String>()
            for (i in 0 until minOf(arr.length(), 3)) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                val snippet = item.optString("snippet", "")
                    .replace(Regex("<[^>]+>"), "")
                    .replace("&quot;", "\"")
                    .replace("&amp;", "&")
                    .trim()
                    .take(140)
                if (title.isNotBlank()) lines.add("$title — $snippet")
            }
            lines.joinToString(" | ")
        }
    }.getOrDefault("")

    private fun fetchItunesMovies(query: String): String = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$enc&media=movie&limit=3"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TrickA4ifTube/2.6")
            .get()
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use ""
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("results") ?: return@use ""
            val lines = mutableListOf<String>()
            for (i in 0 until minOf(arr.length(), 3)) {
                val m = arr.optJSONObject(i) ?: continue
                val name = m.optString("trackName", "").trim()
                val year = m.optString("releaseDate", "").take(4)
                val director = m.optString("artistName", "").trim()
                val genre = m.optString("primaryGenreName", "").trim()
                if (name.isNotBlank()) {
                    lines.add("$name (${year.ifBlank { "?" }}, $genre, dir. $director)")
                }
            }
            lines.joinToString(" | ")
        }
    }.getOrDefault("")

    private fun fetchDuckDuckGoSummary(query: String): String = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.duckduckgo.com/?q=$enc&format=json&no_html=1&skip_disambig=1"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TrickA4ifTube/2.6")
            .get()
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use ""
            val obj = JSONObject(res.body?.string().orEmpty())
            val heading = obj.optString("Heading", "").trim()
            val abstractText = obj.optString("AbstractText", "").trim().take(180)
            if (heading.isNotBlank() && abstractText.isNotBlank()) "$heading: $abstractText" else ""
        }
    }.getOrDefault("")

    private fun downloadSingleBitmap(url: String, maxWidth: Int = 420): Bitmap? = runCatching {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            val bytes = res.body?.bytes() ?: return@use null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
            if (decoded.width > maxWidth) {
                val ratio = maxWidth.toFloat() / decoded.width.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    maxWidth,
                    (decoded.height * ratio).toInt().coerceAtLeast(120),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }
    }.getOrNull()

    private data class ForensicFrameBundle(
        val customThumb: Bitmap?,
        val inVideoFrames: List<Bitmap>
    ) {
        fun allBitmaps(): List<Bitmap> = buildList {
            if (customThumb != null) add(customThumb)
            addAll(inVideoFrames)
        }

        fun recycleAll() {
            customThumb?.let { bmp ->
                if (!bmp.isRecycled) runCatching { bmp.recycle() }
            }
            inVideoFrames.forEach { bmp ->
                if (!bmp.isRecycled) runCatching { bmp.recycle() }
            }
        }
    }

    /**
     * Downloads uploader's custom thumbnail (hqdefault.jpg) + YouTube's 3 ACTUAL inside-video
     * snapshots (1.jpg @25%, 2.jpg @50%, 3.jpg @75%) in parallel for forensic hero-swap detection.
     */
    private suspend fun downloadForensicFrames(thumbnailUrl: String, videoId: String): ForensicFrameBundle =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val thumbUrl = if (UrlSecurity.isValidYouTubeId(videoId)) {
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                } else {
                    thumbnailUrl
                }
                val customDeferred = async {
                    downloadSingleBitmap(thumbUrl, 440)
                        ?: thumbnailUrl.takeIf { it.startsWith("https://") && it != thumbUrl }
                            ?.let { downloadSingleBitmap(it, 440) }
                }
                val frameJobs = if (UrlSecurity.isValidYouTubeId(videoId)) {
                    listOf("1.jpg", "2.jpg", "3.jpg").map { suffix ->
                        async { downloadSingleBitmap("https://i.ytimg.com/vi/$videoId/$suffix", 360) }
                    }
                } else {
                    emptyList()
                }
                val custom = customDeferred.await()
                val frames = frameJobs.mapNotNull { it.await() }
                ForensicFrameBundle(customThumb = custom, inVideoFrames = frames)
            }
        }

    /**
     * Full 4-Frame Forensic Movie/Natok Authenticity & Channel Trust Audit (with 72-Hour Cache).
     */
    suspend fun verifyMovieAuthenticity(
        item: MediaItem,
        language: AppLanguage = AppLanguage.EN,
        forceRefresh: Boolean = false
    ): MovieVerificationState = coroutineScope {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = getCachedVerification(item.id)
            if (cached != null && cached.verdict != MovieVerifyVerdict.UNKNOWN && !cached.communityFlagged) {
                return@coroutineScope cached
            }
            // Global Cloud Forensic Registry lookup (0ms AI bypass, zero sign-in required)
            val repo = cloudRegistry
            if (repo != null) {
                val cloudMovieDeferred = async { repo.fetchCloudMovieForensic(item.id) }
                val cloudChannelDeferred = async { repo.fetchCloudChannelTrust(item.channel, "") }
                val cloudMovie = cloudMovieDeferred.await()
                val cloudChannel = cloudChannelDeferred.await()
                if (cloudChannel != null) {
                    val chKey = channelKey(item.channel, cloudChannel.channelId)
                    channelTrustCache[chKey] = cloudChannel
                }
                if (cloudMovie != null && repo.isCloudForensicFresh(cloudMovie) && !cloudMovie.communityFlagged) {
                    val fromCloud = MovieVerificationState(
                        videoId = item.id,
                        isExpanded = true,
                        isLoading = false,
                        verdict = cloudMovie.verdict,
                        detectedRealTitle = cloudMovie.suggestedRealTitle,
                        uploadedTitle = cloudMovie.uploadedTitle.ifBlank { item.title },
                        fakeTitleDetected = cloudMovie.fakeTitleDetected.isNotBlank() ||
                            cloudMovie.verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE,
                        thumbnailVsVideoMismatch = cloudMovie.thumbnailVsVideoMismatch,
                        heroMismatchDetected = cloudMovie.thumbnailVsVideoMismatch,
                        isNonMovieBlogOrVlog = false,
                        inVideoFramesChecked = 0,
                        channelId = cloudChannel?.channelId.orEmpty(),
                        channelReputation = cloudChannel ?: getChannelReputation(item.channel),
                        verifiedAtMs = if (cloudMovie.auditedAtMs > 0L) cloudMovie.auditedAtMs else now,
                        expiresAtMs = (if (cloudMovie.auditedAtMs > 0L) cloudMovie.auditedAtMs else now) + FORENSIC_AUDIT_TTL_MS,
                        thumbnailMatchSummary = cloudMovie.reason,
                        commentSummary = if (cloudMovie.communityFakeReports > 0) {
                            "${cloudMovie.communityFakeReports} community fake report(s) recorded."
                        } else {
                            "Synced instantaneously from Global Cloud Forensic Registry."
                        },
                        webCrossCheckSummary = "",
                        confidencePercent = cloudMovie.confidence,
                        communityFakeReports = cloudMovie.communityFakeReports,
                        communityFlagged = cloudMovie.communityFlagged,
                        fromCloudCache = true,
                        providerLabel = "Global Cloud Forensic Registry"
                    )
                    videoAuditCache[item.id] = fromCloud
                    persistCaches()
                    return@coroutineScope fromCloud
                }
            }
        }

        val annotated = ZoneCatalog.annotateAuthenticity(item)
        val commentsDeferred = async { fetchVideoComments(item.id, maxCount = 24) }
        val detailsDeferred = async { withContext(Dispatchers.IO) { fetchYouTubeVideoDetails(item.id) } }
        val framesDeferred = async { downloadForensicFrames(item.thumbnailUrl, item.id) }

        val comments = commentsDeferred.await()
        val videoDetails = detailsDeferred.await()
        val webEvidence = fetchWebMovieCrossCheck(item.title, comments)
        val frames = framesDeferred.await()

        val effectiveChannel = videoDetails.author.ifBlank { item.channel }
        val effectiveDurationSec = if (item.durationSec > 0L) item.durationSec else videoDetails.lengthSeconds
        val isStrictOfficial = strictOfficialStudioRegex.containsMatchIn(effectiveChannel)
        val existingChannelRep = getChannelReputation(effectiveChannel, videoDetails.channelId)
        val isKnownFakeChannel = existingChannelRep?.status == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL

        val categoryLower = videoDetails.category.lowercase()
        val metaHaystack = "${item.title} $effectiveChannel ${videoDetails.category} ${videoDetails.shortDescription} ${videoDetails.keywords.joinToString(" ")}"
        val isNonMovieCategory = categoryLower in setOf(
            "people & blogs", "gaming", "howto & style", "autos & vehicles",
            "pets & animals", "sports", "news & politics", "travel & events", "science & technology"
        )
        val heuristicNonMovieVlog = isNonMovieCategory || nonMovieBlogVlogRegex.containsMatchIn(metaHaystack)
        val isBlockbusterBaitOnUnverified = blockbusterFakeBaitRegex.containsMatchIn(item.title) &&
            !isStrictOfficial && !item.isVerifiedChannel

        val fakeCommentCount = comments.count { it.flagsFake }
        val realCommentCount = comments.count { it.flagsReal }
        val commentHintTitle = comments.firstNotNullOfOrNull { c ->
            realTitleHintRegex.find(c.text)?.groupValues?.getOrNull(1)?.trim()
        }

        val langName = when (language) {
            AppLanguage.BN -> "Bengali (Bangla)"
            AppLanguage.HI -> "Hindi"
            AppLanguage.UR -> "Urdu"
            AppLanguage.EN -> "English"
        }

        val commentsSnippet = if (comments.isEmpty()) {
            "No public comments returned by YouTube."
        } else {
            comments.take(15).joinToString("\n") { c ->
                val flag = when {
                    c.flagsFake -> "[FAKE-SIGNAL] "
                    c.flagsReal -> "[POSITIVE] "
                    else -> ""
                }
                "- $flag${c.author}: ${c.text.take(180)}"
            }
        }

        val inVideoCount = frames.inVideoFrames.size
        val prompt = """
You are a STRICT FORENSIC Anti-Clickbait Movie & Natok Auditor inside TRICK A4IF TUBE.
CRITICAL PROBLEM YOU MUST CATCH:
Fake uploaders steal a famous hero's poster/photo for Image 1 (custom thumbnail) and write a famous/new movie title, while the ACTUAL inside-video frames (Images 2, 3, 4 captured by YouTube at 25%, 50%, 75%) show a COMPLETELY DIFFERENT old/B-grade movie, different hero/actors, or a non-movie vlog/blog!

ATTACHED IMAGES (${frames.allBitmaps().size} total):
- Image 1: Uploader's CUSTOM THUMBNAIL (can be Photoshopped/faked with another hero's face!)
- Images 2..${1 + inVideoCount}: YouTube's ACTUAL INSIDE-VIDEO FRAMES at 25%, 50%, 75% runtime (cannot be faked).

VIDEO METADATA:
- Uploaded Title: ${annotated.title}
- Channel: $effectiveChannel (strictOfficialStudio=$isStrictOfficial, verifiedBadge=${annotated.isVerifiedChannel}, priorFakeUploader=$isKnownFakeChannel)
- YouTube Category: ${videoDetails.category.ifBlank { "Unknown" }}
- Duration: ${annotated.durationText.ifBlank { "${effectiveDurationSec}s" }}
- Short Description: ${videoDetails.shortDescription.take(260).ifBlank { "None" }}
- Viewer Fake-Flag Comments: $fakeCommentCount | Positive Comments: $realCommentCount

Web / Wikipedia / iTunes Movie Cross-Check:
${webEvidence.ifBlank { "No exact database hit returned." }}

Real YouTube Viewer Comments:
$commentsSnippet

ZERO-TRUST FORENSIC RULES (NEVER FALSELY VERIFY A FAKE!):
1. COMPARE IMAGE 1 (custom thumbnail) AGAINST IMAGES 2..${1 + inVideoCount} (actual inside-video frames):
   - If the hero/actors, visual style, lighting, era, aspect ratio, or movie scene inside Images 2..${1 + inVideoCount} do NOT clearly match the hero/movie advertised in Image 1 and the title -> MUST set "thumbnailVsVideoMismatch": true, "heroMismatchDetected": true, "verdict": "NON_VERIFIED_FAKE"!
2. If inside frames or YouTube Category/Description show a vlog, blog, reaction, podcast, interview, gaming, or slideshow instead of a real movie/natok -> MUST set "isNonMovieBlogOrVlog": true, "verdict": "NON_VERIFIED_FAKE"!
3. If an unverified/non-official channel claims a recent blockbuster, unreleased/upcoming film, or "New 2025/2026/2027 Full Movie" without crystal-clear proof across inside-video frames + official studio + web release confirmation -> default to "NON_VERIFIED_FAKE" and explicitly state in `thumbnailMatchSummary` / `webCrossCheckSummary` that this movie does NOT appear to be officially released or uploaded on YouTube yet (do NOT invent or substitute unrelated old movie info!).
4. Set "verdict": "VERIFIED_REAL" ONLY when ALL FOUR align 100%: (a) Inside-video frames match the exact same hero & movie shown on thumbnail, (b) Title is not fake/bait, (c) Not a vlog/blog/review, (d) Channel or viewer comments confirm authenticity.
5. ALWAYS deduce `detectedRealTitle` honestly (if unreleased/unavailable, clearly write "Not yet officially released / unverified upload" instead of guessing a fake title).
6. Write `thumbnailMatchSummary`, `commentSummary`, and `webCrossCheckSummary` concisely in $langName.

Respond ONLY with valid JSON (no markdown fences):
{
  "verdict": "VERIFIED_REAL" or "NON_VERIFIED_FAKE",
  "detectedRealTitle": "Real official movie or natok title",
  "fakeTitleDetected": true or false,
  "thumbnailVsVideoMismatch": true or false,
  "heroMismatchDetected": true or false,
  "isNonMovieBlogOrVlog": true or false,
  "thumbnailMatchSummary": "Compare custom thumbnail hero/poster vs actual inside-video frames",
  "commentSummary": "Short summary of viewer comments",
  "webCrossCheckSummary": "Short web/Google/Wikipedia/iTunes verification finding",
  "confidencePercent": 0 to 100
}
""".trimIndent()

        val aiPair = runFirebaseVisionOrFreeFallback(prompt, frames.allBitmaps())
        frames.recycleAll()

        val parsed = aiPair?.first?.let { parseVerificationJson(it) }

        val hardFakeGuard = isKnownFakeChannel ||
            heuristicNonMovieVlog ||
            isBlockbusterBaitOnUnverified ||
            annotated.possibleFakeMismatch ||
            fakeCommentCount >= 1 ||
            (commentHintTitle != null && !item.title.contains(commentHintTitle, ignoreCase = true))

        val finalThumbMismatch = (parsed?.thumbnailVsVideoMismatch == true) ||
            (parsed?.heroMismatchDetected == true) ||
            isBlockbusterBaitOnUnverified
        val finalHeroMismatch = (parsed?.heroMismatchDetected == true) || isBlockbusterBaitOnUnverified
        val finalNonMovieVlog = (parsed?.isNonMovieBlogOrVlog == true) || heuristicNonMovieVlog

        val finalVerdict = when {
            hardFakeGuard || finalThumbMismatch || finalHeroMismatch || finalNonMovieVlog ->
                MovieVerifyVerdict.NON_VERIFIED_FAKE
            parsed != null && parsed.verdict == MovieVerifyVerdict.VERIFIED_REAL -> {
                // Zero-trust guardrail: require either strict official studio OR verified badge OR inside-video visual frames + positive evidence
                if (isStrictOfficial || item.isVerifiedChannel || (inVideoCount >= 2 && parsed.confidencePercent >= 78 && fakeCommentCount == 0)) {
                    MovieVerifyVerdict.VERIFIED_REAL
                } else {
                    MovieVerifyVerdict.NON_VERIFIED_FAKE
                }
            }
            parsed != null -> MovieVerifyVerdict.NON_VERIFIED_FAKE
            isStrictOfficial && fakeCommentCount == 0 && !heuristicNonMovieVlog -> MovieVerifyVerdict.VERIFIED_REAL
            else -> MovieVerifyVerdict.NON_VERIFIED_FAKE
        }

        val isFake = finalVerdict == MovieVerifyVerdict.NON_VERIFIED_FAKE
        val flagReason = when {
            finalHeroMismatch -> "Hero / thumbnail swap detected vs actual inside-video frames"
            finalNonMovieVlog -> "Non-movie vlog/blog/review uploaded under movie tag (${videoDetails.category.ifBlank { "Vlog" }})"
            finalThumbMismatch -> "Custom thumbnail does not match inside-video frames"
            fakeCommentCount > 0 -> "$fakeCommentCount viewer comment(s) exposed fake movie/re-upload"
            isBlockbusterBaitOnUnverified -> "Unverified channel claiming blockbuster full movie"
            isFake -> "Unverified movie upload failed zero-trust 4-frame audit"
            else -> "Verified authentic movie/natok across 4 frames"
        }

        val channelRep = updateChannelTrustRecord(
            channelName = effectiveChannel,
            channelId = videoDetails.channelId,
            isOfficial = isStrictOfficial,
            isFakeUpload = isFake,
            reason = flagReason
        )

        val realTitle = parsed?.detectedRealTitle?.takeIf { it.isNotBlank() }
            ?: commentHintTitle
            ?: extractFirstWebTitle(webEvidence)
            ?: cleanMovieTitleForLookup(item.title)

        val thumbSummary = parsed?.thumbnailMatchSummary?.takeIf { it.isNotBlank() } ?: when {
            finalHeroMismatch -> "Thumbnail hero/poster does not match the actual inside-video frames (possible hero-swap fake)."
            finalNonMovieVlog -> "Inside video appears to be a non-movie vlog/blog (${videoDetails.category.ifBlank { "Non-Movie" }})."
            isFake -> "Audited $inVideoCount inside-video frame(s) against custom thumbnail; unverified upload flagged."
            else -> "Custom thumbnail and all $inVideoCount inside-video frame(s) match the same movie & cast."
        }

        val commentSummary = parsed?.commentSummary?.takeIf { it.isNotBlank() } ?: when {
            comments.isEmpty() -> "No public comments returned; audited via 4-frame vision & channel trust registry."
            fakeCommentCount > 0 -> "$fakeCommentCount viewer comment(s) warn about fake/wrong movie or mismatched hero."
            realCommentCount > 0 -> "$realCommentCount viewer comment(s) confirm authentic movie/natok quality."
            else -> "Analyzed ${comments.size} viewer comment(s)."
        }

        val webSummary = parsed?.webCrossCheckSummary?.takeIf { it.isNotBlank() } ?: webEvidence.take(180).ifBlank {
            "Audited against official studio registry, YouTube category (${videoDetails.category.ifBlank { "N/A" }}) & web movie index."
        }

        val result = MovieVerificationState(
            videoId = item.id,
            isExpanded = true,
            isLoading = false,
            verdict = finalVerdict,
            detectedRealTitle = realTitle,
            uploadedTitle = item.title,
            fakeTitleDetected = isFake,
            thumbnailVsVideoMismatch = finalThumbMismatch,
            heroMismatchDetected = finalHeroMismatch,
            isNonMovieBlogOrVlog = finalNonMovieVlog,
            inVideoFramesChecked = inVideoCount,
            videoCategory = videoDetails.category,
            channelId = videoDetails.channelId,
            channelReputation = channelRep,
            verifiedAtMs = now,
            expiresAtMs = now + FORENSIC_AUDIT_TTL_MS,
            thumbnailMatchSummary = thumbSummary,
            commentSummary = commentSummary,
            webCrossCheckSummary = webSummary,
            confidencePercent = (parsed?.confidencePercent ?: if (isFake) 84 else 86).coerceIn(25, 99),
            fakeCommentCount = fakeCommentCount,
            realCommentCount = realCommentCount,
            comments = comments,
            providerLabel = aiPair?.second ?: "4-Frame Forensic Audit (72h Cache)",
            error = null
        )

        videoAuditCache[item.id] = result
        persistCaches()
        // Fire-and-forget silent background cloud sync (if an authenticated session is active)
        cloudRegistry?.let { repo ->
            backgroundSyncScope.launch {
                runCatching { repo.publishCloudMovieForensic(result, effectiveChannel, videoDetails.channelId) }
                runCatching { repo.publishCloudChannelTrust(channelRep) }
            }
        }
        result
    }

    private suspend fun runFirebaseVisionOrFreeFallback(
        prompt: String,
        bitmaps: List<Bitmap>
    ): Pair<String, String>? {
        val validBitmaps = bitmaps.filter { !it.isRecycled }.take(4)
        val firebaseModels = listOf(
            "gemini-4-hydrogen" to ThinkingLevel.LOW,
            "gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL
        )
        for ((modelName, thinkingLevel) in firebaseModels) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        temperature = 0.15f
                        thinkingConfig = thinkingConfig {
                            this.thinkingLevel = thinkingLevel
                        }
                    }
                )
                val response = withTimeout(22_000L) {
                    if (validBitmaps.isNotEmpty()) {
                        model.generateContent(
                            content {
                                validBitmaps.forEach { bmp -> image(bmp) }
                                text(prompt)
                            }
                        )
                    } else {
                        model.generateContent(prompt)
                    }
                }
                val text = response.text?.trim().orEmpty()
                if (text.contains("{") && text.contains("verdict")) {
                    return text to "4-Frame Forensic AI Vision"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Fail over to next free model
            }
        }

        // Free zero-key Pollinations fallback
        return withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject()
                    .put("model", "openai-fast")
                    .put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", "Return valid JSON only."))
                            .put(JSONObject().put("role", "user").put("content", prompt))
                    )
                val req = Request.Builder()
                    .url("https://text.pollinations.ai/openai")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .header("User-Agent", "TrickA4ifTube-Android/2.6")
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val text = obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        .orEmpty()
                        .trim()
                    if (text.contains("{") && text.contains("verdict")) {
                        text to "Free Forensic Web Verify"
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }

    private data class ParsedVerify(
        val verdict: MovieVerifyVerdict,
        val detectedRealTitle: String,
        val fakeTitleDetected: Boolean,
        val thumbnailVsVideoMismatch: Boolean,
        val heroMismatchDetected: Boolean,
        val isNonMovieBlogOrVlog: Boolean,
        val thumbnailMatchSummary: String,
        val commentSummary: String,
        val webCrossCheckSummary: String,
        val confidencePercent: Int
    )

    private fun parseVerificationJson(raw: String): ParsedVerify? = runCatching {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return@runCatching null
        val obj = JSONObject(raw.substring(start, end + 1))
        val verdictStr = obj.optString("verdict", "").uppercase()
        val verdict = when {
            verdictStr.contains("NON_VERIFIED") || verdictStr.contains("FAKE") || verdictStr.contains("UNVERIFIED") ->
                MovieVerifyVerdict.NON_VERIFIED_FAKE
            verdictStr.contains("VERIFIED") || verdictStr.contains("REAL") ->
                MovieVerifyVerdict.VERIFIED_REAL
            else -> MovieVerifyVerdict.NON_VERIFIED_FAKE
        }
        ParsedVerify(
            verdict = verdict,
            detectedRealTitle = obj.optString("detectedRealTitle", "").trim(),
            fakeTitleDetected = obj.optBoolean("fakeTitleDetected", verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE),
            thumbnailVsVideoMismatch = obj.optBoolean("thumbnailVsVideoMismatch", false),
            heroMismatchDetected = obj.optBoolean("heroMismatchDetected", false),
            isNonMovieBlogOrVlog = obj.optBoolean("isNonMovieBlogOrVlog", false),
            thumbnailMatchSummary = obj.optString("thumbnailMatchSummary", "").trim(),
            commentSummary = obj.optString("commentSummary", "").trim(),
            webCrossCheckSummary = obj.optString("webCrossCheckSummary", "").trim(),
            confidencePercent = obj.optInt("confidencePercent", 80)
        )
    }.getOrNull()

    private fun extractFirstWebTitle(webEvidence: String): String? {
        if (webEvidence.isBlank()) return null
        val itunesMatch = Regex("iTunes Movie DB:\\s*([^|(]{2,55})").find(webEvidence)
        if (itunesMatch != null) return itunesMatch.groupValues[1].trim()
        val wikiMatch = Regex("Wikipedia (?:EN|BN):\\s*([^—|]{2,55})").find(webEvidence)
        if (wikiMatch != null) return wikiMatch.groupValues[1].trim()
        return null
    }
}
