package com.example.firebase

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Keep
@IgnoreExtraProperties
data class ActivationCodeRecord(
    val code: String = "",
    val label: String = "",
    val active: Boolean = true,
    val maxDevices: Int = 1,
    val usedDeviceCount: Int = 0,
    val deviceHashes: List<String> = emptyList(),
    val deviceSummaries: List<String> = emptyList(),
    val allowedPlatforms: List<String> = listOf("apk", "web"),
    val lastPlatform: String = "",
    val durationDays: Int = 30,
    val expiresAtMs: Long = 0L,
    val lastDeviceInfo: String = "",
    val lastIpHash: String = "",
    val lastNickname: String = "",
    val createdByUid: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class TamperAlertRecord(
    val alertId: String = "",
    val deviceId: String = "",
    val deviceHash: String = "",
    val ipAddress: String = "",
    val ipHash: String = "",
    val reason: String = "",
    val detail: String = "",
    val deviceInfo: String = "",
    val platform: String = "android",
    val appVersion: String = "",
    val reportedAtMs: Long = 0L
)

sealed interface ActivationAccessState {
    data object Checking : ActivationAccessState
    data class Allowed(
        val reason: String,
        val code: String = "",
        val expiresAtMs: Long = 0L
    ) : ActivationAccessState
    data class BlockedBan(val banStatus: ClientBanStatus) : ActivationAccessState
    data class VpnBlocked(
        val ipAddress: String = "",
        val deviceId: String = "",
        val deviceInfo: String = ""
    ) : ActivationAccessState
    data class RequiresActivation(
        val errorMessage: String? = null,
        val deviceId: String = "",
        val ipAddress: String = "",
        val attemptsUsed: Int = 0,
        val maxAttempts: Int = ActivationRepository.MAX_WRONG_ATTEMPTS
    ) : ActivationAccessState
}

private sealed interface RedeemTxOutcome {
    data class Ok(val expiresAtMs: Long) : RedeemTxOutcome
    data class PlatformDenied(val message: String) : RedeemTxOutcome
    data class Strike(val reason: String, val message: String) : RedeemTxOutcome
}

/**
 * Pure validation & expiry helpers for activation codes (easy to unit test on JVM).
 */
object ActivationCodeRules {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val DAY_MS = 86_400_000L
    private val CODE_ID_REGEX = Regex("^[A-Z0-9-]{6,40}$")
    private val secureRandom = SecureRandom()

    fun normalizeCode(raw: String): String =
        raw.trim().uppercase().replace(" ", "").filter { it in 'A'..'Z' || it in '0'..'9' || it == '-' }

    fun isValidCodeFormat(raw: String): Boolean = CODE_ID_REGEX.matches(normalizeCode(raw))

    fun generateCode(prefix: String = "TRK"): String {
        val cleanPrefix = normalizeCode(prefix).filter { it != '-' }.ifBlank { "TRK" }.take(6)
        fun chunk(len: Int): String = buildString(len) {
            repeat(len) { append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]) }
        }
        return "$cleanPrefix-${chunk(4)}-${chunk(4)}"
    }

    fun computeExpiresAtMs(existingExpiresAtMs: Long, durationDays: Int, nowMs: Long): Long {
        if (existingExpiresAtMs > 0L) return existingExpiresAtMs
        val safeDays = durationDays.coerceIn(1, 3650)
        return nowMs + safeDays.toLong() * DAY_MS
    }

    fun isExpired(expiresAtMs: Long, nowMs: Long): Boolean =
        expiresAtMs > 0L && nowMs > expiresAtMs

    fun remainingDays(expiresAtMs: Long, nowMs: Long): Int {
        if (expiresAtMs <= 0L) return 0
        val diff = expiresAtMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + DAY_MS - 1L) / DAY_MS).toInt()
    }

    val ALL_PLATFORMS = listOf("apk", "web", "exe")

    fun normalizePlatforms(raw: List<String>): List<String> {
        val cleaned = raw.map { it.trim().lowercase() }
            .filter { it in ALL_PLATFORMS }
            .distinct()
        return cleaned.ifEmpty { listOf("apk", "web") }
    }

    fun isPlatformAllowed(allowedPlatforms: List<String>, platform: String): Boolean {
        if (allowedPlatforms.isEmpty()) return true
        val target = platform.trim().lowercase()
        return allowedPlatforms.any { it.trim().lowercase() == target }
    }
}

/**
 * Firebase-backed Activation Code & Tamper Telemetry repository.
 * Reuses the app's existing Firestore database (`R.string.firestore_database_id`),
 * Google Sign-In Admin verification, and `banList` permanent IP/device locking.
 */
class ActivationRepository(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) null
            else {
                val dbId = context.getString(R.string.firestore_database_id).trim()
                if (dbId.isNotEmpty() && dbId != "(default)") {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
            }
        }.getOrNull()
    }

    private val auth: FirebaseAuth? by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAuth.getInstance()
        }.getOrNull()
    }

    private fun getOrCreateVaultKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return@runCatching it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        gen.generateKey()
    }.getOrNull()

    private fun encryptVaultString(plain: String): String {
        if (plain.isBlank()) return ""
        val key = getOrCreateVaultKey() ?: return plain
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
            "$VAULT_PREFIX$ivB64:$ctB64"
        }.getOrDefault(plain)
    }

    private fun decryptVaultString(stored: String): String {
        if (stored.isBlank()) return ""
        if (!stored.startsWith(VAULT_PREFIX)) return stored
        val key = getOrCreateVaultKey() ?: return ""
        return runCatching {
            val parts = stored.removePrefix(VAULT_PREFIX).split(":", limit = 2)
            if (parts.size != 2) return@runCatching ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun computeCacheSeal(code: String, expiresAtMs: Long, lastVerifiedMs: Long): String {
        return AdminControllerRepository.sha256Hex("ta4_vault|$code|$expiresAtMs|$lastVerifiedMs")
    }

    private fun saveVerifiedCode(code: String, expiresAtMs: Long) {
        val verifiedAt = System.currentTimeMillis()
        val seal = computeCacheSeal(code, expiresAtMs, verifiedAt)
        prefs.edit()
            .putString(KEY_SAVED_CODE, encryptVaultString(code))
            .putLong(KEY_EXPIRES_AT_MS, expiresAtMs)
            .putLong(KEY_LAST_VERIFIED_AT_MS, verifiedAt)
            .putString(KEY_CACHE_SEAL, encryptVaultString(seal))
            .apply()
    }

    fun clearSavedCode() {
        prefs.edit()
            .remove(KEY_SAVED_CODE)
            .remove(KEY_EXPIRES_AT_MS)
            .remove(KEY_LAST_VERIFIED_AT_MS)
            .remove(KEY_CACHE_SEAL)
            .apply()
    }

    /** Logs out the current activation session without triggering any ban or strike. */
    fun logoutSession() {
        clearSavedCode()
    }

    /**
     * Returns the previously server-verified session if intact (Keystore seal valid,
     * clock not rolled back, not locally locked, and not expired). Keeps the user
     * logged in permanently until they log out or the code expires.
     */
    fun cachedActiveSession(nowMs: Long = System.currentTimeMillis()): ActivationAccessState.Allowed? {
        if (isLocallyLocked()) return null
        val cachedCode = ActivationCodeRules.normalizeCode(savedCode())
        if (!ActivationCodeRules.isValidCodeFormat(cachedCode)) return null
        val lastVerifiedMs = prefs.getLong(KEY_LAST_VERIFIED_AT_MS, 0L)
        val cachedExpiryMs = prefs.getLong(KEY_EXPIRES_AT_MS, 0L)
        val storedSeal = decryptVaultString(prefs.getString(KEY_CACHE_SEAL, "").orEmpty())
        val expectedSeal = computeCacheSeal(cachedCode, cachedExpiryMs, lastVerifiedMs)
        val sealValid = storedSeal.isNotBlank() && storedSeal == expectedSeal
        val clockValid = lastVerifiedMs > 0L && nowMs >= lastVerifiedMs
        val notExpired = !ActivationCodeRules.isExpired(cachedExpiryMs, nowMs)
        return if (sealValid && clockValid && notExpired) {
            ActivationAccessState.Allowed(
                reason = "PERSISTENT_SESSION",
                code = cachedCode,
                expiresAtMs = cachedExpiryMs
            )
        } else {
            null
        }
    }

    fun savedCode(): String = decryptVaultString(prefs.getString(KEY_SAVED_CODE, "").orEmpty())

    fun savedNickname(): String = prefs.getString(KEY_SAVED_NICKNAME, "").orEmpty()

    fun saveNickname(nickname: String) {
        val clean = nickname.trim().take(60)
        prefs.edit().putString(KEY_SAVED_NICKNAME, clean).apply()
    }

    fun wrongAttemptsCount(): Int = prefs.getInt(KEY_WRONG_ATTEMPTS, 0)

    fun isLocallyLocked(): Boolean = prefs.getBoolean(KEY_PERM_LOCKED_LOCAL, false)

    fun clearLocalLock() {
        prefs.edit()
            .putBoolean(KEY_PERM_LOCKED_LOCAL, false)
            .putInt(KEY_WRONG_ATTEMPTS, 0)
            .remove(KEY_PERM_LOCK_REASON)
            .apply()
    }

    private suspend fun recordWrongAttemptAndMaybeLock(
        adminRepo: AdminControllerRepository,
        reason: String,
        nickname: String,
        deviceId: String,
        ipAddress: String,
        deviceInfo: String
    ): Pair<Int, Boolean> {
        val nextCount = wrongAttemptsCount() + 1
        val locked = nextCount >= MAX_WRONG_ATTEMPTS
        val lockReason = "Permanent block after $nextCount wrong activation codes ($reason)."
        prefs.edit()
            .putInt(KEY_WRONG_ATTEMPTS, nextCount)
            .putBoolean(KEY_PERM_LOCKED_LOCAL, locked)
            .apply {
                if (locked) putString(KEY_PERM_LOCK_REASON, encryptVaultString(lockReason))
            }
            .apply()
        val alertTag = if (locked) "ACTIVATION_LOCKED_2_STRIKES" else "ACTIVATION_WRONG_ATTEMPT_1"
        val detail = buildString {
            append("Nickname=${nickname.ifBlank { "User" }} | ")
            append("Attempt=$nextCount/$MAX_WRONG_ATTEMPTS | ")
            append("Reason=$reason | ")
            append("OpenedAt=${java.text.SimpleDateFormat("dd MMM yyyy hh:mm:ss a", java.util.Locale.getDefault()).format(java.util.Date())}")
        }
        reportTamperAlertSync(context, reason = alertTag, detail = detail, maxWaitMs = 1000L)
        if (locked) {
            writeAutoStrikeBans(
                deviceId = deviceId,
                ipAddress = ipAddress,
                reason = lockReason,
                deviceInfo = deviceInfo
            )
        }
        return nextCount to locked
    }

    private suspend fun writeAutoStrikeBans(
        deviceId: String,
        ipAddress: String,
        reason: String,
        deviceInfo: String
    ) {
        val db = firestore ?: return
        val safeReason = if (reason.startsWith("Permanent block after ")) {
            reason.take(240)
        } else {
            "Permanent block after 2 wrong activation codes ($reason).".take(240)
        }
        if (deviceId.isNotBlank() && !deviceId.equals("unknown", ignoreCase = true)) {
            val devKey = AdminControllerRepository.computeBanKey("DEVICE", deviceId)
            val payload = hashMapOf<String, Any>(
                "banType" to "DEVICE",
                "targetValue" to deviceId.take(128),
                "active" to true,
                "reason" to safeReason,
                "deviceInfo" to deviceInfo.take(200),
                "bannedByUid" to "AUTO_2_STRIKE",
                "createdAt" to FieldValue.serverTimestamp()
            )
            runCatching { db.collection("banList").document(devKey).set(payload).await() }
        }
        if (ipAddress.isNotBlank() && !ipAddress.equals("unknown", ignoreCase = true)) {
            val ipKey = AdminControllerRepository.computeBanKey("IP", ipAddress)
            val payload = hashMapOf<String, Any>(
                "banType" to "IP",
                "targetValue" to ipAddress.take(128),
                "active" to true,
                "reason" to safeReason,
                "deviceInfo" to deviceInfo.take(200),
                "bannedByUid" to "AUTO_2_STRIKE",
                "createdAt" to FieldValue.serverTimestamp()
            )
            runCatching { db.collection("banList").document(ipKey).set(payload).await() }
        }
    }

    suspend fun checkStartupAccess(adminRepo: AdminControllerRepository): ActivationAccessState {
        // 1. Permanent IP/Device Ban check ALWAYS runs first (persists across uninstall/reinstall).
        val banStatus = adminRepo.checkCurrentClientBan()
        if (banStatus.isBanned) {
            clearSavedCode()
            return ActivationAccessState.BlockedBan(banStatus)
        }
        if (banStatus.wasUnblockedByAdmin && isLocallyLocked()) {
            clearLocalLock()
        }

        // 2. Verified Master Admin Google Sign-In bypasses activation & VPN gate to manage codes & bans.
        if (adminRepo.currentAdminEmail() != null && adminRepo.verifyCurrentSessionWithFirebase()) {
            return ActivationAccessState.Allowed(reason = "ADMIN_VERIFIED")
        }

        val deviceId = adminRepo.getOrCreateDeviceId()
        val ipAddress = banStatus.ipAddress
        val deviceInfo = adminRepo.getDeviceInfo().take(200)

        // 3. Enforce permanent 2-strike local lock until Admin unblocks via banList clear or code reset.
        if (isLocallyLocked()) {
            clearSavedCode()
            return ActivationAccessState.BlockedBan(
                ClientBanStatus(
                    isBanned = true,
                    banType = "DEVICE_2_STRIKE",
                    ipAddress = ipAddress,
                    deviceId = deviceId,
                    reason = decryptVaultString(
                        prefs.getString(KEY_PERM_LOCK_REASON, "").orEmpty()
                    ).ifBlank {
                        "Permanently blocked after 2 wrong activation codes. Contact Admin to unblock."
                    }
                )
            )
        }

        // 4. Live VPN / Proxy / Tunnel guard: blocks while VPN is active & alerts Admin (non-permanent).
        if (com.example.security.WorkerSecurityClient.isLocalVpnTransportActive(context)) {
            reportTamperAlertSync(
                context = context,
                reason = "VPN_ACTIVE_ALERT",
                detail = "VPN/DNS tunnel active (e.g. VPN, 1.1.1.1, or AdGuard) — access blocked until disconnected.",
                maxWaitMs = 900L
            )
            return ActivationAccessState.VpnBlocked(
                ipAddress = ipAddress,
                deviceId = deviceId,
                deviceInfo = deviceInfo
            )
        }

        val cachedCode = ActivationCodeRules.normalizeCode(savedCode())
        if (cachedCode.isBlank()) {
            return ActivationAccessState.RequiresActivation(
                errorMessage = null,
                deviceId = deviceId,
                ipAddress = ipAddress,
                attemptsUsed = wrongAttemptsCount(),
                maxAttempts = MAX_WRONG_ATTEMPTS
            )
        }

        val db = firestore ?: return cachedActiveSession()
            ?: ActivationAccessState.RequiresActivation(
                errorMessage = "Firebase connection unavailable. Please check internet and retry.",
                deviceId = deviceId,
                ipAddress = ipAddress
            )

        val deviceHash = AdminControllerRepository.sha256Hex(adminRepo.getDeviceFingerprint())
        val nowMs = System.currentTimeMillis()
        return try {
            val snap = db.collection(COLLECTION_CODES).document(cachedCode).get().await()
            if (!snap.exists()) {
                clearSavedCode()
                return ActivationAccessState.RequiresActivation(
                    errorMessage = "Activation code is no longer valid. Enter a valid code.",
                    deviceId = deviceId,
                    ipAddress = ipAddress
                )
            }
            val record = snap.toActivationRecord()
            when {
                !record.active -> {
                    clearSavedCode()
                    ActivationAccessState.RequiresActivation(
                        errorMessage = "This activation code has been disabled by Admin.",
                        deviceId = deviceId,
                        ipAddress = ipAddress
                    )
                }
                ActivationCodeRules.isExpired(record.expiresAtMs, nowMs) -> {
                    clearSavedCode()
                    ActivationAccessState.RequiresActivation(
                        errorMessage = "This activation code has expired. Request a new code.",
                        deviceId = deviceId,
                        ipAddress = ipAddress
                    )
                }
                !ActivationCodeRules.isPlatformAllowed(record.allowedPlatforms, "apk") -> {
                    clearSavedCode()
                    ActivationAccessState.RequiresActivation(
                        errorMessage = "This activation code is not enabled for Android APK.",
                        deviceId = deviceId,
                        ipAddress = ipAddress
                    )
                }
                deviceHash !in record.deviceHashes -> {
                    clearSavedCode()
                    ActivationAccessState.RequiresActivation(
                        errorMessage = "This device was removed from the activation code.",
                        deviceId = deviceId,
                        ipAddress = ipAddress
                    )
                }
                else -> {
                    saveVerifiedCode(record.code, record.expiresAtMs)
                    ActivationAccessState.Allowed(
                        reason = "CODE_VERIFIED",
                        code = record.code,
                        expiresAtMs = record.expiresAtMs
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Stay logged in until expiry or explicit logout whenever the sealed cache is intact and clock wasn't rolled back.
            cachedActiveSession(nowMs)
                ?: ActivationAccessState.RequiresActivation(
                    errorMessage = "Could not verify activation code. Check internet and retry.",
                    deviceId = deviceId,
                    ipAddress = ipAddress
                )
        }
    }

    suspend fun redeemActivationCode(
        rawCode: String,
        adminRepo: AdminControllerRepository,
        nickname: String = ""
    ): Result<ActivationAccessState.Allowed> {
        val code = ActivationCodeRules.normalizeCode(rawCode)
        if (!ActivationCodeRules.isValidCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("Enter a valid activation code."))
        }

        val banStatus = adminRepo.checkCurrentClientBan()
        if (banStatus.isBanned) {
            return Result.failure(SecurityException("This device or IP address is permanently restricted by Admin."))
        }

        if (isLocallyLocked()) {
            return Result.failure(
                SecurityException("Permanently blocked after $MAX_WRONG_ATTEMPTS wrong activation codes. Contact Admin to unblock.")
            )
        }

        val cleanNick = nickname.trim().ifBlank { savedNickname().ifBlank { "User" } }.take(60)
        saveNickname(cleanNick)

        // Block while VPN is active & alert Admin (non-permanent)
        if (com.example.security.WorkerSecurityClient.isLocalVpnTransportActive(context)) {
            reportTamperAlertSync(
                context = context,
                reason = "VPN_ACTIVE_ALERT",
                detail = "Activation attempted while VPN/DNS tunnel was active (Nickname=$cleanNick).",
                maxWaitMs = 900L
            )
            return Result.failure(
                IllegalStateException("VPN or tunnel detected (e.g. VPN, 1.1.1.1, AdGuard). Turn it off and try again. Admin has been alerted.")
            )
        }

        // Unified direct Firestore atomic transaction redemption across APK & Web
        val db = firestore ?: return Result.failure(
            IllegalStateException("Firebase connection unavailable. Check your internet connection and retry.")
        )
        val deviceId = adminRepo.getOrCreateDeviceId()
        val ipAddress = banStatus.ipAddress.ifBlank { "unknown" }
        val ipHash = AdminControllerRepository.sha256Hex(ipAddress)
        val deviceInfo = adminRepo.getDeviceInfo().take(200)
        val deviceHash = AdminControllerRepository.sha256Hex(adminRepo.getDeviceFingerprint())
        val nowMs = System.currentTimeMillis()
        val summary = "$cleanNick | $deviceInfo | apk | ${java.text.SimpleDateFormat("dd MMM", java.util.Locale.getDefault()).format(java.util.Date(nowMs))}".take(180)

        val outcome = try {
            db.runTransaction { txn ->
                val ref = db.collection(COLLECTION_CODES).document(code)
                val snap = txn.get(ref)
                if (!snap.exists()) {
                    return@runTransaction RedeemTxOutcome.Strike("INVALID_CODE", "Activation code not found.")
                }
                val rec = snap.toActivationRecord()
                if (!rec.active) {
                    return@runTransaction RedeemTxOutcome.Strike("CODE_DISABLED", "This activation code has been disabled by Admin.")
                }
                if (ActivationCodeRules.isExpired(rec.expiresAtMs, nowMs)) {
                    return@runTransaction RedeemTxOutcome.Strike("CODE_EXPIRED", "This activation code has expired.")
                }
                if (!ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, "apk")) {
                    return@runTransaction RedeemTxOutcome.PlatformDenied(
                        "This activation code is not enabled for Android APK. Contact Admin to allow APK access."
                    )
                }
                val alreadyBound = deviceHash in rec.deviceHashes
                if (!alreadyBound && rec.deviceHashes.size >= rec.maxDevices) {
                    return@runTransaction RedeemTxOutcome.Strike(
                        "DEVICE_LIMIT_REACHED",
                        "Maximum device limit (${rec.maxDevices}) reached for this activation code."
                    )
                }
                val nextHashes = if (alreadyBound) rec.deviceHashes else rec.deviceHashes + deviceHash
                val nextSummaries = if (alreadyBound) rec.deviceSummaries else rec.deviceSummaries + summary
                val nextExpiry = ActivationCodeRules.computeExpiresAtMs(rec.expiresAtMs, rec.durationDays, nowMs)
                txn.update(
                    ref,
                    mapOf(
                        "deviceHashes" to nextHashes,
                        "deviceSummaries" to nextSummaries,
                        "usedDeviceCount" to nextHashes.size,
                        "expiresAtMs" to nextExpiry,
                        "lastDeviceInfo" to deviceInfo,
                        "lastIpHash" to ipHash,
                        "lastNickname" to cleanNick,
                        "lastPlatform" to "apk",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                RedeemTxOutcome.Ok(nextExpiry)
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(
                IllegalStateException(e.localizedMessage ?: "Could not verify activation code. Check internet and retry.")
            )
        }

        return when (outcome) {
            is RedeemTxOutcome.Ok -> {
                clearLocalLock()
                saveVerifiedCode(code, outcome.expiresAtMs)
                Result.success(
                    ActivationAccessState.Allowed(
                        reason = "CODE_VERIFIED",
                        code = code,
                        expiresAtMs = outcome.expiresAtMs
                    )
                )
            }
            is RedeemTxOutcome.PlatformDenied -> {
                reportTamperAlertSync(
                    context = context,
                    reason = "PLATFORM_NOT_ALLOWED",
                    detail = "Nickname=$cleanNick | Code=$code | Platform=apk | Denied by allowedPlatforms",
                    maxWaitMs = 900L
                )
                Result.failure(IllegalStateException(outcome.message))
            }
            is RedeemTxOutcome.Strike -> {
                val (attempts, locked) = recordWrongAttemptAndMaybeLock(
                    adminRepo = adminRepo,
                    reason = outcome.reason,
                    nickname = cleanNick,
                    deviceId = deviceId,
                    ipAddress = ipAddress,
                    deviceInfo = deviceInfo
                )
                if (locked) {
                    Result.failure(
                        SecurityException("Maximum failed attempts ($MAX_WRONG_ATTEMPTS) reached. Permanently blocked.")
                    )
                } else {
                    val left = (MAX_WRONG_ATTEMPTS - attempts).coerceAtLeast(0)
                    Result.failure(
                        IllegalArgumentException("${outcome.message} $left attempt(s) remaining before permanent block.")
                    )
                }
            }
        }
    }

    suspend fun createActivationCode(
        label: String,
        maxDevices: Int,
        durationDays: Int,
        customCode: String = "",
        allowedPlatforms: List<String> = listOf("apk", "web"),
        startExpiryImmediately: Boolean = false
    ): Result<ActivationCodeRecord> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val user = requireNotNull(auth?.currentUser) { "Master Admin Google Sign-In required." }
            val uid = user.uid
            val safeLabel = label.trim().ifBlank { "Customer License" }.take(120)
            val safeMax = maxDevices.coerceIn(1, 100)
            val safeDays = durationDays.coerceIn(1, 3650)
            val safePlatforms = ActivationCodeRules.normalizePlatforms(allowedPlatforms)
            val normalizedCustom = ActivationCodeRules.normalizeCode(customCode)
            val code = if (ActivationCodeRules.isValidCodeFormat(normalizedCustom)) {
                normalizedCustom
            } else {
                val prefix = customCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(6).ifBlank { "TA4" }
                ActivationCodeRules.generateCode(prefix)
            }
            val nowMs = System.currentTimeMillis()
            val expiresAtMs = if (startExpiryImmediately) {
                ActivationCodeRules.computeExpiresAtMs(0L, safeDays, nowMs)
            } else {
                0L
            }
            val payload = hashMapOf<String, Any>(
                "code" to code,
                "label" to safeLabel,
                "active" to true,
                "maxDevices" to safeMax,
                "usedDeviceCount" to 0,
                "deviceHashes" to emptyList<String>(),
                "deviceSummaries" to emptyList<String>(),
                "allowedPlatforms" to safePlatforms,
                "durationDays" to safeDays,
                "expiresAtMs" to expiresAtMs,
                "lastDeviceInfo" to "",
                "lastIpHash" to "",
                "lastNickname" to "",
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_CODES).document(code).set(payload).await()
            Result.success(
                ActivationCodeRecord(
                    code = code,
                    label = safeLabel,
                    active = true,
                    maxDevices = safeMax,
                    usedDeviceCount = 0,
                    deviceHashes = emptyList(),
                    deviceSummaries = emptyList(),
                    allowedPlatforms = safePlatforms,
                    durationDays = safeDays,
                    expiresAtMs = expiresAtMs,
                    createdByUid = uid,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listActivationCodes(limitCount: Long = 80): Result<List<ActivationCodeRecord>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val snap = db.collection(COLLECTION_CODES)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            Result.success(snap.documents.map { it.toActivationRecord() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeActivationCodes(limitCount: Long = 80): Flow<List<ActivationCodeRecord>> = callbackFlow {
        val db = firestore ?: run {
            close()
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_CODES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                trySend(snap.documents.map { it.toActivationRecord() })
            }
        awaitClose { reg.remove() }
    }

    fun observeTamperAlerts(limitCount: Long = 80): Flow<List<TamperAlertRecord>> = callbackFlow {
        val db = firestore ?: run {
            close()
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_TAMPER_ALERTS)
            .orderBy("reportedAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                val list = snap.documents.map { doc ->
                    val ts = doc.getTimestamp("reportedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    TamperAlertRecord(
                        alertId = doc.id,
                        deviceId = doc.getString("deviceId").orEmpty(),
                        deviceHash = doc.getString("deviceHash").orEmpty(),
                        ipAddress = doc.getString("ipAddress").orEmpty(),
                        ipHash = doc.getString("ipHash").orEmpty(),
                        reason = doc.getString("reason").orEmpty(),
                        detail = doc.getString("detail").orEmpty(),
                        deviceInfo = doc.getString("deviceInfo").orEmpty(),
                        platform = doc.getString("platform").orEmpty().ifBlank { "android" },
                        appVersion = doc.getString("appVersion").orEmpty(),
                        reportedAtMs = ts?.toDate()?.time ?: 0L
                    )
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Real-time watcher for the currently active code on this APK device.
     * Immediately emits RequiresActivation if Admin disables, deletes, removes APK permission,
     * expires, or revokes this device from either APK or Web Admin Panel.
     */
    fun observeActiveCodeStatus(
        codeId: String,
        adminRepo: AdminControllerRepository
    ): Flow<ActivationAccessState?> = callbackFlow {
        val cleanCode = ActivationCodeRules.normalizeCode(codeId)
        val db = firestore
        if (db == null || cleanCode.isBlank()) {
            close()
            return@callbackFlow
        }
        val deviceHash = AdminControllerRepository.sha256Hex(adminRepo.getDeviceFingerprint())
        val deviceId = adminRepo.getOrCreateDeviceId()
        val reg = db.collection(COLLECTION_CODES).document(cleanCode)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                if (snap == null || !snap.exists()) {
                    clearSavedCode()
                    trySend(
                        ActivationAccessState.RequiresActivation(
                            errorMessage = "Activation code was removed by Admin.",
                            deviceId = deviceId
                        )
                    )
                    return@addSnapshotListener
                }
                val rec = snap.toActivationRecord()
                val nowMs = System.currentTimeMillis()
                when {
                    !rec.active -> {
                        clearSavedCode()
                        trySend(
                            ActivationAccessState.RequiresActivation(
                                errorMessage = "This activation code has been disabled by Admin.",
                                deviceId = deviceId
                            )
                        )
                    }
                    ActivationCodeRules.isExpired(rec.expiresAtMs, nowMs) -> {
                        clearSavedCode()
                        trySend(
                            ActivationAccessState.RequiresActivation(
                                errorMessage = "This activation code has expired.",
                                deviceId = deviceId
                            )
                        )
                    }
                    !ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, "apk") -> {
                        clearSavedCode()
                        trySend(
                            ActivationAccessState.RequiresActivation(
                                errorMessage = "Android APK access was disabled for this activation code.",
                                deviceId = deviceId
                            )
                        )
                    }
                    deviceHash !in rec.deviceHashes -> {
                        clearSavedCode()
                        trySend(
                            ActivationAccessState.RequiresActivation(
                                errorMessage = "This device was removed from the activation code by Admin.",
                                deviceId = deviceId
                            )
                        )
                    }
                    else -> trySend(null)
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun toggleActivationCode(codeId: String, active: Boolean): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_CODES).document(codeId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateActivationCodePlatforms(codeId: String, platforms: List<String>): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val safePlatforms = ActivationCodeRules.normalizePlatforms(platforms)
            db.collection(COLLECTION_CODES).document(codeId)
                .update(
                    mapOf(
                        "allowedPlatforms" to safePlatforms,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun extendActivationCodeExpiry(codeId: String, addDays: Int): Result<Long> {
        val safeAdd = addDays.coerceIn(1, 365)
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val nextExpiry = db.runTransaction { txn ->
                val ref = db.collection(COLLECTION_CODES).document(codeId)
                val snap = txn.get(ref)
                if (!snap.exists()) error("Activation code not found.")
                val rec = snap.toActivationRecord()
                val nowMs = System.currentTimeMillis()
                val nextMs = if (rec.expiresAtMs > 0L) {
                    maxOf(nowMs, rec.expiresAtMs) + safeAdd.toLong() * 86_400_000L
                } else {
                    0L
                }
                val nextDays = (rec.durationDays + safeAdd).coerceIn(1, 3650)
                txn.update(
                    ref,
                    mapOf(
                        "durationDays" to nextDays,
                        "expiresAtMs" to nextMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                nextMs
            }.await()
            Result.success(nextExpiry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateActivationCodeMaxDevices(codeId: String, requestedMax: Int): Result<Int> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val applied = db.runTransaction { txn ->
                val ref = db.collection(COLLECTION_CODES).document(codeId)
                val snap = txn.get(ref)
                if (!snap.exists()) error("Activation code not found.")
                val rec = snap.toActivationRecord()
                val minAllowed = maxOf(1, rec.deviceHashes.size)
                val nextMax = requestedMax.coerceIn(minAllowed, 100)
                txn.update(
                    ref,
                    mapOf(
                        "maxDevices" to nextMax,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                nextMax
            }.await()
            Result.success(applied)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resetActivationCodeTimer(codeId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_CODES).document(codeId)
                .update(
                    mapOf(
                        "expiresAtMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun disableExpiredActivationCodes(codes: List<ActivationCodeRecord>): Result<Int> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val nowMs = System.currentTimeMillis()
            val targets = codes.filter { it.active && ActivationCodeRules.isExpired(it.expiresAtMs, nowMs) }
            if (targets.isEmpty()) return Result.success(0)
            var count = 0
            targets.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { rec ->
                    batch.update(
                        db.collection(COLLECTION_CODES).document(rec.code),
                        mapOf(
                            "active" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeDeviceFromCode(codeId: String, deviceHash: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.runTransaction { txn ->
                val ref = db.collection(COLLECTION_CODES).document(codeId)
                val snap = txn.get(ref)
                if (!snap.exists()) return@runTransaction
                @Suppress("UNCHECKED_CAST")
                val hashes = (snap.get("deviceHashes") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val idx = hashes.indexOf(deviceHash)
                if (idx < 0) return@runTransaction
                val updatedHashes = hashes.toMutableList().apply { removeAt(idx) }
                @Suppress("UNCHECKED_CAST")
                val summaries = (snap.get("deviceSummaries") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableList()
                    ?: mutableListOf()
                if (idx < summaries.size) summaries.removeAt(idx)
                txn.update(
                    ref,
                    mapOf(
                        "deviceHashes" to updatedHashes,
                        "deviceSummaries" to summaries,
                        "usedDeviceCount" to updatedHashes.size,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteActivationCode(codeId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_CODES).document(codeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchTamperAlerts(limitCount: Long = 50): Result<List<TamperAlertRecord>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val snap = db.collection(COLLECTION_TAMPER_ALERTS)
                .orderBy("reportedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            val list = snap.documents.map { doc ->
                val ts = doc.getTimestamp("reportedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                TamperAlertRecord(
                    alertId = doc.id,
                    deviceId = doc.getString("deviceId").orEmpty(),
                    deviceHash = doc.getString("deviceHash").orEmpty(),
                    ipAddress = doc.getString("ipAddress").orEmpty(),
                    ipHash = doc.getString("ipHash").orEmpty(),
                    reason = doc.getString("reason").orEmpty(),
                    detail = doc.getString("detail").orEmpty(),
                    deviceInfo = doc.getString("deviceInfo").orEmpty(),
                    platform = doc.getString("platform").orEmpty().ifBlank { "android" },
                    appVersion = doc.getString("appVersion").orEmpty(),
                    reportedAtMs = ts?.toDate()?.time ?: 0L
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTamperAlert(alertId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_TAMPER_ALERTS).document(alertId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toActivationRecord(): ActivationCodeRecord {
        @Suppress("UNCHECKED_CAST")
        val hashes = (get("deviceHashes") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val summaries = (get("deviceSummaries") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        @Suppress("UNCHECKED_CAST")
        val rawPlatforms = (get("allowedPlatforms") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val allowedPlatforms = if (rawPlatforms.isEmpty()) listOf("apk", "web") else ActivationCodeRules.normalizePlatforms(rawPlatforms)
        val createdTs = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return ActivationCodeRecord(
            code = getString("code").orEmpty().ifBlank { id },
            label = getString("label").orEmpty(),
            active = getBoolean("active") ?: true,
            maxDevices = (getLong("maxDevices") ?: 1L).toInt().coerceIn(1, 100),
            usedDeviceCount = (getLong("usedDeviceCount") ?: hashes.size.toLong()).toInt(),
            deviceHashes = hashes,
            deviceSummaries = summaries,
            allowedPlatforms = allowedPlatforms,
            lastPlatform = getString("lastPlatform").orEmpty(),
            durationDays = (getLong("durationDays") ?: 30L).toInt().coerceIn(1, 3650),
            expiresAtMs = getLong("expiresAtMs") ?: 0L,
            lastDeviceInfo = getString("lastDeviceInfo").orEmpty(),
            lastIpHash = getString("lastIpHash").orEmpty(),
            lastNickname = getString("lastNickname").orEmpty(),
            createdByUid = getString("createdByUid").orEmpty(),
            createdAtMs = createdTs?.toDate()?.time ?: 0L,
            updatedAtMs = updatedTs?.toDate()?.time ?: 0L
        )
    }

    companion object {
        private const val PREFS_NAME = "trick_activation_prefs"
        private const val KEY_SAVED_CODE = "saved_activation_code"
        private const val KEY_SAVED_NICKNAME = "saved_user_nickname"
        private const val KEY_EXPIRES_AT_MS = "saved_expires_at_ms"
        private const val KEY_LAST_VERIFIED_AT_MS = "saved_last_verified_at_ms"
        private const val KEY_CACHE_SEAL = "saved_cache_seal_v1"
        private const val KEY_WRONG_ATTEMPTS = "activation_wrong_attempts"
        private const val KEY_PERM_LOCKED_LOCAL = "activation_perm_locked_local"
        private const val KEY_PERM_LOCK_REASON = "activation_perm_lock_reason"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "tricka4if_activation_vault_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VAULT_PREFIX = "enc_v1:"
        const val MAX_WRONG_ATTEMPTS = 2
        const val COLLECTION_CODES = "activationCodes"
        const val COLLECTION_TAMPER_ALERTS = "tamperAlerts"

        /**
         * Best-effort synchronous tamper alert dispatch called before AntiTamperGuard terminates
         * a modified/hooked session so the Admin Panel captures the Device ID & IP permanently.
         */
        fun reportTamperAlertSync(
            context: Context,
            reason: String,
            detail: String = "",
            maxWaitMs: Long = 1600L
        ) {
            val latch = CountDownLatch(1)
            Thread {
                try {
                    if (FirebaseApp.getApps(context).isEmpty()) return@Thread
                    val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
                    val db = if (dbId.isNotEmpty() && dbId != "(default)") {
                        FirebaseFirestore.getInstance(dbId)
                    } else {
                        FirebaseFirestore.getInstance()
                    }
                    val adminPrefs = context.getSharedPreferences("tricka4if_admin_prefs", Context.MODE_PRIVATE)
                    val androidId = runCatching {
                        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                    }.getOrNull().orEmpty()
                    val deviceId = adminPrefs.getString("device_id", null)
                        ?.takeIf { it.isNotBlank() }
                        ?: androidId.ifBlank { "dev_${UUID.randomUUID().toString().take(16)}" }
                    val fingerprint = listOf(
                        deviceId,
                        Build.MANUFACTURER.orEmpty(),
                        Build.MODEL.orEmpty(),
                        Build.BOARD.orEmpty(),
                        Build.HARDWARE.orEmpty(),
                        Build.FINGERPRINT.orEmpty().take(64)
                    ).joinToString("|").take(250)
                    val deviceHash = AdminControllerRepository.sha256Hex(fingerprint)
                    val ipAddress = fetchPublicIpQuick().ifBlank { "unknown" }.take(64)
                    val ipHash = AdminControllerRepository.sha256Hex(ipAddress)
                    val deviceInfo = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()} (Android ${Build.VERSION.RELEASE.orEmpty()})".trim().take(200)
                    val alertId = "tamper_${System.currentTimeMillis()}_${deviceHash.take(8)}"

                    val payload = hashMapOf<String, Any>(
                        "deviceId" to deviceId.take(128),
                        "deviceHash" to deviceHash,
                        "ipAddress" to ipAddress,
                        "ipHash" to ipHash,
                        "reason" to reason.trim().ifBlank { "TAMPER_DETECTED" }.take(240),
                        "detail" to detail.trim().take(400),
                        "deviceInfo" to deviceInfo,
                        "platform" to "android",
                        "appVersion" to BuildConfig.VERSION_NAME.take(32),
                        "reportedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection(COLLECTION_TAMPER_ALERTS)
                        .document(alertId)
                        .set(payload)
                        .addOnCompleteListener { latch.countDown() }
                    latch.await(maxWaitMs, TimeUnit.MILLISECONDS)
                } catch (_: Throwable) {
                    // Never block termination on network failure.
                } finally {
                    latch.countDown()
                }
            }.apply {
                isDaemon = true
                start()
            }
            runCatching { latch.await(maxWaitMs, TimeUnit.MILLISECONDS) }
        }

        private fun fetchPublicIpQuick(): String {
            return runCatching {
                val conn = (URL("https://api.ipify.org?format=text").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1000
                    readTimeout = 1000
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.bufferedReader().use { it.readLine()?.trim().orEmpty() }
                    } else ""
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault("")
        }
    }
}
