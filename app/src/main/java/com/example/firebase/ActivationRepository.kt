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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    private fun saveVerifiedCode(code: String, expiresAtMs: Long) {
        prefs.edit()
            .putString(KEY_SAVED_CODE, code)
            .putLong(KEY_EXPIRES_AT_MS, expiresAtMs)
            .putLong(KEY_LAST_VERIFIED_AT_MS, System.currentTimeMillis())
            .apply()
    }

    private fun clearSavedCode() {
        prefs.edit()
            .remove(KEY_SAVED_CODE)
            .remove(KEY_EXPIRES_AT_MS)
            .remove(KEY_LAST_VERIFIED_AT_MS)
            .apply()
    }

    fun savedCode(): String = prefs.getString(KEY_SAVED_CODE, "").orEmpty()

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

    private fun recordWrongAttemptAndMaybeLock(
        adminRepo: AdminControllerRepository,
        reason: String,
        nickname: String
    ): Pair<Int, Boolean> {
        val nextCount = wrongAttemptsCount() + 1
        val locked = nextCount >= MAX_WRONG_ATTEMPTS
        val lockReason = "Permanent block after $nextCount wrong activation codes ($reason)."
        prefs.edit()
            .putInt(KEY_WRONG_ATTEMPTS, nextCount)
            .putBoolean(KEY_PERM_LOCKED_LOCAL, locked)
            .apply {
                if (locked) putString(KEY_PERM_LOCK_REASON, lockReason)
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
        return nextCount to locked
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
                    reason = prefs.getString(
                        KEY_PERM_LOCK_REASON,
                        "Permanently blocked after 2 wrong activation codes. Contact Admin to unblock."
                    ).orEmpty()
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

        val db = firestore ?: return ActivationAccessState.RequiresActivation(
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
            // Brief offline grace period ONLY if previously server-verified & unexpired.
            val lastVerifiedMs = prefs.getLong(KEY_LAST_VERIFIED_AT_MS, 0L)
            val cachedExpiryMs = prefs.getLong(KEY_EXPIRES_AT_MS, 0L)
            val withinGrace = lastVerifiedMs > 0L && (nowMs - lastVerifiedMs) <= OFFLINE_GRACE_MS
            val notExpired = !ActivationCodeRules.isExpired(cachedExpiryMs, nowMs)
            if (withinGrace && notExpired) {
                ActivationAccessState.Allowed(
                    reason = "OFFLINE_GRACE",
                    code = cachedCode,
                    expiresAtMs = cachedExpiryMs
                )
            } else {
                ActivationAccessState.RequiresActivation(
                    errorMessage = "Could not verify activation code. Check internet and retry.",
                    deviceId = deviceId,
                    ipAddress = ipAddress
                )
            }
        }
    }

    suspend fun redeemActivationCode(
        rawCode: String,
        adminRepo: AdminControllerRepository,
        nickname: String = ""
    ): Result<ActivationAccessState.Allowed> {
        val code = ActivationCodeRules.normalizeCode(rawCode)
        if (!ActivationCodeRules.isValidCodeFormat(code)) {
            return Result.failure(IllegalArgumentException("Enter a valid activation code (e.g. TRK-ABCD-1234)."))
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

        // Strictly enforce server-side Cloudflare Worker verification (rate-limited, atomic, 2-strike lockout).
        val workerBase = com.example.config.EndpointsConfig.getActiveWorkerUrl(context)
        if (workerBase.isBlank()) {
            return Result.failure(
                IllegalStateException("Activation requires the Cloudflare Worker backend URL configured in Admin Panel.")
            )
        }
        val workerRes = com.example.security.WorkerSecurityClient.redeemCodeViaWorker(
            context = context,
            code = code,
            deviceId = adminRepo.getOrCreateDeviceId(),
            nickname = cleanNick,
            appVersion = BuildConfig.VERSION_NAME
        )
        if (!workerRes.checkedOnline) {
            return Result.failure(
                IllegalStateException("Cannot reach the activation server right now. Check your internet connection and retry.")
            )
        }
        if (workerRes.allowed) {
            clearLocalLock()
            saveVerifiedCode(code, 0L)
            return Result.success(
                ActivationAccessState.Allowed(
                    reason = "WORKER_VERIFIED",
                    code = code,
                    expiresAtMs = 0L
                )
            )
        }
        if (workerRes.reason == "VPN_ACTIVE_BLOCKED" || workerRes.reason == "VPN_BLOCKED") {
            return Result.failure(
                IllegalStateException(
                    workerRes.message.ifBlank { "VPN detected. Turn off VPN and retry. Admin has been alerted." }
                )
            )
        }
        if (workerRes.blocked) {
            prefs.edit()
                .putBoolean(KEY_PERM_LOCKED_LOCAL, true)
                .putInt(KEY_WRONG_ATTEMPTS, MAX_WRONG_ATTEMPTS)
                .putString(KEY_PERM_LOCK_REASON, workerRes.message.ifBlank { "Permanently blocked after 2 wrong codes." })
                .apply()
            return Result.failure(
                SecurityException(
                    workerRes.message.ifBlank { "Maximum failed attempts ($MAX_WRONG_ATTEMPTS) reached. Permanently blocked." }
                )
            )
        }
        return Result.failure(
            IllegalArgumentException(
                workerRes.message.ifBlank { "Invalid activation code. ${MAX_WRONG_ATTEMPTS - workerRes.attemptsUsed} attempt(s) remaining before permanent block." }
            )
        )
    }

    suspend fun createActivationCode(
        label: String,
        maxDevices: Int,
        durationDays: Int,
        customCode: String = "",
        startExpiryImmediately: Boolean = false
    ): Result<ActivationCodeRecord> {
        return try {
            val user = requireNotNull(auth?.currentUser) { "Master Admin Google Sign-In required." }
            val uid = user.uid
            val idToken = requireNotNull(user.getIdToken(false).await()?.token?.takeIf { it.isNotBlank() }) {
                "Could not verify Master Admin session token."
            }
            val safeLabel = label.trim().ifBlank { "Customer License" }.take(120)
            val safeMax = maxDevices.coerceIn(1, 50)
            val safeDays = durationDays.coerceIn(1, 3650)

            // Strictly generate activation codes server-side via Cloudflare Worker CSPRNG (/api/admin/codes).
            val prefix = customCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(6).ifBlank { "TA4" }
            val workerJson = com.example.security.WorkerSecurityClient.createAdminCodeViaWorker(
                context = context,
                idToken = idToken,
                label = safeLabel,
                maxDevices = safeMax,
                durationDays = safeDays,
                prefix = prefix
            ).getOrElse { return Result.failure(it) }

            val code = workerJson.optString("code").trim().uppercase()
            require(code.isNotBlank()) { "Activation server returned an empty code." }
            val nowMs = System.currentTimeMillis()
            val expiresAtMs = if (startExpiryImmediately) {
                ActivationCodeRules.computeExpiresAtMs(0L, safeDays, nowMs)
            } else {
                workerJson.optLong("expiresAtMs", 0L)
            }

            Result.success(
                ActivationCodeRecord(
                    code = code,
                    label = workerJson.optString("label", safeLabel),
                    active = true,
                    maxDevices = workerJson.optInt("maxDevices", safeMax),
                    usedDeviceCount = 0,
                    deviceHashes = emptyList(),
                    deviceSummaries = emptyList(),
                    durationDays = workerJson.optInt("durationDays", safeDays),
                    expiresAtMs = expiresAtMs,
                    createdByUid = uid,
                    createdAtMs = workerJson.optLong("createdAtMs", nowMs),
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
            val user = auth?.currentUser
            val workerBase = com.example.config.EndpointsConfig.getActiveWorkerUrl(context)
            if (workerBase.isNotBlank() && user != null) {
                val idToken = user.getIdToken(false).await()?.token.orEmpty()
                if (idToken.isNotBlank()) {
                    val arr = com.example.security.WorkerSecurityClient
                        .listAdminCodesViaWorker(context, idToken)
                        .getOrElse { return Result.failure(it) }
                    val records = mutableListOf<ActivationCodeRecord>()
                    val maxItems = minOf(arr.length(), limitCount.toInt())
                    for (i in 0 until maxItems) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val boundArr = obj.optJSONArray("boundDeviceHashes")
                        val boundHashes = buildList {
                            if (boundArr != null) {
                                for (j in 0 until boundArr.length()) {
                                    boundArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                                }
                            }
                        }
                        records += ActivationCodeRecord(
                            code = obj.optString("code", obj.optString("id")),
                            label = obj.optString("label", "Issued Code"),
                            active = obj.optString("status", "ACTIVE").equals("ACTIVE", ignoreCase = true),
                            maxDevices = obj.optInt("maxDevices", 1),
                            usedDeviceCount = obj.optInt("usedCount", boundHashes.size),
                            deviceHashes = boundHashes,
                            deviceSummaries = boundHashes.map { "Device ${it.take(8)}" },
                            durationDays = obj.optInt("durationDays", 30),
                            expiresAtMs = obj.optLong("expiresAtMs", 0L),
                            createdByUid = obj.optString("createdByUid"),
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            updatedAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    }
                    return Result.success(records)
                }
            }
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
            val user = auth?.currentUser
            val workerBase = com.example.config.EndpointsConfig.getActiveWorkerUrl(context)
            if (workerBase.isNotBlank() && user != null) {
                val idToken = user.getIdToken(false).await()?.token.orEmpty()
                if (idToken.isNotBlank()) {
                    return com.example.security.WorkerSecurityClient.deleteAdminCodeViaWorker(
                        context = context,
                        idToken = idToken,
                        code = codeId
                    )
                }
            }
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
        private const val KEY_WRONG_ATTEMPTS = "activation_wrong_attempts"
        private const val KEY_PERM_LOCKED_LOCAL = "activation_perm_locked_local"
        private const val KEY_PERM_LOCK_REASON = "activation_perm_lock_reason"
        private const val OFFLINE_GRACE_MS = 24L * 60L * 60L * 1000L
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
