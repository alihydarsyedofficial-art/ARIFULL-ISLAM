package com.example.firebase

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.AppUpdateService
import com.example.security.AppLogoManager
import com.example.security.AppLogoPreset
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit

@Keep
@IgnoreExtraProperties
data class AppFeatureFlags(
    val apkDownloadInDrawer: Boolean = true,
    val search: Boolean = true,
    val zones: Boolean = true,
    val mp4Mode: Boolean = true,
    val mp3Mode: Boolean = true,
    val backgroundAudio: Boolean = true,
    val downloads: Boolean = true,
    val aiAssistant: Boolean = true,
    val autoDub: Boolean = true,
    val sponsorSkip: Boolean = false,
    val faceBlur: Boolean = true,
    val playlists: Boolean = true,
    val queue: Boolean = true,
    val offlineLibrary: Boolean = true,
    val updateChecker: Boolean = true
) {
    fun toFirestoreMap(): Map<String, Boolean> = mapOf(
        "apkDownloadInDrawer" to apkDownloadInDrawer,
        "search" to search,
        "zones" to zones,
        "mp4Mode" to mp4Mode,
        "mp3Mode" to mp3Mode,
        "backgroundAudio" to backgroundAudio,
        "downloads" to downloads,
        "aiAssistant" to aiAssistant,
        "autoDub" to autoDub,
        "sponsorSkip" to sponsorSkip,
        "faceBlur" to faceBlur,
        "playlists" to playlists,
        "queue" to queue,
        "offlineLibrary" to offlineLibrary,
        "updateChecker" to updateChecker
    )

    companion object {
        fun fromMap(map: Map<*, *>?): AppFeatureFlags {
            if (map == null) return AppFeatureFlags()
            fun flag(key: String): Boolean = (map[key] as? Boolean) ?: true
            return AppFeatureFlags(
                apkDownloadInDrawer = flag("apkDownloadInDrawer"),
                search = flag("search"),
                zones = flag("zones"),
                mp4Mode = flag("mp4Mode"),
                mp3Mode = flag("mp3Mode"),
                backgroundAudio = flag("backgroundAudio"),
                downloads = flag("downloads"),
                aiAssistant = flag("aiAssistant"),
                autoDub = flag("autoDub"),
                sponsorSkip = flag("sponsorSkip"),
                faceBlur = flag("faceBlur"),
                playlists = flag("playlists"),
                queue = flag("queue"),
                offlineLibrary = flag("offlineLibrary"),
                updateChecker = flag("updateChecker")
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PlatformControlConfig(
    val enabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val mp3Enabled: Boolean = true,
    val aiEnabled: Boolean = true,
    val bannerMessage: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "downloadsEnabled" to downloadsEnabled,
        "mp3Enabled" to mp3Enabled,
        "aiEnabled" to aiEnabled,
        "bannerMessage" to bannerMessage.trim().take(200)
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("downloadsEnabled", downloadsEnabled)
        put("mp3Enabled", mp3Enabled)
        put("aiEnabled", aiEnabled)
        put("bannerMessage", bannerMessage.trim().take(200))
    }

    companion object {
        fun fromMap(map: Map<*, *>?): PlatformControlConfig {
            if (map == null) return PlatformControlConfig()
            return PlatformControlConfig(
                enabled = (map["enabled"] as? Boolean) ?: true,
                downloadsEnabled = (map["downloadsEnabled"] as? Boolean) ?: true,
                mp3Enabled = (map["mp3Enabled"] as? Boolean) ?: true,
                aiEnabled = (map["aiEnabled"] as? Boolean) ?: true,
                bannerMessage = (map["bannerMessage"] as? String).orEmpty().trim().take(200)
            )
        }

        fun fromJson(obj: JSONObject?): PlatformControlConfig {
            if (obj == null) return PlatformControlConfig()
            return PlatformControlConfig(
                enabled = obj.optBoolean("enabled", true),
                downloadsEnabled = obj.optBoolean("downloadsEnabled", true),
                mp3Enabled = obj.optBoolean("mp3Enabled", true),
                aiEnabled = obj.optBoolean("aiEnabled", true),
                bannerMessage = obj.optString("bannerMessage", "").trim().take(200)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PlatformControls(
    val web: PlatformControlConfig = PlatformControlConfig(),
    val androidApk: PlatformControlConfig = PlatformControlConfig(),
    val windowsExe: PlatformControlConfig = PlatformControlConfig()
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "web" to web.toFirestoreMap(),
        "androidApk" to androidApk.toFirestoreMap(),
        "windowsExe" to windowsExe.toFirestoreMap()
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("web", web.toJson())
        put("androidApk", androidApk.toJson())
        put("windowsExe", windowsExe.toJson())
    }

    companion object {
        fun fromMap(map: Map<*, *>?): PlatformControls {
            if (map == null) return PlatformControls()
            return PlatformControls(
                web = PlatformControlConfig.fromMap(map["web"] as? Map<*, *>),
                androidApk = PlatformControlConfig.fromMap(map["androidApk"] as? Map<*, *>),
                windowsExe = PlatformControlConfig.fromMap(map["windowsExe"] as? Map<*, *>)
            )
        }

        fun fromJson(obj: JSONObject?): PlatformControls {
            if (obj == null) return PlatformControls()
            return PlatformControls(
                web = PlatformControlConfig.fromJson(obj.optJSONObject("web")),
                androidApk = PlatformControlConfig.fromJson(obj.optJSONObject("androidApk")),
                windowsExe = PlatformControlConfig.fromJson(obj.optJSONObject("windowsExe"))
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminConfigBackupSnapshot(
    val id: String = "",
    val label: String = "",
    val createdByUid: String = "",
    val createdByEmail: String = "",
    val platform: String = "android",
    val schemaVersion: Int = 2,
    val configJson: String = "",
    val createdAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class AppControllerConfig(
    val adminUid: String = "",
    val adminEmail: String = "",
    val allowedAdminEmails: List<String> = emptyList(),
    val logoChangeLocked: Boolean = true,
    val activeLogoId: String = AppLogoPreset.DEFAULT.id,
    val appDisplayName: String = DEFAULT_APP_NAME,
    val welcomeMessage: String = DEFAULT_WELCOME_MESSAGE,
    val showWelcomeBanner: Boolean = true,
    val promoTeamName: String = DEFAULT_PROMO_TEAM,
    val apkDownloadUrl: String = AppUpdateService.DEFAULT_APK_URL,
    val exeDownloadUrl: String = AppUpdateService.DEFAULT_EXE_URL,
    val latestVersionLabel: String = "v2.5.0",
    val showCustomAnnouncement: Boolean = false,
    val customAnnouncementTitle: String = "",
    val customAnnouncementBody: String = "",
    val customAnnouncementUrl: String = "",
    val customLogoUrl: String = "",
    val accentColorHex: String = "",
    val defaultPlaybackMode: String = "MP4",
    val defaultZoneId: String = "explore",
    val minSupportedVersion: String = "",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val antiTamperStrict: Boolean = false,
    val cloudflareWorkerUrl: String = com.example.BuildConfig.CLOUDFLARE_WORKER_URL.trim(),
    val cloudflareEnabled: Boolean = com.example.BuildConfig.CLOUDFLARE_WORKER_URL.trim().startsWith("https://"),
    val cloudflareBackupWorkerUrls: List<String> = emptyList(),
    val customAiTrainingNotes: String = "",
    val dailyAiChatLimit: Int = 5,
    val supportEmail: String = "",
    val supportWhatsapp: String = "",
    val supportPhone: String = "",
    val features: AppFeatureFlags = AppFeatureFlags(),
    val platformControls: PlatformControls = PlatformControls(),
    val isSyncedFromFirebase: Boolean = false
) {
    companion object {
        const val DEFAULT_APP_NAME = "TRICK A4IF TUBE"
        const val DEFAULT_WELCOME_MESSAGE =
            "Welcome to TRICK A4IF TUBE! Enjoy ad-shielded HD streaming, MP3 background audio & offline MP4/MP3 — developed by TRICK A4IF."
        const val DEFAULT_PROMO_TEAM = "TRICK A4IF"
    }
}

@Keep
@IgnoreExtraProperties
data class AdminLoginAttemptRecord(
    val id: String = "",
    val uid: String = "",
    val email: String = "",
    val ipAddress: String = "unknown",
    val ipHash: String = "",
    val deviceFingerprint: String = "",
    val deviceId: String = "",
    val deviceHash: String = "",
    val deviceInfo: String = "",
    val platform: String = "android",
    val status: String = "DENIED_UNAUTHORIZED",
    val reason: String = "",
    val attemptedAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class BannedClientRecord(
    val banKey: String = "",
    val banType: String = "IP",
    val targetValue: String = "",
    val active: Boolean = true,
    val reason: String = "",
    val email: String = "",
    val deviceInfo: String = "",
    val bannedByUid: String = "",
    val createdAtMs: Long = 0L
)

data class ClientBanStatus(
    val isBanned: Boolean = false,
    val wasUnblockedByAdmin: Boolean = false,
    val banKey: String = "",
    val banType: String = "",
    val targetValue: String = "",
    val reason: String = "",
    val ipAddress: String = "unknown",
    val deviceId: String = ""
)

enum class AdminSessionVerifyState {
    VERIFIED,
    DENIED,
    TRANSIENT_ERROR
}

class AdminControllerRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("tricka4if_admin_ctrl_cache", Context.MODE_PRIVATE)

    @Volatile
    private var serverVerifiedAdminUid: String? =
        prefs.getString(PREF_VERIFIED_ADMIN_UID, null)?.trim()?.takeIf { it.isNotBlank() }

    private fun persistVerifiedAdmin(uid: String?, email: String?) {
        serverVerifiedAdminUid = uid?.trim()?.takeIf { it.isNotBlank() }
        prefs.edit().apply {
            if (serverVerifiedAdminUid != null) {
                putString(PREF_VERIFIED_ADMIN_UID, serverVerifiedAdminUid)
                putString(PREF_VERIFIED_ADMIN_EMAIL, email.orEmpty().trim().lowercase())
            } else {
                remove(PREF_VERIFIED_ADMIN_UID)
                remove(PREF_VERIFIED_ADMIN_EMAIL)
            }
        }.apply()
    }

    private val ipHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    private val auth: FirebaseAuth? by lazy {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(PREF_CLIENT_DEVICE_ID, null)?.trim().orEmpty()
        if (existing.length in 8..80) return existing
        val created = "and_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        prefs.edit().putString(PREF_CLIENT_DEVICE_ID, created).apply()
        return created
    }

    fun getDeviceInfo(): String {
        val brand = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val release = Build.VERSION.RELEASE.orEmpty().trim()
        return "$brand $model (Android $release)".trim().take(200)
    }

    fun getDeviceFingerprint(): String {
        val deviceId = getOrCreateDeviceId()
        val rawTraits = listOf(
            deviceId,
            Build.MANUFACTURER.orEmpty(),
            Build.MODEL.orEmpty(),
            Build.DEVICE.orEmpty(),
            Build.HARDWARE.orEmpty(),
            Build.VERSION.SDK_INT.toString(),
            java.util.Locale.getDefault().toLanguageTag()
        ).joinToString("|")
        return "$deviceId:${sha256Hex(rawTraits).take(16)}".take(128)
    }

    suspend fun fetchPublicIpAddress(): String = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "https://api64.ipify.org?format=json",
            "https://api.ipify.org?format=json"
        )
        for (url in endpoints) {
            val ip = runCatching {
                val req = Request.Builder().url(url).get().build()
                ipHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    JSONObject(body).optString("ip").trim().takeIf { it.isNotBlank() && it.length <= 64 }
                }
            }.getOrNull()
            if (!ip.isNullOrBlank()) return@withContext ip
        }
        "unknown"
    }

    fun isAuthorizedMasterAdmin(config: AppControllerConfig? = null): Boolean {
        val user = auth?.currentUser ?: return false
        if (!user.isEmailVerified) return false
        if (config != null && config.isSyncedFromFirebase && config.adminUid.isNotBlank()) {
            if (config.adminUid != user.uid) return false
        }
        return serverVerifiedAdminUid == user.uid
    }

    fun hasCachedVerifiedSession(config: AppControllerConfig? = null): Boolean {
        return isAuthorizedMasterAdmin(config)
    }

    fun currentAdminEmail(): String? = auth?.currentUser?.email

    fun currentAdminUid(config: AppControllerConfig? = null): String? =
        if (isAuthorizedMasterAdmin(config)) auth?.currentUser?.uid else null

    /**
     * Tri-state server verification against Firestore Security Rules (`isMasterAdmin()`).
     * Zero hardcoded admin email exists in the APK; the Firestore server decides authorization.
     * Returns [AdminSessionVerifyState.TRANSIENT_ERROR] on timeouts/offline so a verified Admin
     * is NEVER auto-logged out due to weak mobile networks. Only explicit denials clear the session.
     */
    suspend fun verifySessionWithFirebaseState(forceTokenRefresh: Boolean = false): AdminSessionVerifyState {
        val user = auth?.currentUser ?: run {
            persistVerifiedAdmin(null, null)
            return AdminSessionVerifyState.DENIED
        }
        val email = user.email?.trim()?.lowercase().orEmpty()
        if (!user.isEmailVerified || email.isBlank()) {
            persistVerifiedAdmin(null, null)
            return AdminSessionVerifyState.DENIED
        }
        val db = firestore ?: return AdminSessionVerifyState.TRANSIENT_ERROR

        return try {
            val tokenResult = kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                runCatching { user.getIdToken(forceTokenRefresh).await() }
            }
            if (tokenResult?.isFailure == true) {
                val msg = tokenResult.exceptionOrNull()?.message.orEmpty().lowercase()
                if (msg.contains("user-disabled") || msg.contains("user-token-expired") || msg.contains("invalid-user-token")) {
                    persistVerifiedAdmin(null, null)
                    return AdminSessionVerifyState.DENIED
                }
            }

            val rulesResult = kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                runCatching {
                    db.collection("AdminAuthLog")
                        .limit(1)
                        .get()
                        .await()
                }
            } ?: return AdminSessionVerifyState.TRANSIENT_ERROR

            if (rulesResult.isSuccess) {
                persistVerifiedAdmin(user.uid, email)
                return AdminSessionVerifyState.VERIFIED
            }

            val err = rulesResult.exceptionOrNull()
            if (err is FirebaseFirestoreException) {
                when (err.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    FirebaseFirestoreException.Code.UNAUTHENTICATED -> {
                        // Retry once with a fresh token before treating as a real revocation
                        if (!forceTokenRefresh) {
                            return verifySessionWithFirebaseState(forceTokenRefresh = true)
                        }
                        persistVerifiedAdmin(null, null)
                        return AdminSessionVerifyState.DENIED
                    }
                    else -> return AdminSessionVerifyState.TRANSIENT_ERROR
                }
            }
            AdminSessionVerifyState.TRANSIENT_ERROR
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AdminSessionVerifyState.TRANSIENT_ERROR
        }
    }

    suspend fun verifyCurrentSessionWithFirebase(): Boolean {
        val state = verifySessionWithFirebaseState(forceTokenRefresh = false)
        return when (state) {
            AdminSessionVerifyState.VERIFIED -> true
            AdminSessionVerifyState.DENIED -> false
            AdminSessionVerifyState.TRANSIENT_ERROR -> hasCachedVerifiedSession()
        }
    }

    /**
     * Fetches the live Cloudflare Worker URL from Firestore `app_config/endpoints`
     * and caches it in [com.example.config.EndpointsConfig]. Returns the synced URL or empty string.
     */
    suspend fun syncEndpointsFromFirestore(): String {
        val db = firestore ?: return com.example.config.EndpointsConfig.getActiveWorkerUrl(context)
        return com.example.config.EndpointsConfig.syncFromFirestore(context, db)
    }

    suspend fun checkCurrentClientBan(): ClientBanStatus {
        val deviceId = getOrCreateDeviceId()
        val deviceFingerprint = getDeviceFingerprint()
        val ipAddress = fetchPublicIpAddress()
        val db = firestore ?: return ClientBanStatus(ipAddress = ipAddress, deviceId = deviceId)

        var wasUnblocked = false
        for (candidateDevice in listOf(deviceId, deviceFingerprint).distinct().filter { it.isNotBlank() }) {
            val devKey = computeBanKey("DEVICE", candidateDevice)
            val devBan = runCatching {
                db.collection("banList").document(devKey).get().await()
            }.getOrNull()?.takeIf { it.exists() } ?: runCatching {
                db.collection("bannedClients").document(devKey).get().await()
            }.getOrNull()
            if (devBan != null && devBan.exists()) {
                if (devBan.getBoolean("active") == true) {
                    return ClientBanStatus(
                        isBanned = true,
                        banKey = devKey,
                        banType = "DEVICE",
                        targetValue = devBan.getString("targetValue").orEmpty().ifBlank { candidateDevice },
                        reason = devBan.getString("reason").orEmpty().ifBlank { "This device has been restricted by Admin." },
                        ipAddress = ipAddress,
                        deviceId = deviceId
                    )
                } else if (devBan.getBoolean("active") == false) {
                    wasUnblocked = true
                }
            }
        }

        if (ipAddress != "unknown") {
            val ipKey = computeBanKey("IP", ipAddress)
            val ipBan = runCatching {
                db.collection("banList").document(ipKey).get().await()
            }.getOrNull()?.takeIf { it.exists() } ?: runCatching {
                db.collection("bannedClients").document(ipKey).get().await()
            }.getOrNull()
            if (ipBan != null && ipBan.exists()) {
                if (ipBan.getBoolean("active") == true) {
                    return ClientBanStatus(
                        isBanned = true,
                        banKey = ipKey,
                        banType = "IP",
                        targetValue = ipBan.getString("targetValue").orEmpty().ifBlank { ipAddress },
                        reason = ipBan.getString("reason").orEmpty().ifBlank { "Your IP address has been restricted by Admin." },
                        ipAddress = ipAddress,
                        deviceId = deviceId
                    )
                } else if (ipBan.getBoolean("active") == false) {
                    wasUnblocked = true
                }
            }
        }

        return ClientBanStatus(
            isBanned = false,
            wasUnblockedByAdmin = wasUnblocked,
            ipAddress = ipAddress,
            deviceId = deviceId
        )
    }

    /**
     * Real-time Firestore listener on this device's and IP's deterministic ban keys.
     * The instant Master Admin bans a suspicious device/IP, running clients receive the
     * event immediately without waiting for app restart.
     */
    fun observeCurrentClientBan(knownIpAddress: String = ""): Flow<ClientBanStatus> = callbackFlow {
        val db = firestore
        val deviceId = getOrCreateDeviceId()
        val deviceFingerprint = getDeviceFingerprint()
        if (db == null) {
            awaitClose { }
            return@callbackFlow
        }

        val registrations = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
        val candidates = mutableListOf<Triple<String, String, String>>()
        listOf(deviceId, deviceFingerprint).distinct().filter { it.isNotBlank() }.forEach { target ->
            candidates.add(Triple("DEVICE", computeBanKey("DEVICE", target), target))
        }
        val cleanIp = knownIpAddress.trim()
        if (cleanIp.isNotBlank() && !cleanIp.equals("unknown", ignoreCase = true)) {
            candidates.add(Triple("IP", computeBanKey("IP", cleanIp), cleanIp))
        }

        val activeBans = mutableMapOf<String, ClientBanStatus>()
        fun emitState() {
            val hit = activeBans.values.firstOrNull { it.isBanned }
            if (hit != null) {
                trySend(hit)
            }
        }

        for ((banType, banKey, targetVal) in candidates) {
            val reg = runCatching {
                db.collection("banList")
                    .document(banKey)
                    .addSnapshotListener { snap, error ->
                        if (error != null || snap == null) return@addSnapshotListener
                        if (snap.exists() && snap.getBoolean("active") == true) {
                            activeBans[banKey] = ClientBanStatus(
                                isBanned = true,
                                banKey = banKey,
                                banType = banType,
                                targetValue = snap.getString("targetValue").orEmpty().ifBlank { targetVal },
                                reason = snap.getString("reason").orEmpty().ifBlank {
                                    "Your device or network has been permanently blocked by Admin."
                                },
                                ipAddress = cleanIp.ifBlank { "unknown" },
                                deviceId = deviceId
                            )
                            emitState()
                        } else {
                            activeBans.remove(banKey)
                            if (activeBans.isEmpty() && snap.exists() && snap.getBoolean("active") == false) {
                                trySend(
                                    ClientBanStatus(
                                        isBanned = false,
                                        wasUnblockedByAdmin = true,
                                        banKey = banKey,
                                        banType = banType,
                                        ipAddress = cleanIp.ifBlank { "unknown" },
                                        deviceId = deviceId
                                    )
                                )
                            }
                        }
                    }
            }.getOrNull()
            if (reg != null) registrations.add(reg)
        }

        awaitClose {
            registrations.forEach { reg -> runCatching { reg.remove() } }
        }
    }

    fun observeControllerConfig(): Flow<AppControllerConfig> = callbackFlow {
        trySend(loadCachedConfig())

        val db = firestore
        if (db == null) {
            awaitClose { }
            return@callbackFlow
        }

        val registration = runCatching {
            db.collection("appController")
                .document("config")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        return@addSnapshotListener
                    }
                    val featuresMap = snapshot.get("features") as? Map<*, *>
                    val remote = AppControllerConfig(
                        adminUid = snapshot.getString("adminUid").orEmpty(),
                        adminEmail = "",
                        allowedAdminEmails = emptyList(),
                        logoChangeLocked = snapshot.getBoolean("logoChangeLocked") ?: true,
                        activeLogoId = snapshot.getString("activeLogoId") ?: AppLogoPreset.DEFAULT.id,
                        appDisplayName = snapshot.getString("appDisplayName")
                            ?.takeIf { it.isNotBlank() }
                            ?: AppControllerConfig.DEFAULT_APP_NAME,
                        welcomeMessage = snapshot.getString("welcomeMessage")
                            ?.takeIf { it.isNotBlank() }
                            ?: AppControllerConfig.DEFAULT_WELCOME_MESSAGE,
                        showWelcomeBanner = snapshot.getBoolean("showWelcomeBanner") ?: true,
                        promoTeamName = snapshot.getString("promoTeamName")
                            ?.takeIf { it.isNotBlank() }
                            ?: AppControllerConfig.DEFAULT_PROMO_TEAM,
                        apkDownloadUrl = snapshot.getString("apkDownloadUrl")
                            ?.takeIf { it.startsWith("https://") }
                            ?: AppUpdateService.DEFAULT_APK_URL,
                        exeDownloadUrl = snapshot.getString("exeDownloadUrl")
                            ?.takeIf { it.startsWith("https://") }
                            ?: AppUpdateService.DEFAULT_EXE_URL,
                        latestVersionLabel = snapshot.getString("latestVersionLabel")
                            ?.takeIf { it.isNotBlank() }
                            ?: "v2.5.0",
                        showCustomAnnouncement = snapshot.getBoolean("showCustomAnnouncement") ?: false,
                        customAnnouncementTitle = snapshot.getString("customAnnouncementTitle").orEmpty(),
                        customAnnouncementBody = snapshot.getString("customAnnouncementBody").orEmpty(),
                        customAnnouncementUrl = snapshot.getString("customAnnouncementUrl").orEmpty(),
                        customLogoUrl = snapshot.getString("customLogoUrl")
                            ?.takeIf { it.startsWith("https://") }
                            .orEmpty(),
                        accentColorHex = snapshot.getString("accentColorHex")
                            ?.takeIf { Regex("^#[0-9A-Fa-f]{6}$").matches(it) }
                            .orEmpty(),
                        defaultPlaybackMode = snapshot.getString("defaultPlaybackMode")
                            ?.takeIf { it == "MP4" || it == "MP3" }
                            ?: "MP4",
                        defaultZoneId = snapshot.getString("defaultZoneId")
                            ?.takeIf { it.isNotBlank() }
                            ?: "explore",
                        minSupportedVersion = snapshot.getString("minSupportedVersion").orEmpty(),
                        maintenanceMode = snapshot.getBoolean("maintenanceMode") ?: false,
                        maintenanceMessage = snapshot.getString("maintenanceMessage").orEmpty(),
                        antiTamperStrict = snapshot.getBoolean("antiTamperStrict") ?: false,
                        cloudflareWorkerUrl = snapshot.getString("cloudflareWorkerUrl")
                            ?.takeIf { it.startsWith("https://") }
                            .orEmpty(),
                        cloudflareEnabled = snapshot.getBoolean("cloudflareEnabled") ?: false,
                        cloudflareBackupWorkerUrls = (snapshot.get("cloudflareBackupWorkerUrls") as? List<*>)
                            ?.mapNotNull { (it as? String)?.trim()?.trimEnd('/')?.takeIf { u -> u.startsWith("https://") && u.length <= 512 } }
                            ?.distinct()
                            ?.take(5)
                            ?: emptyList(),
                        customAiTrainingNotes = snapshot.getString("customAiTrainingNotes").orEmpty().trim().take(3000),
                        dailyAiChatLimit = (snapshot.getLong("dailyAiChatLimit")?.toInt() ?: 5).coerceIn(0, 500),
                        supportEmail = snapshot.getString("supportEmail").orEmpty().trim().take(160),
                        supportWhatsapp = snapshot.getString("supportWhatsapp").orEmpty().trim().take(40),
                        supportPhone = snapshot.getString("supportPhone").orEmpty().trim().take(40),
                        features = AppFeatureFlags.fromMap(featuresMap),
                        platformControls = PlatformControls.fromMap(snapshot.get("platformControls") as? Map<*, *>),
                        isSyncedFromFirebase = true
                    )
                    saveCachedConfig(remote)
                    trySend(remote)
                }
        }.getOrNull()

        awaitClose {
            runCatching { registration?.remove() }
        }
    }

    private suspend fun recordLoginAttempt(
        uid: String,
        email: String,
        ipAddress: String,
        deviceId: String,
        deviceFingerprint: String,
        deviceInfo: String,
        status: String,
        reason: String
    ) {
        val db = firestore ?: return
        val cleanIp = ipAddress.trim().ifBlank { "unknown" }.take(64)
        val cleanDevice = deviceId.trim().ifBlank { getOrCreateDeviceId() }.take(80)
        val cleanFingerprint = deviceFingerprint.trim().ifBlank { getDeviceFingerprint() }.take(128)
        val cleanEmail = email.trim().take(160)
        val attemptId = "att_${System.currentTimeMillis()}_${generateRandomHexSalt().take(8)}"
        val payload = hashMapOf<String, Any>(
            "uid" to uid.take(128),
            "email" to cleanEmail,
            "ipAddress" to cleanIp,
            "ipHash" to sha256Hex(cleanIp.lowercase()),
            "deviceFingerprint" to cleanFingerprint,
            "deviceId" to cleanDevice,
            "deviceHash" to sha256Hex(cleanFingerprint.lowercase()),
            "deviceInfo" to deviceInfo.take(200),
            "platform" to "android",
            "status" to status,
            "reason" to reason.take(240),
            "attemptedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("AdminAuthLog")
                .document(attemptId)
                .set(payload)
                .await()
        }.onFailure { err ->
            Log.w(TAG, "AdminAuthLog write skipped: ${err.message}")
        }
    }

    suspend fun signInAdmin(activity: Activity): Result<String> {
        return try {
            val webClientId = runCatching {
                val resId = context.resources.getIdentifier(
                    "default_web_client_id",
                    "string",
                    context.packageName
                )
                if (resId != 0) context.getString(resId).trim() else ""
            }.getOrDefault("")
            require(webClientId.isNotBlank()) {
                "Firebase Google Sign-In client ID is missing. Rebuild with valid google-services.json."
            }

            val credentialManager = CredentialManager.create(activity)
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            kotlinx.coroutines.delay(80L)
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            val idTokenCred = when (credential) {
                is androidx.credentials.CustomCredential -> {
                    if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        GoogleIdTokenCredential.createFrom(credential.data)
                    } else {
                        GoogleIdTokenCredential.createFrom(credential.data)
                    }
                }
                else -> GoogleIdTokenCredential.createFrom(credential.data)
            }
            val firebaseCred = GoogleAuthProvider.getCredential(idTokenCred.idToken, null)
            val firebaseAuth = requireNotNull(auth) { "Firebase Auth is not initialized." }
            val authResult = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                firebaseAuth.signInWithCredential(firebaseCred).await()
            } ?: return Result.failure(
                IllegalStateException("Sign-in timed out. Check your internet connection and tap Google Sign-In again.")
            )
            val user = requireNotNull(authResult.user) { "Google Sign-In did not return an account." }
            val userEmail = user.email.orEmpty().trim().lowercase()
            val deviceId = getOrCreateDeviceId()
            val deviceFingerprint = getDeviceFingerprint()
            val deviceInfo = getDeviceInfo()

            if (!user.isEmailVerified || userEmail.isBlank()) {
                persistVerifiedAdmin(null, null)
                withContext(NonCancellable) {
                    runCatching { firebaseAuth.signOut() }
                }
                return Result.failure(
                    IllegalAccessException("Google account email is not verified. Sign in with a verified Master Admin account.")
                )
            }

            // Strictly server-side authorization via Firestore Security Rules (no hardcoded email in APK)
            val verifyState = verifySessionWithFirebaseState(forceTokenRefresh = true)
            if (verifyState == AdminSessionVerifyState.DENIED) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    val ipAddress = kotlinx.coroutines.withTimeoutOrNull(3_000L) { fetchPublicIpAddress() } ?: "unknown"
                    recordLoginAttempt(
                        uid = user.uid,
                        email = userEmail,
                        ipAddress = ipAddress,
                        deviceId = deviceId,
                        deviceFingerprint = deviceFingerprint,
                        deviceInfo = deviceInfo,
                        status = "DENIED_UNAUTHORIZED",
                        reason = "Account rejected by server-side Firestore Master Admin rules."
                    )
                }
                persistVerifiedAdmin(null, null)
                withContext(NonCancellable) {
                    runCatching { firebaseAuth.signOut() }
                }
                return Result.failure(
                    IllegalAccessException("Access denied by Firebase server rules: this account is not authorized as Master Admin.")
                )
            }
            if (verifyState == AdminSessionVerifyState.TRANSIENT_ERROR && serverVerifiedAdminUid != user.uid) {
                return Result.failure(
                    IllegalStateException("Could not verify Admin rights with Firebase server right now. Check your connection and retry.")
                )
            }

            persistVerifiedAdmin(user.uid, userEmail)

            // Record successful login audit asynchronously
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                val ipAddress = kotlinx.coroutines.withTimeoutOrNull(3_000L) { fetchPublicIpAddress() } ?: "unknown"
                recordLoginAttempt(
                    uid = user.uid,
                    email = userEmail,
                    ipAddress = ipAddress,
                    deviceId = deviceId,
                    deviceFingerprint = deviceFingerprint,
                    deviceInfo = deviceInfo,
                    status = "SUCCESS",
                    reason = "Verified server-locked Firebase Master Admin Google Sign-In."
                )
            }
            Result.success(user.uid)
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Admin Google Sign-In cancelled: ${e.message}", e)
            Result.failure(
                Exception("Google Sign-In was cancelled before finishing. Tap the button again and wait for your email to complete verifying.")
            )
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account credential available", e)
            Result.failure(Exception("No Google account found on device. Add your Admin Google account in Android Settings and retry."))
        } catch (e: GoogleIdTokenParsingException) {
            Log.w("Auth", "Invalid Google ID token", e)
            Result.failure(Exception("Invalid Google Sign-In token. Update Google Play Services and retry."))
        } catch (e: GetCredentialException) {
            Log.w("Auth", "Credential Manager error: ${e.type} - ${e.message}", e)
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.type
            Result.failure(Exception("Google Sign-In failed ($detail). Verify APK SHA-1 fingerprint is added in Firebase Console."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOutAdmin() {
        persistVerifiedAdmin(null, null)
        withContext(NonCancellable) {
            runCatching { auth?.signOut() }
        }
    }

    suspend fun fetchLoginAttempts(limitCount: Long = 40): Result<List<AdminLoginAttemptRecord>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val primarySnap = db.collection("AdminAuthLog")
                .orderBy("attemptedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            val legacyDocs = runCatching {
                db.collection("adminLoginAttempts")
                    .orderBy("attemptedAt", Query.Direction.DESCENDING)
                    .limit(limitCount)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())

            val seen = HashSet<String>()
            val merged = ArrayList<AdminLoginAttemptRecord>()
            for (doc in primarySnap.documents + legacyDocs) {
                if (!seen.add(doc.id)) continue
                val ts = doc.getTimestamp("attemptedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val deviceIdVal = doc.getString("deviceId").orEmpty()
                merged.add(
                    AdminLoginAttemptRecord(
                        id = doc.id,
                        uid = doc.getString("uid").orEmpty(),
                        email = doc.getString("email").orEmpty(),
                        ipAddress = doc.getString("ipAddress").orEmpty().ifBlank { "unknown" },
                        ipHash = doc.getString("ipHash").orEmpty(),
                        deviceFingerprint = doc.getString("deviceFingerprint").orEmpty().ifBlank { deviceIdVal },
                        deviceId = deviceIdVal,
                        deviceHash = doc.getString("deviceHash").orEmpty(),
                        deviceInfo = doc.getString("deviceInfo").orEmpty(),
                        platform = doc.getString("platform").orEmpty().ifBlank { "android" },
                        status = doc.getString("status").orEmpty().ifBlank { "DENIED_UNAUTHORIZED" },
                        reason = doc.getString("reason").orEmpty(),
                        attemptedAtMs = ts?.toDate()?.time ?: 0L
                    )
                )
            }
            Result.success(merged.sortedByDescending { it.attemptedAtMs }.take(limitCount.toInt()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteLoginAttempt(attemptId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            require(attemptId.isNotBlank()) { "Invalid attempt ID." }
            runCatching { db.collection("AdminAuthLog").document(attemptId).delete().await() }
            runCatching { db.collection("adminLoginAttempts").document(attemptId).delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchBannedClients(): Result<List<BannedClientRecord>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val primarySnap = db.collection("banList")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .get()
                .await()
            val legacyDocs = runCatching {
                db.collection("bannedClients")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(50)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())

            val seen = HashSet<String>()
            val merged = ArrayList<BannedClientRecord>()
            for (doc in primarySnap.documents + legacyDocs) {
                if (!seen.add(doc.id)) continue
                val ts = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                merged.add(
                    BannedClientRecord(
                        banKey = doc.id,
                        banType = doc.getString("banType").orEmpty().ifBlank { "IP" },
                        targetValue = doc.getString("targetValue").orEmpty(),
                        active = doc.getBoolean("active") ?: true,
                        reason = doc.getString("reason").orEmpty(),
                        email = doc.getString("email").orEmpty(),
                        deviceInfo = doc.getString("deviceInfo").orEmpty(),
                        bannedByUid = doc.getString("bannedByUid").orEmpty(),
                        createdAtMs = ts?.toDate()?.time ?: 0L
                    )
                )
            }
            Result.success(merged.filter { it.active }.sortedByDescending { it.createdAtMs })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeBannedClients(limitCount: Long = 100): Flow<List<BannedClientRecord>> = callbackFlow {
        val db = firestore ?: run {
            close()
            return@callbackFlow
        }
        val reg = db.collection("banList")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val isActive = doc.getBoolean("active") ?: true
                    if (!isActive) return@mapNotNull null
                    val ts = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    BannedClientRecord(
                        banKey = doc.id,
                        banType = doc.getString("banType").orEmpty().ifBlank { "IP" },
                        targetValue = doc.getString("targetValue").orEmpty(),
                        active = true,
                        reason = doc.getString("reason").orEmpty(),
                        email = doc.getString("email").orEmpty(),
                        deviceInfo = doc.getString("deviceInfo").orEmpty(),
                        bannedByUid = doc.getString("bannedByUid").orEmpty(),
                        createdAtMs = ts?.toDate()?.time ?: 0L
                    )
                }.sortedByDescending { it.createdAtMs }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun banClient(
        banType: String,
        targetValue: String,
        reason: String,
        email: String = "",
        deviceInfo: String = ""
    ): Result<BannedClientRecord> {
        return try {
            val uid = requireNotNull(auth?.currentUser?.uid) { "Master Admin Google Sign-In required." }
            val normalizedType = if (banType.equals("DEVICE", ignoreCase = true)) "DEVICE" else "IP"
            val cleanTarget = targetValue.trim().take(128)
            require(cleanTarget.isNotBlank() && !cleanTarget.equals("unknown", ignoreCase = true)) {
                "Provide a valid $normalizedType target to ban."
            }
            val banKey = computeBanKey(normalizedType, cleanTarget)
            val cleanReason = reason.trim().ifBlank { "Banned from Master Admin Panel" }.take(240)
            val cleanEmail = email.trim().take(160)
            val cleanDeviceInfo = deviceInfo.trim().take(200)
            val payload = hashMapOf<String, Any>(
                "banType" to normalizedType,
                "targetValue" to cleanTarget,
                "active" to true,
                "reason" to cleanReason,
                "bannedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail.isNotEmpty()) payload["email"] = cleanEmail
            if (cleanDeviceInfo.isNotEmpty()) payload["deviceInfo"] = cleanDeviceInfo

            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection("banList").document(banKey).set(payload).await()
            Result.success(
                BannedClientRecord(
                    banKey = banKey,
                    banType = normalizedType,
                    targetValue = cleanTarget,
                    active = true,
                    reason = cleanReason,
                    email = cleanEmail,
                    deviceInfo = cleanDeviceInfo,
                    bannedByUid = uid,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unbanClient(banKey: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val uid = auth?.currentUser?.uid.orEmpty()
            require(banKey.isNotBlank()) { "Invalid ban key." }
            val primaryRef = db.collection("banList").document(banKey)
            val existing = runCatching { primaryRef.get().await() }.getOrNull()
            if (existing != null && existing.exists() && uid.isNotBlank()) {
                val payload = hashMapOf<String, Any>(
                    "banType" to (existing.getString("banType")?.takeIf { it == "DEVICE" || it == "IP" } ?: "DEVICE"),
                    "targetValue" to (existing.getString("targetValue")?.takeIf { it.isNotBlank() } ?: banKey),
                    "active" to false,
                    "reason" to "Unblocked by Admin",
                    "bannedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                existing.getString("email")?.takeIf { it.isNotBlank() }?.let { payload["email"] = it.take(160) }
                existing.getString("deviceInfo")?.takeIf { it.isNotBlank() }?.let { payload["deviceInfo"] = it.take(200) }
                primaryRef.set(payload).await()
            } else {
                primaryRef.delete().await()
            }
            runCatching { db.collection("bannedClients").document(banKey).delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveConfigToFirebase(
        current: AppControllerConfig,
        draft: AppControllerConfig,
        activeLogoPreset: AppLogoPreset
    ): Result<AppControllerConfig> {
        return try {
            val user = requireNotNull(auth?.currentUser) {
                "Master Admin Google Sign-In required to publish changes."
            }
            val verified = verifyCurrentSessionWithFirebase()
            require(verified) {
                "Current Google account is not authorized by Firebase Admin rules."
            }
            val uid = user.uid
            val currentUserEmail = user.email.orEmpty().trim().lowercase()

            fun sanitizeHttps(raw: String, fallback: String = ""): String {
                val t = raw.trim().take(512)
                if (t.isEmpty()) return fallback
                require(t.startsWith("https://")) { "URLs must start with https://" }
                return t
            }

            val cleanAppName = draft.appDisplayName.trim()
                .ifBlank { AppControllerConfig.DEFAULT_APP_NAME }
                .take(60)
            val cleanTeam = draft.promoTeamName.trim()
                .ifBlank { AppControllerConfig.DEFAULT_PROMO_TEAM }
                .take(80)
            val cleanWelcome = draft.welcomeMessage.trim()
                .ifBlank { AppControllerConfig.DEFAULT_WELCOME_MESSAGE }
                .take(400)
            val cleanMaintenance = draft.maintenanceMessage.trim().take(400)
            val cleanApkUrl = sanitizeHttps(draft.apkDownloadUrl, AppUpdateService.DEFAULT_APK_URL)
            val cleanExeUrl = sanitizeHttps(draft.exeDownloadUrl, AppUpdateService.DEFAULT_EXE_URL)
            val cleanVerLabel = draft.latestVersionLabel.trim().ifBlank { "v2.5.0" }.take(32)
            val cleanAnnTitle = draft.customAnnouncementTitle.trim().take(120)
            val cleanAnnBody = draft.customAnnouncementBody.trim().take(500)
            val cleanAnnUrl = sanitizeHttps(draft.customAnnouncementUrl, "")
            val cleanCustomLogoUrl = sanitizeHttps(draft.customLogoUrl, "")
            val rawHex = draft.accentColorHex.trim()
            val cleanAccentHex = if (rawHex.isEmpty()) {
                ""
            } else {
                val normalized = if (rawHex.startsWith("#")) rawHex else "#$rawHex"
                require(Regex("^#[0-9A-Fa-f]{6}$").matches(normalized)) {
                    "Accent color must be a valid 6-digit hex code like #FF2E55."
                }
                normalized.uppercase()
            }
            val cleanDefaultMode = if (draft.defaultPlaybackMode.equals("MP3", ignoreCase = true)) "MP3" else "MP4"
            val cleanDefaultZone = draft.defaultZoneId.trim().ifBlank { "explore" }.take(40)
            val cleanMinVersion = draft.minSupportedVersion.trim().take(24)
            val cleanCloudflareUrl = sanitizeHttps(draft.cloudflareWorkerUrl, "").trimEnd('/')
            val cleanCloudflareBackups = draft.cloudflareBackupWorkerUrls
                .mapNotNull { raw ->
                    val cleaned = sanitizeHttps(raw, "").trimEnd('/')
                    cleaned.takeIf { it.isNotBlank() && !it.equals(cleanCloudflareUrl, ignoreCase = true) }
                }
                .distinct()
                .take(5)
            val cleanCloudflareEnabled = draft.cloudflareEnabled && (cleanCloudflareUrl.isNotBlank() || cleanCloudflareBackups.isNotEmpty())
            val cleanCustomAiTraining = draft.customAiTrainingNotes.trim().take(3000)
            val cleanDailyAiChatLimit = draft.dailyAiChatLimit.coerceIn(0, 500)
            val cleanSupportEmail = draft.supportEmail.trim().take(160)
            val cleanSupportWhatsapp = draft.supportWhatsapp.trim().take(40)
            val cleanSupportPhone = draft.supportPhone.trim().take(40)

            val effectiveAdminUid = current.adminUid.ifBlank { uid }
            val effectiveAdminEmail = ""
            val cleanAllowedAdmins = emptyList<String>()

            val updatedLocal = draft.copy(
                adminUid = effectiveAdminUid,
                adminEmail = effectiveAdminEmail,
                allowedAdminEmails = cleanAllowedAdmins,
                activeLogoId = activeLogoPreset.id,
                appDisplayName = cleanAppName,
                promoTeamName = cleanTeam,
                welcomeMessage = cleanWelcome,
                apkDownloadUrl = cleanApkUrl,
                exeDownloadUrl = cleanExeUrl,
                latestVersionLabel = cleanVerLabel,
                customAnnouncementTitle = cleanAnnTitle,
                customAnnouncementBody = cleanAnnBody,
                customAnnouncementUrl = cleanAnnUrl,
                customLogoUrl = cleanCustomLogoUrl,
                accentColorHex = cleanAccentHex,
                defaultPlaybackMode = cleanDefaultMode,
                defaultZoneId = cleanDefaultZone,
                minSupportedVersion = cleanMinVersion,
                maintenanceMessage = cleanMaintenance,
                cloudflareWorkerUrl = cleanCloudflareUrl,
                cloudflareEnabled = cleanCloudflareEnabled,
                cloudflareBackupWorkerUrls = cleanCloudflareBackups,
                customAiTrainingNotes = cleanCustomAiTraining,
                dailyAiChatLimit = cleanDailyAiChatLimit,
                supportEmail = cleanSupportEmail,
                supportWhatsapp = cleanSupportWhatsapp,
                supportPhone = cleanSupportPhone
            )

            AppLogoManager.applyLogoPreset(context, activeLogoPreset)
            saveCachedConfig(updatedLocal)

            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val payload = hashMapOf<String, Any>(
                "adminUid" to effectiveAdminUid,
                "adminEmail" to effectiveAdminEmail,
                "allowedAdminEmails" to cleanAllowedAdmins,
                "logoChangeLocked" to updatedLocal.logoChangeLocked,
                "activeLogoId" to activeLogoPreset.id,
                "appDisplayName" to cleanAppName,
                "welcomeMessage" to cleanWelcome,
                "showWelcomeBanner" to updatedLocal.showWelcomeBanner,
                "promoTeamName" to cleanTeam,
                "apkDownloadUrl" to cleanApkUrl,
                "exeDownloadUrl" to cleanExeUrl,
                "latestVersionLabel" to cleanVerLabel,
                "showCustomAnnouncement" to updatedLocal.showCustomAnnouncement,
                "customAnnouncementTitle" to cleanAnnTitle,
                "customAnnouncementBody" to cleanAnnBody,
                "customAnnouncementUrl" to cleanAnnUrl,
                "customLogoUrl" to cleanCustomLogoUrl,
                "accentColorHex" to cleanAccentHex,
                "defaultPlaybackMode" to cleanDefaultMode,
                "defaultZoneId" to cleanDefaultZone,
                "minSupportedVersion" to cleanMinVersion,
                "maintenanceMode" to updatedLocal.maintenanceMode,
                "maintenanceMessage" to cleanMaintenance,
                "antiTamperStrict" to updatedLocal.antiTamperStrict,
                "cloudflareWorkerUrl" to cleanCloudflareUrl,
                "cloudflareEnabled" to cleanCloudflareEnabled,
                "cloudflareBackupWorkerUrls" to cleanCloudflareBackups,
                "customAiTrainingNotes" to cleanCustomAiTraining,
                "dailyAiChatLimit" to cleanDailyAiChatLimit,
                "supportEmail" to cleanSupportEmail,
                "supportWhatsapp" to cleanSupportWhatsapp,
                "supportPhone" to cleanSupportPhone,
                "features" to updatedLocal.features.toFirestoreMap(),
                "platformControls" to updatedLocal.platformControls.toFirestoreMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("appController")
                .document("config")
                .set(payload)
                .await()
            val synced = updatedLocal.copy(adminUid = effectiveAdminUid, isSyncedFromFirebase = true)
            saveCachedConfig(synced)
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createConfigBackup(
        cfg: AppControllerConfig,
        label: String = "Manual Snapshot"
    ): Result<AdminConfigBackupSnapshot> {
        return try {
            val user = requireNotNull(auth?.currentUser) {
                "Master Admin Google Sign-In required to save cloud backups."
            }
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val cleanLabel = label.trim().ifBlank { "Snapshot" }.take(120)
            val safeJson = exportConfigJson(cfg)
            require(safeJson.length <= 45_000) { "Config backup payload exceeds size limit." }
            val backupId = "bak_${System.currentTimeMillis()}_${generateRandomHexSalt().take(6)}"
            val email = user.email.orEmpty().trim().take(160)
            val payload = hashMapOf<String, Any>(
                "label" to cleanLabel,
                "createdByUid" to user.uid.take(128),
                "createdByEmail" to email,
                "platform" to "android",
                "schemaVersion" to 2,
                "configJson" to safeJson,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("adminConfigBackups")
                .document(backupId)
                .set(payload)
                .await()
            Result.success(
                AdminConfigBackupSnapshot(
                    id = backupId,
                    label = cleanLabel,
                    createdByUid = user.uid,
                    createdByEmail = email,
                    platform = "android",
                    schemaVersion = 2,
                    configJson = safeJson,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchConfigBackups(limitCount: Long = 25L): Result<List<AdminConfigBackupSnapshot>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val snap = db.collection("adminConfigBackups")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount.coerceIn(1L, 50L))
                .get()
                .await()
            val list = snap.documents.map { doc ->
                val ts = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                AdminConfigBackupSnapshot(
                    id = doc.id,
                    label = doc.getString("label").orEmpty().ifBlank { "Snapshot" },
                    createdByUid = doc.getString("createdByUid").orEmpty(),
                    createdByEmail = doc.getString("createdByEmail").orEmpty(),
                    platform = doc.getString("platform").orEmpty().ifBlank { "android" },
                    schemaVersion = (doc.getLong("schemaVersion") ?: 2L).toInt(),
                    configJson = doc.getString("configJson").orEmpty(),
                    createdAtMs = ts?.toDate()?.time ?: 0L
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteConfigBackup(backupId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            require(backupId.isNotBlank()) { "Invalid backup ID." }
            db.collection("adminConfigBackups").document(backupId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportConfigJson(cfg: AppControllerConfig): String {
        val f = cfg.features
        val inner = JSONObject()
        inner.put("adminEmail", cfg.adminEmail)
        inner.put("allowedAdminEmails", JSONArray(cfg.allowedAdminEmails))
        inner.put("activeLogoId", cfg.activeLogoId)
        inner.put("customLogoUrl", cfg.customLogoUrl)
        inner.put("accentColorHex", cfg.accentColorHex)
        inner.put("appDisplayName", cfg.appDisplayName)
        inner.put("promoTeamName", cfg.promoTeamName)
        inner.put("showWelcomeBanner", cfg.showWelcomeBanner)
        inner.put("welcomeMessage", cfg.welcomeMessage)
        inner.put("apkDownloadUrl", cfg.apkDownloadUrl)
        inner.put("exeDownloadUrl", cfg.exeDownloadUrl)
        inner.put("latestVersionLabel", cfg.latestVersionLabel)
        inner.put("minSupportedVersion", cfg.minSupportedVersion)
        inner.put("defaultPlaybackMode", cfg.defaultPlaybackMode)
        inner.put("defaultZoneId", cfg.defaultZoneId)
        inner.put("showCustomAnnouncement", cfg.showCustomAnnouncement)
        inner.put("customAnnouncementTitle", cfg.customAnnouncementTitle)
        inner.put("customAnnouncementBody", cfg.customAnnouncementBody)
        inner.put("customAnnouncementUrl", cfg.customAnnouncementUrl)
        inner.put("logoChangeLocked", cfg.logoChangeLocked)
        inner.put("maintenanceMode", cfg.maintenanceMode)
        inner.put("maintenanceMessage", cfg.maintenanceMessage)
        inner.put("antiTamperStrict", cfg.antiTamperStrict)
        inner.put("cloudflareWorkerUrl", cfg.cloudflareWorkerUrl)
        inner.put("cloudflareEnabled", cfg.cloudflareEnabled)
        inner.put("cloudflareBackupWorkerUrls", JSONArray(cfg.cloudflareBackupWorkerUrls))
        inner.put("customAiTrainingNotes", cfg.customAiTrainingNotes)
        inner.put("dailyAiChatLimit", cfg.dailyAiChatLimit.coerceIn(0, 500))
        inner.put("supportEmail", cfg.supportEmail)
        inner.put("supportWhatsapp", cfg.supportWhatsapp)
        inner.put("supportPhone", cfg.supportPhone)
        val fObj = JSONObject()
        f.toFirestoreMap().forEach { (k, v) -> fObj.put(k, v) }
        inner.put("features", fObj)
        inner.put("platformControls", cfg.platformControls.toJson())

        val wrapper = JSONObject()
        wrapper.put("schemaVersion", 2)
        wrapper.put("developer", "TRICK A4IF")
        wrapper.put("exportedAtMs", System.currentTimeMillis())
        wrapper.put("config", inner)
        return wrapper.toString(2)
    }

    fun parseImportedConfigJson(base: AppControllerConfig, rawJson: String): Result<AppControllerConfig> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 60_000) { "Invalid backup JSON size." }
            val parsedRoot = JSONObject(trimmed)
            val obj = parsedRoot.optJSONObject("config") ?: parsedRoot
            // Never accept secrets or raw password hashes from untrusted JSON imports
            fun safeHttps(value: String, fallback: String): String {
                val clean = value.trim().take(512)
                if (clean.isEmpty()) return fallback
                return if (clean.startsWith("https://")) clean else fallback
            }
            val fObj = obj.optJSONObject("features")
            val parsedFeatures = if (fObj != null) {
                val map = mutableMapOf<String, Any>()
                fObj.keys().forEach { k -> map[k] = fObj.optBoolean(k, true) }
                AppFeatureFlags.fromMap(map)
            } else {
                base.features
            }
            val parsedPlatformControls = obj.optJSONObject("platformControls")?.let {
                PlatformControls.fromJson(it)
            } ?: base.platformControls
            val parsedAllowed = obj.optJSONArray("allowedAdminEmails")?.let { arr ->
                buildList {
                    for (i in 0 until arr.length()) {
                        val e = arr.optString(i).trim().lowercase()
                        if (e.contains("@") && e.length <= 160) add(e)
                    }
                }.distinct().take(10)
            } ?: base.allowedAdminEmails

            val importedAccent = obj.optString("accentColorHex", base.accentColorHex).trim()
            val safeAccent = if (importedAccent.isEmpty() || Regex("^#[0-9A-Fa-f]{6}$").matches(importedAccent)) {
                importedAccent.uppercase()
            } else {
                base.accentColorHex
            }
            val importedMode = obj.optString("defaultPlaybackMode", base.defaultPlaybackMode)
            val safeMode = if (importedMode.equals("MP3", ignoreCase = true)) "MP3" else "MP4"

            base.copy(
                adminEmail = obj.optString("adminEmail", base.adminEmail).trim().take(160),
                allowedAdminEmails = parsedAllowed,
                activeLogoId = obj.optString("activeLogoId", base.activeLogoId).trim().take(48),
                customLogoUrl = safeHttps(obj.optString("customLogoUrl", base.customLogoUrl), ""),
                accentColorHex = safeAccent,
                appDisplayName = obj.optString("appDisplayName", base.appDisplayName).trim().take(60)
                    .ifBlank { AppControllerConfig.DEFAULT_APP_NAME },
                promoTeamName = obj.optString("promoTeamName", base.promoTeamName).trim().take(80)
                    .ifBlank { AppControllerConfig.DEFAULT_PROMO_TEAM },
                showWelcomeBanner = obj.optBoolean("showWelcomeBanner", base.showWelcomeBanner),
                welcomeMessage = obj.optString("welcomeMessage", base.welcomeMessage).trim().take(400),
                apkDownloadUrl = safeHttps(obj.optString("apkDownloadUrl", base.apkDownloadUrl), base.apkDownloadUrl),
                exeDownloadUrl = safeHttps(obj.optString("exeDownloadUrl", base.exeDownloadUrl), base.exeDownloadUrl),
                latestVersionLabel = obj.optString("latestVersionLabel", base.latestVersionLabel).trim().take(32),
                minSupportedVersion = obj.optString("minSupportedVersion", base.minSupportedVersion).trim().take(24),
                defaultPlaybackMode = safeMode,
                defaultZoneId = obj.optString("defaultZoneId", base.defaultZoneId).trim().take(40),
                showCustomAnnouncement = obj.optBoolean("showCustomAnnouncement", base.showCustomAnnouncement),
                customAnnouncementTitle = obj.optString("customAnnouncementTitle", base.customAnnouncementTitle).trim().take(120),
                customAnnouncementBody = obj.optString("customAnnouncementBody", base.customAnnouncementBody).trim().take(500),
                customAnnouncementUrl = safeHttps(obj.optString("customAnnouncementUrl", base.customAnnouncementUrl), ""),
                logoChangeLocked = obj.optBoolean("logoChangeLocked", base.logoChangeLocked),
                maintenanceMode = obj.optBoolean("maintenanceMode", base.maintenanceMode),
                maintenanceMessage = obj.optString("maintenanceMessage", base.maintenanceMessage).trim().take(400),
                antiTamperStrict = obj.optBoolean("antiTamperStrict", base.antiTamperStrict),
                cloudflareWorkerUrl = safeHttps(obj.optString("cloudflareWorkerUrl", base.cloudflareWorkerUrl), ""),
                cloudflareEnabled = obj.optBoolean("cloudflareEnabled", base.cloudflareEnabled),
                cloudflareBackupWorkerUrls = obj.optJSONArray("cloudflareBackupWorkerUrls")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val u = safeHttps(arr.optString(i), "").trimEnd('/')
                            if (u.isNotBlank()) add(u)
                        }
                    }.distinct().take(5)
                } ?: base.cloudflareBackupWorkerUrls,
                customAiTrainingNotes = obj.optString("customAiTrainingNotes", base.customAiTrainingNotes).trim().take(3000),
                dailyAiChatLimit = obj.optInt("dailyAiChatLimit", base.dailyAiChatLimit).coerceIn(0, 500),
                supportEmail = obj.optString("supportEmail", base.supportEmail).trim().take(160),
                supportWhatsapp = obj.optString("supportWhatsapp", base.supportWhatsapp).trim().take(40),
                supportPhone = obj.optString("supportPhone", base.supportPhone).trim().take(40),
                features = parsedFeatures,
                platformControls = parsedPlatformControls
            )
        }
    }

    private fun loadCachedConfig(): AppControllerConfig {
        val f = AppFeatureFlags(
            apkDownloadInDrawer = prefs.getBoolean("f_apkDownloadInDrawer", true),
            search = prefs.getBoolean("f_search", true),
            zones = prefs.getBoolean("f_zones", true),
            mp4Mode = prefs.getBoolean("f_mp4Mode", true),
            mp3Mode = prefs.getBoolean("f_mp3Mode", true),
            backgroundAudio = prefs.getBoolean("f_backgroundAudio", true),
            downloads = prefs.getBoolean("f_downloads", true),
            aiAssistant = prefs.getBoolean("f_aiAssistant", true),
            autoDub = prefs.getBoolean("f_autoDub", true),
            sponsorSkip = prefs.getBoolean("f_sponsorSkip", false),
            faceBlur = prefs.getBoolean("f_faceBlur", true),
            playlists = prefs.getBoolean("f_playlists", true),
            queue = prefs.getBoolean("f_queue", true),
            offlineLibrary = prefs.getBoolean("f_offlineLibrary", true),
            updateChecker = prefs.getBoolean("f_updateChecker", true)
        )
        val cachedAllowed = prefs.getString("allowedAdminEmails", "").orEmpty()
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.contains("@") }
            .distinct()
            .take(10)

        return AppControllerConfig(
            adminUid = prefs.getString("adminUid", "").orEmpty(),
            adminEmail = prefs.getString("adminEmail", "").orEmpty(),
            allowedAdminEmails = cachedAllowed,
            logoChangeLocked = prefs.getBoolean("logoChangeLocked", true),
            activeLogoId = prefs.getString("activeLogoId", AppLogoManager.getActivePreset(context).id)
                ?: AppLogoPreset.DEFAULT.id,
            appDisplayName = prefs.getString("appDisplayName", AppControllerConfig.DEFAULT_APP_NAME)
                ?: AppControllerConfig.DEFAULT_APP_NAME,
            welcomeMessage = prefs.getString("welcomeMessage", AppControllerConfig.DEFAULT_WELCOME_MESSAGE)
                ?: AppControllerConfig.DEFAULT_WELCOME_MESSAGE,
            showWelcomeBanner = prefs.getBoolean("showWelcomeBanner", true),
            promoTeamName = prefs.getString("promoTeamName", AppControllerConfig.DEFAULT_PROMO_TEAM)
                ?: AppControllerConfig.DEFAULT_PROMO_TEAM,
            apkDownloadUrl = prefs.getString("apkDownloadUrl", AppUpdateService.DEFAULT_APK_URL)
                ?: AppUpdateService.DEFAULT_APK_URL,
            exeDownloadUrl = prefs.getString("exeDownloadUrl", AppUpdateService.DEFAULT_EXE_URL)
                ?: AppUpdateService.DEFAULT_EXE_URL,
            latestVersionLabel = prefs.getString("latestVersionLabel", "v2.5.0") ?: "v2.5.0",
            showCustomAnnouncement = prefs.getBoolean("showCustomAnnouncement", false),
            customAnnouncementTitle = prefs.getString("customAnnouncementTitle", "").orEmpty(),
            customAnnouncementBody = prefs.getString("customAnnouncementBody", "").orEmpty(),
            customAnnouncementUrl = prefs.getString("customAnnouncementUrl", "").orEmpty(),
            customLogoUrl = prefs.getString("customLogoUrl", "").orEmpty(),
            accentColorHex = prefs.getString("accentColorHex", "").orEmpty(),
            defaultPlaybackMode = prefs.getString("defaultPlaybackMode", "MP4") ?: "MP4",
            defaultZoneId = prefs.getString("defaultZoneId", "explore") ?: "explore",
            minSupportedVersion = prefs.getString("minSupportedVersion", "").orEmpty(),
            maintenanceMode = prefs.getBoolean("maintenanceMode", false),
            maintenanceMessage = prefs.getString("maintenanceMessage", "").orEmpty(),
            antiTamperStrict = prefs.getBoolean("antiTamperStrict", false),
            cloudflareWorkerUrl = prefs.getString("cloudflareWorkerUrl", "").orEmpty()
                .ifBlank { com.example.BuildConfig.CLOUDFLARE_WORKER_URL.trim() },
            cloudflareEnabled = prefs.getBoolean(
                "cloudflareEnabled",
                com.example.BuildConfig.CLOUDFLARE_WORKER_URL.trim().startsWith("https://")
            ),
            cloudflareBackupWorkerUrls = prefs.getString("cloudflareBackupWorkerUrls", "").orEmpty()
                .split("\n")
                .map { it.trim().trimEnd('/') }
                .filter { it.startsWith("https://") && it.length <= 512 }
                .distinct()
                .take(5),
            customAiTrainingNotes = prefs.getString("customAiTrainingNotes", "").orEmpty(),
            dailyAiChatLimit = prefs.getInt("dailyAiChatLimit", 5).coerceIn(0, 500),
            supportEmail = prefs.getString("supportEmail", "").orEmpty(),
            supportWhatsapp = prefs.getString("supportWhatsapp", "").orEmpty(),
            supportPhone = prefs.getString("supportPhone", "").orEmpty(),
            features = f,
            platformControls = runCatching {
                val raw = prefs.getString("platformControlsJson", null)
                if (!raw.isNullOrBlank()) PlatformControls.fromJson(JSONObject(raw)) else PlatformControls()
            }.getOrDefault(PlatformControls()),
            isSyncedFromFirebase = prefs.getBoolean("isSyncedFromFirebase", false)
        )
    }

    private fun saveCachedConfig(cfg: AppControllerConfig) {
        val f = cfg.features
        prefs.edit()
            .putString("adminUid", cfg.adminUid)
            .putString("adminEmail", cfg.adminEmail)
            .putString("allowedAdminEmails", cfg.allowedAdminEmails.joinToString(","))
            .putBoolean("logoChangeLocked", cfg.logoChangeLocked)
            .putString("activeLogoId", cfg.activeLogoId)
            .putString("appDisplayName", cfg.appDisplayName)
            .putString("welcomeMessage", cfg.welcomeMessage)
            .putBoolean("showWelcomeBanner", cfg.showWelcomeBanner)
            .putString("promoTeamName", cfg.promoTeamName)
            .putString("apkDownloadUrl", cfg.apkDownloadUrl)
            .putString("exeDownloadUrl", cfg.exeDownloadUrl)
            .putString("latestVersionLabel", cfg.latestVersionLabel)
            .putBoolean("showCustomAnnouncement", cfg.showCustomAnnouncement)
            .putString("customAnnouncementTitle", cfg.customAnnouncementTitle)
            .putString("customAnnouncementBody", cfg.customAnnouncementBody)
            .putString("customAnnouncementUrl", cfg.customAnnouncementUrl)
            .putString("customLogoUrl", cfg.customLogoUrl)
            .putString("accentColorHex", cfg.accentColorHex)
            .putString("defaultPlaybackMode", cfg.defaultPlaybackMode)
            .putString("defaultZoneId", cfg.defaultZoneId)
            .putString("minSupportedVersion", cfg.minSupportedVersion)
            .putBoolean("maintenanceMode", cfg.maintenanceMode)
            .putString("maintenanceMessage", cfg.maintenanceMessage)
            .putBoolean("antiTamperStrict", cfg.antiTamperStrict)
            .putString("cloudflareWorkerUrl", cfg.cloudflareWorkerUrl)
            .putBoolean("cloudflareEnabled", cfg.cloudflareEnabled)
            .putString("cloudflareBackupWorkerUrls", cfg.cloudflareBackupWorkerUrls.joinToString("\n"))
            .putString("customAiTrainingNotes", cfg.customAiTrainingNotes)
            .putInt("dailyAiChatLimit", cfg.dailyAiChatLimit.coerceIn(0, 500))
            .putString("supportEmail", cfg.supportEmail)
            .putString("supportWhatsapp", cfg.supportWhatsapp)
            .putString("supportPhone", cfg.supportPhone)
            .putBoolean("f_apkDownloadInDrawer", f.apkDownloadInDrawer)
            .putBoolean("f_search", f.search)
            .putBoolean("f_zones", f.zones)
            .putBoolean("f_mp4Mode", f.mp4Mode)
            .putBoolean("f_mp3Mode", f.mp3Mode)
            .putBoolean("f_backgroundAudio", f.backgroundAudio)
            .putBoolean("f_downloads", f.downloads)
            .putBoolean("f_aiAssistant", f.aiAssistant)
            .putBoolean("f_autoDub", f.autoDub)
            .putBoolean("f_sponsorSkip", f.sponsorSkip)
            .putBoolean("f_faceBlur", f.faceBlur)
            .putBoolean("f_playlists", f.playlists)
            .putBoolean("f_queue", f.queue)
            .putBoolean("f_offlineLibrary", f.offlineLibrary)
            .putBoolean("f_updateChecker", f.updateChecker)
            .putString("platformControlsJson", cfg.platformControls.toJson().toString())
            .putBoolean("isSyncedFromFirebase", cfg.isSyncedFromFirebase)
            .apply()
    }

    companion object {
        private const val TAG = "AdminControllerRepo"
        private const val PREF_CLIENT_DEVICE_ID = "client_device_id_v1"
        private const val PREF_VERIFIED_ADMIN_UID = "verified_admin_uid_v1"
        private const val PREF_VERIFIED_ADMIN_EMAIL = "verified_admin_email_v1"

        fun sha256Hex(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun computeBanKey(banType: String, targetValue: String): String {
            val prefix = if (banType.equals("DEVICE", ignoreCase = true)) "dev_" else "ip_"
            return prefix + sha256Hex(targetValue.trim().lowercase()).take(48)
        }

        fun generateRandomHexSalt(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
