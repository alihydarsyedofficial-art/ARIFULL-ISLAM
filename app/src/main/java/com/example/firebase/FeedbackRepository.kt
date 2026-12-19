package com.example.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserFeedbackRecord(
    val feedbackId: String = "",
    val deviceId: String = "",
    val deviceHash: String = "",
    val nickname: String = "",
    val message: String = "",
    val platform: String = "android",
    val appVersion: String = "",
    val status: String = "OPEN",
    val adminReply: String = "",
    val createdAtMs: Long = 0L,
    val repliedAtMs: Long = 0L
)

/**
 * Feedback box repository backed by `/userFeedback/{feedbackId}`.
 * Regular users store only their own submitted IDs locally and fetch Admin replies via
 * point-`get` (zero scraping of other users' feedback). Master Admin can list, reply, and delete.
 */
class FeedbackRepository(private val context: Context) {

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

    fun getSavedFeedbackIds(): List<String> =
        prefs.getString(KEY_MY_FEEDBACK_IDS, "").orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(30)

    private fun saveMyFeedbackId(id: String) {
        val updated = (getSavedFeedbackIds() + id).distinct().takeLast(30)
        prefs.edit().putString(KEY_MY_FEEDBACK_IDS, updated.joinToString(",")).apply()
    }

    suspend fun submitFeedback(
        adminRepo: AdminControllerRepository,
        nickname: String,
        message: String
    ): Result<UserFeedbackRecord> {
        val cleanMsg = message.trim().take(1000)
        if (cleanMsg.length < 3) {
            return Result.failure(IllegalArgumentException("Please write at least 3 characters."))
        }
        val cleanNick = nickname.trim().ifBlank { "User" }.take(60)
        val db = firestore ?: return Result.failure(IllegalStateException("Firebase connection unavailable."))
        val deviceId = adminRepo.getOrCreateDeviceId().take(128)
        val deviceHash = AdminControllerRepository.sha256Hex(adminRepo.getDeviceFingerprint())
        val feedbackId = "fb_${System.currentTimeMillis()}_${deviceHash.take(10)}"

        val payload = hashMapOf<String, Any>(
            "deviceId" to deviceId,
            "deviceHash" to deviceHash,
            "nickname" to cleanNick,
            "message" to cleanMsg,
            "platform" to "android",
            "appVersion" to BuildConfig.VERSION_NAME.take(32),
            "status" to "OPEN",
            "adminReply" to "",
            "createdAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection(COLLECTION_FEEDBACK).document(feedbackId).set(payload).await()
            saveMyFeedbackId(feedbackId)
            Result.success(
                UserFeedbackRecord(
                    feedbackId = feedbackId,
                    deviceId = deviceId,
                    deviceHash = deviceHash,
                    nickname = cleanNick,
                    message = cleanMsg,
                    platform = "android",
                    appVersion = BuildConfig.VERSION_NAME,
                    status = "OPEN",
                    adminReply = "",
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMyFeedbacks(): List<UserFeedbackRecord> {
        val db = firestore ?: return emptyList()
        val ids = getSavedFeedbackIds().reversed()
        if (ids.isEmpty()) return emptyList()
        val results = mutableListOf<UserFeedbackRecord>()
        for (id in ids) {
            val snap = runCatching {
                db.collection(COLLECTION_FEEDBACK).document(id).get().await()
            }.getOrNull()
            if (snap != null && snap.exists()) {
                results.add(snap.toFeedbackRecord())
            }
        }
        return results
    }

    suspend fun fetchAllFeedbacks(limitCount: Long = 60): Result<List<UserFeedbackRecord>> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            val snap = db.collection(COLLECTION_FEEDBACK)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            Result.success(snap.documents.map { it.toFeedbackRecord() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun replyToFeedback(feedbackId: String, replyText: String): Result<Unit> {
        val cleanReply = replyText.trim().take(1000)
        if (cleanReply.isBlank()) {
            return Result.failure(IllegalArgumentException("Reply cannot be empty."))
        }
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_FEEDBACK)
                .document(feedbackId)
                .update(
                    mapOf(
                        "adminReply" to cleanReply,
                        "status" to "REPLIED",
                        "repliedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteFeedback(feedbackId: String): Result<Unit> {
        return try {
            val db = requireNotNull(firestore) { "Firebase Firestore unavailable." }
            db.collection(COLLECTION_FEEDBACK).document(feedbackId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toFeedbackRecord(): UserFeedbackRecord {
        val createdTs = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val repliedTs = getTimestamp("repliedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return UserFeedbackRecord(
            feedbackId = id,
            deviceId = getString("deviceId").orEmpty(),
            deviceHash = getString("deviceHash").orEmpty(),
            nickname = getString("nickname").orEmpty().ifBlank { "User" },
            message = getString("message").orEmpty(),
            platform = getString("platform").orEmpty().ifBlank { "android" },
            appVersion = getString("appVersion").orEmpty(),
            status = getString("status").orEmpty().ifBlank { "OPEN" },
            adminReply = getString("adminReply").orEmpty(),
            createdAtMs = createdTs?.toDate()?.time ?: 0L,
            repliedAtMs = repliedTs?.toDate()?.time ?: 0L
        )
    }

    companion object {
        private const val PREFS_NAME = "trick_feedback_prefs"
        private const val KEY_MY_FEEDBACK_IDS = "my_feedback_ids"
        const val COLLECTION_FEEDBACK = "userFeedback"
    }
}
