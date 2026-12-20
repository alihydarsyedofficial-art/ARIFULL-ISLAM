package com.example.firebase

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.R
import com.example.config.EndpointsConfig
import com.example.model.ChannelReputation
import com.example.model.ChannelTrustStatus
import com.example.model.CommunityFakeReasonCode
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class CloudMovieForensicRecord(
    val videoId: String,
    val uploadedTitle: String,
    val channelName: String,
    val channelKey: String,
    val verdict: MovieVerifyVerdict,
    val confidence: Int,
    val suggestedRealTitle: String,
    val fakeTitleDetected: String,
    val thumbnailMatchesContent: Boolean,
    val thumbnailVsVideoMismatch: Boolean,
    val reason: String,
    val communityFakeReports: Int,
    val communityFlagged: Boolean,
    val auditedAtMs: Long,
    val updatedAtMs: Long
)

data class CommunityReportSubmissionResult(
    val ok: Boolean,
    val alreadyReported: Boolean = false,
    val syncedToCloud: Boolean = false,
    val communityFakeReports: Int = 0,
    val communityFlagged: Boolean = false,
    val channelStatus: ChannelTrustStatus = ChannelTrustStatus.SUSPICIOUS,
    val error: String? = null
)

/**
 * Global Cloud Forensic Movie/Channel Registry & Zero-Sign-In Community Fake Reporting Repository.
 *
 * - Reads `/movieForensicRegistry/{videoId}` and `/channelTrustRegistry/{channelKey}` directly via
 *   public point-get (0ms instant global badge lookup, zero sign-in required).
 * - Gracefully handles offline/unreachable Firestore states with fast timeouts, local Firestore
 *   cache (`Source.CACHE`) fallback, and an automatic backoff window so background verification
 *   never stalls or spams `E/FirestoreError` logs when offline.
 * - Saves viewer fake reports locally in SharedPreferences for immediate anti-spam & UI updates
 *   without showing any Sign-In button or requiring login.
 * - Whenever a Firebase Auth session already exists in the background, silently performs the atomic
 *   Firestore WriteBatch matching `firestore.rules` 1:1.
 */
class CloudForensicRegistryRepository(context: Context) {
    companion object {
        private const val TAG = "CloudForensicRegistry"
        const val CLOUD_FORENSIC_TTL_MS: Long = 72L * 60L * 60L * 1000L
        private const val CLOUD_READ_TIMEOUT_MS: Long = 3_000L
        private const val CLOUD_WRITE_TIMEOUT_MS: Long = 6_000L
        private const val OFFLINE_BACKOFF_MS: Long = 60_000L
        private const val PREFS_NAME = "tricka4if_community_fake_reports_v1"
        private const val KEY_REPORTED_MAP = "reported_videos_json"
        private const val KEY_ANON_REPORTER_TOKEN = "anon_reporter_token_v1"
        private const val DEFAULT_RELAY_API_BASE = ""
        private const val MAX_LOCAL_REPORTS = 500
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")
    }

    private enum class OperationType(val value: String) {
        CREATE("create"),
        UPDATE("update"),
        GET("get"),
        WRITE("write")
    }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val relayHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun getOrCreateAnonReporterToken(): String {
        val existing = prefs.getString(KEY_ANON_REPORTER_TOKEN, null)
        if (!existing.isNullOrBlank() && existing.length >= 16) return existing
        val generated = UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_ANON_REPORTER_TOKEN, generated).apply()
        return generated
    }

    private fun resolveRelayApiBase(): String {
        return EndpointsConfig.getActiveWorkerUrl(appContext).ifBlank { DEFAULT_RELAY_API_BASE }
    }

    private fun fetchRelayForensicStatus(
        videoId: String = "",
        channelName: String = "",
        channelId: String = ""
    ): Pair<CloudMovieForensicRecord?, ChannelReputation?> {
        if (!isDeviceOnline()) return null to null
        val relayBase = resolveRelayApiBase()
        if (!relayBase.startsWith("https://")) return null to null
        return runCatching {
            val sb = StringBuilder(relayBase)
                .append("/api/yt?action=forensic_status")
            if (videoId.isNotBlank()) {
                sb.append("&videoId=").append(URLEncoder.encode(videoId, "UTF-8"))
            }
            if (channelName.isNotBlank()) {
                sb.append("&channelName=").append(URLEncoder.encode(channelName.take(140), "UTF-8"))
            }
            if (channelId.isNotBlank()) {
                sb.append("&channelId=").append(URLEncoder.encode(channelId.take(128), "UTF-8"))
            }
            val req = Request.Builder()
                .url(sb.toString())
                .header("Accept", "application/json")
                .get()
                .build()
            relayHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null to null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use null to null
                val root = JSONObject(body)
                if (!root.optBoolean("ok", false)) return@use null to null

                val movieObj = root.optJSONObject("movie")
                val movie = if (movieObj != null && videoId.isNotBlank()) {
                    val verdict = if (movieObj.optString("verdict") == "VERIFIED_REAL") {
                        MovieVerifyVerdict.VERIFIED_REAL
                    } else {
                        MovieVerifyVerdict.NON_VERIFIED_FAKE
                    }
                    CloudMovieForensicRecord(
                        videoId = videoId,
                        uploadedTitle = movieObj.optString("uploadedTitle").trim().take(220),
                        channelName = movieObj.optString("channelName").trim().take(140),
                        channelKey = movieObj.optString("channelKey").trim().take(128),
                        verdict = verdict,
                        confidence = movieObj.optInt("confidence", 75).coerceIn(0, 100),
                        suggestedRealTitle = movieObj.optString("suggestedRealTitle").trim().take(220),
                        fakeTitleDetected = movieObj.optString("fakeTitleDetected").trim().take(220),
                        thumbnailMatchesContent = movieObj.optBoolean("thumbnailMatchesContent", false),
                        thumbnailVsVideoMismatch = movieObj.optBoolean("thumbnailVsVideoMismatch", false),
                        reason = movieObj.optString("reason").trim().take(500),
                        communityFakeReports = movieObj.optInt("communityFakeReports", 0).coerceIn(0, 100000),
                        communityFlagged = movieObj.optBoolean("communityFlagged", false),
                        auditedAtMs = movieObj.optLong("auditedAtMs", System.currentTimeMillis()),
                        updatedAtMs = movieObj.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                } else null

                val chObj = root.optJSONObject("channel")
                val channel = if (chObj != null) {
                    val status = parseTrustStatus(chObj.optString("status"))
                    val fakeCount = chObj.optInt("fakeVideoCount", 0).coerceIn(0, 10000)
                    val verifiedCount = chObj.optInt("verifiedVideoCount", 0).coerceIn(0, 10000)
                    val reports = chObj.optInt("communityReportCount", 0).coerceIn(0, 100000)
                    val reason = chObj.optString("reason").trim().take(500)
                    val auditedAt = chObj.optLong("auditedAtMs", System.currentTimeMillis())
                    val label = when (status) {
                        ChannelTrustStatus.TRUSTED_OFFICIAL -> "Official Studio"
                        ChannelTrustStatus.FAKE_UPLOADER_CHANNEL -> "Fake Uploader Channel"
                        ChannelTrustStatus.SUSPICIOUS -> "Suspicious Channel"
                        ChannelTrustStatus.NEUTRAL -> "Standard Channel"
                    }
                    ChannelReputation(
                        channelName = chObj.optString("channelName").ifBlank { channelName }.take(140),
                        channelId = chObj.optString("channelId").ifBlank { channelId }.take(128),
                        status = status,
                        label = label,
                        fakeUploadCount = fakeCount,
                        verifiedUploadCount = verifiedCount,
                        inspectedVideoCount = fakeCount + verifiedCount,
                        communityReportCount = reports,
                        reasons = if (reason.isNotBlank()) listOf(reason) else emptyList(),
                        auditedAtMs = auditedAt,
                        expiresAtMs = auditedAt + CLOUD_FORENSIC_TTL_MS
                    )
                } else null

                movie to channel
            }
        }.getOrDefault(null to null)
    }

    private fun submitRelayFakeReport(
        videoId: String,
        videoTitle: String,
        channelName: String,
        channelId: String,
        reasonCode: CommunityFakeReasonCode,
        note: String
    ): CommunityReportSubmissionResult? {
        if (!isDeviceOnline()) return null
        val relayBase = resolveRelayApiBase()
        if (!relayBase.startsWith("https://")) return null
        return runCatching {
            val payload = JSONObject()
                .put("videoId", videoId)
                .put("videoTitle", videoTitle)
                .put("channelName", channelName)
                .put("channelId", channelId)
                .put("reasonCode", reasonCode.name)
                .put("note", note)
                .put("platform", "android")
                .put("reporterToken", getOrCreateAnonReporterToken())
            val req = Request.Builder()
                .url("$relayBase/api/yt?action=report_fake")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            relayHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = if (body.isNotBlank()) runCatching { JSONObject(body) }.getOrNull() else null
                if (resp.code == 429) {
                    return@use CommunityReportSubmissionResult(
                        ok = false,
                        syncedToCloud = false,
                        error = root?.optString("error")?.ifBlank { null }
                            ?: "Too many reports submitted. Please retry later."
                    )
                }
                if (!resp.isSuccessful || root == null || !root.optBoolean("ok", false)) {
                    return@use null
                }
                CommunityReportSubmissionResult(
                    ok = true,
                    alreadyReported = root.optBoolean("alreadyReported", false),
                    syncedToCloud = root.optBoolean("syncedToCloud", true),
                    communityFakeReports = root.optInt("communityFakeReports", 1).coerceIn(1, 100000),
                    communityFlagged = root.optBoolean("communityFlagged", false),
                    channelStatus = parseTrustStatus(root.optString("channelStatus", "SUSPICIOUS"))
                )
            }
        }.getOrNull()
    }

    @Volatile
    private var cloudOfflineUntilMs: Long = 0L

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    private fun isDeviceOnline(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun isCloudInOfflineBackoff(): Boolean {
        return System.currentTimeMillis() < cloudOfflineUntilMs
    }

    private fun markCloudTemporarilyOffline(reason: String) {
        val now = System.currentTimeMillis()
        val shouldLog = now >= cloudOfflineUntilMs
        cloudOfflineUntilMs = now + OFFLINE_BACKOFF_MS
        if (shouldLog) {
            Log.w(TAG, "Cloud registry temporarily offline; using local cache for 60s ($reason)")
        }
    }

    private fun isOfflineOrTransientError(exception: Throwable): Boolean {
        val causes = generateSequence(exception) { it.cause }
        for (cause in causes) {
            if (cause is TimeoutCancellationException) return true
            if (cause is FirebaseFirestoreException) {
                if (cause.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    cause.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    return true
                }
            }
            val msg = cause.message.orEmpty().lowercase()
            if (msg.contains("client is offline") ||
                msg.contains("unavailable") ||
                msg.contains("unable to resolve host") ||
                msg.contains("failed to connect") ||
                msg.contains("network is unreachable") ||
                msg.contains("sockettimeout") ||
                msg.contains("timed out")
            ) {
                return true
            }
        }
        return false
    }

    private fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String
    ): String {
        val causes = generateSequence(exception) { it.cause }
        val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
            ?: causes.firstOrNull { it !is CancellationException }
            ?: exception

        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        val providerInfoList = currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
                put("email", provider.email)
            }
        } ?: emptyList()

        val authInfoJson = JSONObject().apply {
            put("userId", currentUser?.uid)
            put("email", currentUser?.email)
            put("emailVerified", currentUser?.isEmailVerified)
            put("tenantId", currentUser?.tenantId)
            put("providerInfo", JSONArray(providerInfoList))
        }

        val errorInfoJson = JSONObject().apply {
            put("error", rootError.message ?: rootError.toString())
            put("operationType", operationType.value)
            put("path", path)
            put("authInfo", authInfoJson)
        }

        val jsonString = errorInfoJson.toString()
        Log.e("FirestoreError", "Firestore Error: $jsonString")
        return jsonString
    }

    fun normalizeChannelKey(channelName: String, channelId: String = ""): String {
        val cleanId = channelId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (cleanId.length in 6..64) {
            return "ch_$cleanId"
        }
        val slug = channelName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(64)
        if (slug.length >= 2) {
            return "name_$slug"
        }
        // Deterministic FNV-1a 32-bit ASCII hash matching Web for non-Latin channel names
        val raw = channelName.trim().lowercase().ifBlank { "unknown" }
        var hash: Long = 2166136261L
        for (ch in raw) {
            hash = hash xor ch.code.toLong()
            hash = (hash * 16777619L) and 0xFFFFFFFFL
        }
        return "name_h_${hash.toString(36)}"
    }

    private fun toEpochMs(value: Any?, fallback: Long = System.currentTimeMillis()): Long {
        return when (value) {
            is Timestamp -> value.toDate().time
            is Number -> value.toLong()
            else -> fallback
        }
    }

    private fun parseTrustStatus(raw: Any?): ChannelTrustStatus {
        return when (raw?.toString()?.uppercase()) {
            "TRUSTED_OFFICIAL" -> ChannelTrustStatus.TRUSTED_OFFICIAL
            "SUSPICIOUS" -> ChannelTrustStatus.SUSPICIOUS
            "FAKE_UPLOADER_CHANNEL" -> ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
            else -> ChannelTrustStatus.NEUTRAL
        }
    }

    private fun parseMovieForensicSnapshot(
        videoId: String,
        snap: DocumentSnapshot?
    ): CloudMovieForensicRecord? {
        if (snap == null || !snap.exists()) return null
        val d = snap.data ?: return null
        val verdict = if (d["verdict"]?.toString() == "VERIFIED_REAL") {
            MovieVerifyVerdict.VERIFIED_REAL
        } else {
            MovieVerifyVerdict.NON_VERIFIED_FAKE
        }
        val auditedAtMs = toEpochMs(d["auditedAt"], 0L)
        val updatedAtMs = toEpochMs(d["updatedAt"], if (auditedAtMs > 0L) auditedAtMs else System.currentTimeMillis())
        return CloudMovieForensicRecord(
            videoId = videoId,
            uploadedTitle = (d["uploadedTitle"]?.toString() ?: "").trim().take(220),
            channelName = (d["channelName"]?.toString() ?: "").trim().take(140),
            channelKey = (d["channelKey"]?.toString() ?: "").trim().take(128),
            verdict = verdict,
            confidence = (d["confidence"] as? Number)?.toInt()?.coerceIn(0, 100) ?: 75,
            suggestedRealTitle = (d["suggestedRealTitle"]?.toString() ?: "").trim().take(220),
            fakeTitleDetected = (d["fakeTitleDetected"]?.toString() ?: "").trim().take(220),
            thumbnailMatchesContent = (d["thumbnailMatchesContent"] as? Boolean) ?: false,
            thumbnailVsVideoMismatch = (d["thumbnailVsVideoMismatch"] as? Boolean) ?: false,
            reason = (d["reason"]?.toString() ?: "").trim().take(500),
            communityFakeReports = (d["communityFakeReports"] as? Number)?.toInt()?.coerceIn(0, 100000) ?: 0,
            communityFlagged = (d["communityFlagged"] as? Boolean) ?: false,
            auditedAtMs = auditedAtMs,
            updatedAtMs = updatedAtMs
        )
    }

    private fun parseChannelTrustSnapshot(
        channelName: String,
        channelId: String,
        snap: DocumentSnapshot?
    ): ChannelReputation? {
        if (snap == null || !snap.exists()) return null
        val d = snap.data ?: return null
        val auditedAt = toEpochMs(d["auditedAt"], System.currentTimeMillis())
        val status = parseTrustStatus(d["status"])
        val reason = (d["reason"]?.toString() ?: "").trim().take(500)
        val fakeCount = (d["fakeVideoCount"] as? Number)?.toInt()?.coerceIn(0, 10000) ?: 0
        val verifiedCount = (d["verifiedVideoCount"] as? Number)?.toInt()?.coerceIn(0, 10000) ?: 0
        val communityReports = (d["communityReportCount"] as? Number)?.toInt()?.coerceIn(0, 100000) ?: 0
        val label = when (status) {
            ChannelTrustStatus.TRUSTED_OFFICIAL -> "Official Studio"
            ChannelTrustStatus.FAKE_UPLOADER_CHANNEL -> "Fake Uploader Channel"
            ChannelTrustStatus.SUSPICIOUS -> "Suspicious Channel"
            ChannelTrustStatus.NEUTRAL -> "Standard Channel"
        }
        return ChannelReputation(
            channelName = (d["channelName"]?.toString() ?: channelName).trim().take(140),
            channelId = (d["channelId"]?.toString() ?: channelId).trim().take(128),
            status = status,
            label = label,
            fakeUploadCount = fakeCount,
            verifiedUploadCount = verifiedCount,
            inspectedVideoCount = fakeCount + verifiedCount,
            communityReportCount = communityReports,
            reasons = if (reason.isNotBlank()) listOf(reason) else emptyList(),
            auditedAtMs = auditedAt,
            expiresAtMs = auditedAt + CLOUD_FORENSIC_TTL_MS
        )
    }

    private suspend fun getDocumentFromCacheSilently(
        db: FirebaseFirestore,
        path: String
    ): DocumentSnapshot? {
        return try {
            db.document(path).get(Source.CACHE).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    fun isCloudForensicFresh(record: CloudMovieForensicRecord): Boolean {
        if (record.auditedAtMs <= 0L) return false
        return (System.currentTimeMillis() - record.auditedAtMs) < CLOUD_FORENSIC_TTL_MS
    }

    fun getLocalReportedVideoIds(): Set<String> {
        return runCatching {
            val raw = prefs.getString(KEY_REPORTED_MAP, null) ?: return@runCatching emptySet()
            val obj = JSONObject(raw)
            val ids = mutableSetOf<String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                if (VIDEO_ID_REGEX.matches(id)) ids.add(id)
            }
            ids
        }.getOrDefault(emptySet())
    }

    private fun saveLocalReport(
        videoId: String,
        channelKey: String,
        channelName: String,
        videoTitle: String,
        reasonCode: CommunityFakeReasonCode,
        note: String,
        syncedToCloud: Boolean
    ) {
        runCatching {
            val raw = prefs.getString(KEY_REPORTED_MAP, null)
            val obj = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            obj.put(
                videoId,
                JSONObject()
                    .put("videoId", videoId)
                    .put("channelKey", channelKey)
                    .put("channelName", channelName.take(140))
                    .put("videoTitle", videoTitle.take(220))
                    .put("reasonCode", reasonCode.name)
                    .put("note", note.take(300))
                    .put("reportedAtMs", System.currentTimeMillis())
                    .put("syncedToCloud", syncedToCloud)
            )
            // Keep storage bounded to MAX_LOCAL_REPORTS newest entries
            if (obj.length() > MAX_LOCAL_REPORTS) {
                val entries = mutableListOf<Pair<String, JSONObject>>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    obj.optJSONObject(k)?.let { entries.add(k to it) }
                }
                val trimmed = JSONObject()
                entries.sortedByDescending { it.second.optLong("reportedAtMs", 0L) }
                    .take(MAX_LOCAL_REPORTS)
                    .forEach { (k, v) -> trimmed.put(k, v) }
                prefs.edit().putString(KEY_REPORTED_MAP, trimmed.toString()).apply()
            } else {
                prefs.edit().putString(KEY_REPORTED_MAP, obj.toString()).apply()
            }
        }
    }

    suspend fun fetchCloudMovieForensic(videoId: String): CloudMovieForensicRecord? =
        withContext(Dispatchers.IO) {
            if (!VIDEO_ID_REGEX.matches(videoId)) return@withContext null
            val db = firestore
            val path = "movieForensicRegistry/$videoId"

            val firestoreRec: CloudMovieForensicRecord? = if (db == null) {
                null
            } else if (!isDeviceOnline() || isCloudInOfflineBackoff()) {
                parseMovieForensicSnapshot(videoId, getDocumentFromCacheSilently(db, path))
            } else {
                try {
                    val snap = withTimeout(CLOUD_READ_TIMEOUT_MS) {
                        db.document(path).get().await()
                    }
                    cloudOfflineUntilMs = 0L
                    parseMovieForensicSnapshot(videoId, snap)
                } catch (e: TimeoutCancellationException) {
                    markCloudTemporarilyOffline("timeout reading $path")
                    parseMovieForensicSnapshot(videoId, getDocumentFromCacheSilently(db, path))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (isOfflineOrTransientError(e)) {
                        markCloudTemporarilyOffline(e.message ?: "offline")
                        parseMovieForensicSnapshot(videoId, getDocumentFromCacheSilently(db, path))
                    } else {
                        handleFirestoreError(e, OperationType.GET, path)
                        null
                    }
                }
            }

            val relayMovie = fetchRelayForensicStatus(videoId = videoId).first
            if (firestoreRec == null) return@withContext relayMovie
            if (relayMovie == null) return@withContext firestoreRec
            val mergedReports = maxOf(firestoreRec.communityFakeReports, relayMovie.communityFakeReports)
            val mergedFlagged = firestoreRec.communityFlagged || relayMovie.communityFlagged || mergedReports >= 3
            firestoreRec.copy(
                verdict = if (mergedFlagged) MovieVerifyVerdict.NON_VERIFIED_FAKE else firestoreRec.verdict,
                communityFakeReports = mergedReports,
                communityFlagged = mergedFlagged,
                updatedAtMs = maxOf(firestoreRec.updatedAtMs, relayMovie.updatedAtMs)
            )
        }

    suspend fun fetchCloudChannelTrust(channelName: String, channelId: String = ""): ChannelReputation? =
        withContext(Dispatchers.IO) {
            val channelKey = normalizeChannelKey(channelName, channelId)
            if (!SAFE_ID_REGEX.matches(channelKey)) return@withContext null
            val db = firestore
            val path = "channelTrustRegistry/$channelKey"

            val firestoreCh: ChannelReputation? = if (db == null) {
                null
            } else if (!isDeviceOnline() || isCloudInOfflineBackoff()) {
                parseChannelTrustSnapshot(channelName, channelId, getDocumentFromCacheSilently(db, path))
            } else {
                try {
                    val snap = withTimeout(CLOUD_READ_TIMEOUT_MS) {
                        db.document(path).get().await()
                    }
                    cloudOfflineUntilMs = 0L
                    parseChannelTrustSnapshot(channelName, channelId, snap)
                } catch (e: TimeoutCancellationException) {
                    markCloudTemporarilyOffline("timeout reading $path")
                    parseChannelTrustSnapshot(channelName, channelId, getDocumentFromCacheSilently(db, path))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (isOfflineOrTransientError(e)) {
                        markCloudTemporarilyOffline(e.message ?: "offline")
                        parseChannelTrustSnapshot(channelName, channelId, getDocumentFromCacheSilently(db, path))
                    } else {
                        handleFirestoreError(e, OperationType.GET, path)
                        null
                    }
                }
            }

            val relayCh = fetchRelayForensicStatus(channelName = channelName, channelId = channelId).second
            if (firestoreCh == null) return@withContext relayCh
            if (relayCh == null) return@withContext firestoreCh
            val mergedReports = maxOf(firestoreCh.communityReportCount, relayCh.communityReportCount)
            val mergedStatus = when {
                firestoreCh.status == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL ||
                    relayCh.status == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL ||
                    mergedReports >= 3 -> ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
                firestoreCh.status == ChannelTrustStatus.SUSPICIOUS ||
                    relayCh.status == ChannelTrustStatus.SUSPICIOUS -> ChannelTrustStatus.SUSPICIOUS
                else -> firestoreCh.status
            }
            firestoreCh.copy(status = mergedStatus, communityReportCount = mergedReports)
        }

    suspend fun publishCloudMovieForensic(
        state: MovieVerificationState,
        channelName: String,
        channelId: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (!VIDEO_ID_REGEX.matches(state.videoId)) return@withContext false
        if (state.verdict != MovieVerifyVerdict.VERIFIED_REAL &&
            state.verdict != MovieVerifyVerdict.NON_VERIFIED_FAKE
        ) return@withContext false
        if (!isDeviceOnline() || isCloudInOfflineBackoff()) return@withContext false

        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
            ?: return@withContext false
        val db = firestore ?: return@withContext false
        val path = "movieForensicRegistry/${state.videoId}"
        val channelKey = normalizeChannelKey(channelName, channelId.ifBlank { state.channelId })
        val uploadedTitle = state.uploadedTitle.trim().ifBlank { "Untitled Video" }.take(220)
        val safeChannel = channelName.trim().ifBlank { "Unknown Channel" }.take(140)
        val reason = state.thumbnailMatchSummary.ifBlank {
            state.webCrossCheckSummary.ifBlank { state.commentSummary }
        }.trim().take(500)

        try {
            withTimeout(CLOUD_WRITE_TIMEOUT_MS) {
                val ref = db.document(path)
                val existing = ref.get().await()
                if (!existing.exists()) {
                    val payload = mapOf(
                        "videoId" to state.videoId,
                        "uploadedTitle" to uploadedTitle,
                        "channelName" to safeChannel,
                        "channelKey" to channelKey,
                        "verdict" to state.verdict.name,
                        "confidence" to state.confidencePercent.coerceIn(0, 100),
                        "suggestedRealTitle" to state.detectedRealTitle.trim().take(220),
                        "fakeTitleDetected" to if (state.fakeTitleDetected) uploadedTitle else "",
                        "thumbnailMatchesContent" to (state.verdict == MovieVerifyVerdict.VERIFIED_REAL && !state.thumbnailVsVideoMismatch),
                        "thumbnailVsVideoMismatch" to state.thumbnailVsVideoMismatch,
                        "reason" to reason,
                        "communityFakeReports" to 0,
                        "communityFlagged" to false,
                        "submittedByUid" to uid,
                        "auditedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    ref.set(payload).await()
                } else {
                    val updates = mapOf(
                        "uploadedTitle" to uploadedTitle,
                        "channelName" to safeChannel,
                        "channelKey" to channelKey,
                        "verdict" to state.verdict.name,
                        "confidence" to state.confidencePercent.coerceIn(0, 100),
                        "suggestedRealTitle" to state.detectedRealTitle.trim().take(220),
                        "fakeTitleDetected" to if (state.fakeTitleDetected) uploadedTitle else "",
                        "thumbnailMatchesContent" to (state.verdict == MovieVerifyVerdict.VERIFIED_REAL && !state.thumbnailVsVideoMismatch),
                        "thumbnailVsVideoMismatch" to state.thumbnailVsVideoMismatch,
                        "reason" to reason,
                        "submittedByUid" to uid,
                        "auditedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    ref.update(updates).await()
                }
            }
            cloudOfflineUntilMs = 0L
            true
        } catch (e: TimeoutCancellationException) {
            markCloudTemporarilyOffline("timeout writing $path")
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (isOfflineOrTransientError(e)) {
                markCloudTemporarilyOffline(e.message ?: "offline")
            } else {
                handleFirestoreError(e, OperationType.WRITE, path)
            }
            false
        }
    }

    suspend fun publishCloudChannelTrust(rep: ChannelReputation): Boolean =
        withContext(Dispatchers.IO) {
            val channelKey = normalizeChannelKey(rep.channelName, rep.channelId)
            if (!SAFE_ID_REGEX.matches(channelKey)) return@withContext false
            if (!isDeviceOnline() || isCloudInOfflineBackoff()) return@withContext false
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
                ?: return@withContext false
            val db = firestore ?: return@withContext false
            val path = "channelTrustRegistry/$channelKey"
            val safeName = rep.channelName.trim().ifBlank { "Unknown Channel" }.take(140)
            val safeChannelId = rep.channelId.trim().take(128)
            val safeReason = rep.reasons.firstOrNull()?.trim()?.take(500)
                ?: "Forensic channel trust audit"

            try {
                withTimeout(CLOUD_WRITE_TIMEOUT_MS) {
                    val ref = db.document(path)
                    val existing = ref.get().await()
                    if (!existing.exists()) {
                        val payload = mutableMapOf<String, Any>(
                            "channelKey" to channelKey,
                            "channelName" to safeName,
                            "status" to rep.status.name,
                            "fakeVideoCount" to rep.fakeUploadCount.coerceIn(0, 10000),
                            "verifiedVideoCount" to rep.verifiedUploadCount.coerceIn(0, 10000),
                            "communityReportCount" to rep.communityReportCount.coerceIn(0, 100000),
                            "reason" to safeReason,
                            "updatedByUid" to uid,
                            "auditedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (safeChannelId.isNotBlank()) payload["channelId"] = safeChannelId
                        ref.set(payload).await()
                    } else {
                        val prev = existing.data ?: emptyMap()
                        val prevFake = (prev["fakeVideoCount"] as? Number)?.toInt()?.coerceIn(0, 10000) ?: 0
                        val prevVerified = (prev["verifiedVideoCount"] as? Number)?.toInt()?.coerceIn(0, 10000) ?: 0
                        val updates = mutableMapOf<String, Any>(
                            "channelName" to safeName,
                            "status" to rep.status.name,
                            "fakeVideoCount" to maxOf(prevFake, rep.fakeUploadCount.coerceIn(0, 10000)),
                            "verifiedVideoCount" to maxOf(prevVerified, rep.verifiedUploadCount.coerceIn(0, 10000)),
                            "reason" to safeReason,
                            "updatedByUid" to uid,
                            "auditedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (safeChannelId.isNotBlank()) updates["channelId"] = safeChannelId
                        ref.update(updates).await()
                    }
                }
                cloudOfflineUntilMs = 0L
                true
            } catch (e: TimeoutCancellationException) {
                markCloudTemporarilyOffline("timeout writing $path")
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (isOfflineOrTransientError(e)) {
                    markCloudTemporarilyOffline(e.message ?: "offline")
                } else {
                    handleFirestoreError(e, OperationType.WRITE, path)
                }
                false
            }
        }

    suspend fun submitCommunityFakeReport(
        videoId: String,
        videoTitle: String,
        channelName: String,
        channelId: String = "",
        reasonCode: CommunityFakeReasonCode,
        note: String = ""
    ): CommunityReportSubmissionResult = withContext(Dispatchers.IO) {
        if (!VIDEO_ID_REGEX.matches(videoId)) {
            return@withContext CommunityReportSubmissionResult(
                ok = false,
                error = "Invalid video ID."
            )
        }

        val channelKey = normalizeChannelKey(channelName, channelId)
        val safeTitle = videoTitle.trim().ifBlank { "Untitled Video" }.take(220)
        val safeChannel = channelName.trim().ifBlank { "Unknown Channel" }.take(140)
        val safeNote = note.trim().take(300)

        if (videoId in getLocalReportedVideoIds()) {
            val cloudMovie = fetchCloudMovieForensic(videoId)
            val prevCount = maxOf(1, cloudMovie?.communityFakeReports ?: 1)
            val prevFlagged = (cloudMovie?.communityFlagged == true) || prevCount >= 3
            return@withContext CommunityReportSubmissionResult(
                ok = true,
                alreadyReported = true,
                syncedToCloud = false,
                communityFakeReports = prevCount,
                communityFlagged = prevFlagged
            )
        }

        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        val db = firestore

        // Zero-sign-in or offline viewer flow: submit via rate-limited global relay API so
        // non-logged-in viewers contribute to the 3+ verified-fake badge globally (zero login prompt).
        if (uid == null || db == null || !isDeviceOnline() || isCloudInOfflineBackoff()) {
            val relayResult = submitRelayFakeReport(
                videoId = videoId,
                videoTitle = safeTitle,
                channelName = safeChannel,
                channelId = channelId.trim().take(128),
                reasonCode = reasonCode,
                note = safeNote
            )
            if (relayResult != null) {
                if (relayResult.ok) {
                    saveLocalReport(
                        videoId,
                        channelKey,
                        safeChannel,
                        safeTitle,
                        reasonCode,
                        safeNote,
                        syncedToCloud = relayResult.syncedToCloud
                    )
                }
                return@withContext relayResult
            }

            val cloudMovie = fetchCloudMovieForensic(videoId)
            val cloudChannel = fetchCloudChannelTrust(channelName, channelId)
            val nextReports = (cloudMovie?.communityFakeReports ?: 0) + 1
            val nextFlagged = nextReports >= 3 || (cloudMovie?.communityFlagged == true)
            val nextChReports = (cloudChannel?.communityReportCount ?: 0) + 1
            val prevStatus = cloudChannel?.status ?: ChannelTrustStatus.NEUTRAL
            val nextChannelStatus = when {
                prevStatus == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL || nextChReports >= 3 ->
                    ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
                prevStatus == ChannelTrustStatus.TRUSTED_OFFICIAL && nextChReports < 3 ->
                    ChannelTrustStatus.TRUSTED_OFFICIAL
                else -> ChannelTrustStatus.SUSPICIOUS
            }

            saveLocalReport(videoId, channelKey, safeChannel, safeTitle, reasonCode, safeNote, syncedToCloud = false)
            return@withContext CommunityReportSubmissionResult(
                ok = true,
                syncedToCloud = false,
                communityFakeReports = nextReports,
                communityFlagged = nextFlagged,
                channelStatus = nextChannelStatus
            )
        }

        // Silent background Firestore WriteBatch when an authenticated session already exists
        val reportPath = "communityFakeReports/${videoId}_$uid"
        val moviePath = "movieForensicRegistry/$videoId"
        val channelPath = "channelTrustRegistry/$channelKey"

        try {
            val result = withTimeout(CLOUD_WRITE_TIMEOUT_MS) {
                val reportRef = db.document(reportPath)
                val existingReport = reportRef.get().await()
                if (existingReport.exists()) {
                    val movieSnap = db.document(moviePath).get().await()
                    val prevCount = (movieSnap.getLong("communityFakeReports")?.toInt() ?: 1).coerceIn(1, 100000)
                    val prevFlagged = (movieSnap.getBoolean("communityFlagged") == true) || prevCount >= 3
                    saveLocalReport(videoId, channelKey, safeChannel, safeTitle, reasonCode, safeNote, syncedToCloud = true)
                    return@withTimeout CommunityReportSubmissionResult(
                        ok = true,
                        alreadyReported = true,
                        syncedToCloud = true,
                        communityFakeReports = prevCount,
                        communityFlagged = prevFlagged
                    )
                }

                val movieRef = db.document(moviePath)
                val channelRef = db.document(channelPath)
                val movieSnap = movieRef.get().await()
                val channelSnap = channelRef.get().await()

                val batch = db.batch()
                val reportDoc = mutableMapOf<String, Any>(
                    "videoId" to videoId,
                    "channelKey" to channelKey,
                    "channelName" to safeChannel,
                    "videoTitle" to safeTitle,
                    "reporterUid" to uid,
                    "reasonCode" to reasonCode.name,
                    "platform" to "android",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                if (safeNote.isNotBlank()) reportDoc["note"] = safeNote
                batch.set(reportRef, reportDoc)

                val reasonHuman = reasonCode.name.lowercase().replace('_', ' ')
                var nextReports = 1
                var nextFlagged = false
                if (movieSnap.exists()) {
                    val prevCount = (movieSnap.getLong("communityFakeReports")?.toInt() ?: 0).coerceIn(0, 100000)
                    nextReports = prevCount + 1
                    nextFlagged = nextReports >= 3 || (movieSnap.getBoolean("communityFlagged") == true)
                    batch.update(
                        movieRef,
                        mapOf(
                            "communityFakeReports" to nextReports,
                            "communityFlagged" to nextFlagged,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        movieRef,
                        mapOf(
                            "videoId" to videoId,
                            "uploadedTitle" to safeTitle,
                            "channelName" to safeChannel,
                            "channelKey" to channelKey,
                            "verdict" to MovieVerifyVerdict.NON_VERIFIED_FAKE.name,
                            "confidence" to 70,
                            "suggestedRealTitle" to "",
                            "fakeTitleDetected" to safeTitle,
                            "thumbnailMatchesContent" to false,
                            "thumbnailVsVideoMismatch" to (
                                reasonCode == CommunityFakeReasonCode.HERO_THUMBNAIL_MISMATCH ||
                                    reasonCode == CommunityFakeReasonCode.DIFFERENT_MOVIE_INSIDE
                                ),
                            "reason" to "Community reported ($reasonHuman). Pending forensic re-check.",
                            "communityFakeReports" to 1,
                            "communityFlagged" to false,
                            "submittedByUid" to uid,
                            "auditedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                var nextChannelStatus = ChannelTrustStatus.SUSPICIOUS
                if (channelSnap.exists()) {
                    val prevChReports = (channelSnap.getLong("communityReportCount")?.toInt() ?: 0).coerceIn(0, 100000)
                    val nextChReports = prevChReports + 1
                    val prevStatus = parseTrustStatus(channelSnap.getString("status"))
                    nextChannelStatus = when {
                        prevStatus == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL || nextChReports >= 3 ->
                            ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
                        prevStatus == ChannelTrustStatus.TRUSTED_OFFICIAL && nextChReports < 3 ->
                            ChannelTrustStatus.TRUSTED_OFFICIAL
                        else -> ChannelTrustStatus.SUSPICIOUS
                    }
                    batch.update(
                        channelRef,
                        mapOf(
                            "communityReportCount" to nextChReports,
                            "status" to nextChannelStatus.name,
                            "reason" to "Community fake reports: $nextChReports ($reasonHuman).",
                            "updatedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val chPayload = mutableMapOf<String, Any>(
                        "channelKey" to channelKey,
                        "channelName" to safeChannel,
                        "status" to ChannelTrustStatus.SUSPICIOUS.name,
                        "fakeVideoCount" to 0,
                        "verifiedVideoCount" to 0,
                        "communityReportCount" to 1,
                        "reason" to "1 community report ($reasonHuman).",
                        "updatedByUid" to uid,
                        "auditedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val cleanChId = channelId.trim().take(128)
                    if (cleanChId.isNotBlank()) chPayload["channelId"] = cleanChId
                    batch.set(channelRef, chPayload)
                }

                batch.commit().await()
                saveLocalReport(videoId, channelKey, safeChannel, safeTitle, reasonCode, safeNote, syncedToCloud = true)
                CommunityReportSubmissionResult(
                    ok = true,
                    syncedToCloud = true,
                    communityFakeReports = nextReports,
                    communityFlagged = nextFlagged,
                    channelStatus = nextChannelStatus
                )
            }
            cloudOfflineUntilMs = 0L
            result
        } catch (e: TimeoutCancellationException) {
            markCloudTemporarilyOffline("timeout writing $reportPath")
            saveLocalReport(videoId, channelKey, safeChannel, safeTitle, reasonCode, safeNote, syncedToCloud = false)
            CommunityReportSubmissionResult(
                ok = true,
                syncedToCloud = false,
                communityFakeReports = 1,
                communityFlagged = false,
                channelStatus = ChannelTrustStatus.SUSPICIOUS
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (isOfflineOrTransientError(e)) {
                markCloudTemporarilyOffline(e.message ?: "offline")
            } else {
                handleFirestoreError(e, OperationType.WRITE, reportPath)
            }
            // Graceful local fallback so viewer report never fails
            saveLocalReport(videoId, channelKey, safeChannel, safeTitle, reasonCode, safeNote, syncedToCloud = false)
            CommunityReportSubmissionResult(
                ok = true,
                syncedToCloud = false,
                communityFakeReports = 1,
                communityFlagged = false,
                channelStatus = ChannelTrustStatus.SUSPICIOUS
            )
        }
    }
}
