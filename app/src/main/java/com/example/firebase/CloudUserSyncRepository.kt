package com.example.firebase

import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class CloudSyncSnapshot(
    val synced: Boolean,
    val message: String,
    val updatedAtMs: Long = 0L,
    val lastVideoId: String = "",
    val lastPositionSec: Int = 0,
    val autoSponsorSkip: Boolean = false,
    val dataSaverEnabled: Boolean = false,
    val wifiOnlyDownload: Boolean = false,
    val islamicVocalFilter: Boolean = false
)

/**
 * Real Firebase Firestore cross-platform sync (APK <-> Web <-> EXE) for signed-in users.
 * Strictly gated behind Google Sign-In / authenticated FirebaseAuth user (never anonymous auth).
 */
object CloudUserSyncRepository {

    private const val COLLECTION_USERS = "user_sync_profiles"

    private fun resolveDb(): FirebaseFirestore {
        val ctx = FirebaseApp.getInstance().applicationContext
        val dbId = ctx.getString(R.string.firestore_database_id).trim()
        return FirebaseFirestore.getInstance(dbId)
    }

    suspend fun pushSnapshot(
        lastVideoId: String,
        lastPositionSec: Int,
        autoSponsorSkip: Boolean,
        dataSaverEnabled: Boolean,
        wifiOnlyDownload: Boolean,
        islamicVocalFilter: Boolean
    ): CloudSyncSnapshot = withContext(Dispatchers.IO) {
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            ?: return@withContext CloudSyncSnapshot(
                synced = false,
                message = "Sign in with Google first to sync across APK, Web & EXE"
            )
        val now = System.currentTimeMillis()
        val data = mapOf(
            "uid" to user.uid,
            "platform" to "android",
            "lastVideoId" to lastVideoId,
            "lastPositionSec" to lastPositionSec.coerceAtLeast(0),
            "autoSponsorSkip" to autoSponsorSkip,
            "dataSaverEnabled" to dataSaverEnabled,
            "wifiOnlyDownload" to wifiOnlyDownload,
            "islamicVocalFilter" to islamicVocalFilter,
            "updatedAtMs" to now
        )
        runCatching {
            resolveDb()
                .collection(COLLECTION_USERS)
                .document(user.uid)
                .set(data, SetOptions.merge())
                .await()
            CloudSyncSnapshot(
                synced = true,
                message = "Synced to cloud",
                updatedAtMs = now,
                lastVideoId = lastVideoId,
                lastPositionSec = lastPositionSec,
                autoSponsorSkip = autoSponsorSkip,
                dataSaverEnabled = dataSaverEnabled,
                wifiOnlyDownload = wifiOnlyDownload,
                islamicVocalFilter = islamicVocalFilter
            )
        }.getOrElse { err ->
            CloudSyncSnapshot(
                synced = false,
                message = err.message ?: "Cloud sync unavailable right now"
            )
        }
    }

    suspend fun pullSnapshot(): CloudSyncSnapshot = withContext(Dispatchers.IO) {
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            ?: return@withContext CloudSyncSnapshot(
                synced = false,
                message = "Sign in with Google to restore cloud state"
            )
        runCatching {
            val snap = resolveDb()
                .collection(COLLECTION_USERS)
                .document(user.uid)
                .get()
                .await()
            if (!snap.exists()) {
                return@withContext CloudSyncSnapshot(false, "No cloud backup yet")
            }
            CloudSyncSnapshot(
                synced = true,
                message = "Restored from cloud",
                updatedAtMs = snap.getLong("updatedAtMs") ?: 0L,
                lastVideoId = snap.getString("lastVideoId").orEmpty(),
                lastPositionSec = (snap.getLong("lastPositionSec") ?: 0L).toInt(),
                autoSponsorSkip = snap.getBoolean("autoSponsorSkip") ?: false,
                dataSaverEnabled = snap.getBoolean("dataSaverEnabled") ?: false,
                wifiOnlyDownload = snap.getBoolean("wifiOnlyDownload") ?: false,
                islamicVocalFilter = snap.getBoolean("islamicVocalFilter") ?: false
            )
        }.getOrElse { err ->
            CloudSyncSnapshot(false, err.message ?: "Cloud restore failed")
        }
    }
}
