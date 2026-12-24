package com.example.util

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.example.security.PinBiometricLockHelper
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

enum class FamilyProfileId(
    val id: String,
    val label: String,
    val forceHideShorts: Boolean,
    val defaultMood: MoodPreset
) {
    DEFAULT("default", "Default", false, MoodPreset.ALL),
    KIDS("kids", "Kids Safe", true, MoodPreset.COMEDY),
    FOCUS("focus", "Study / Focus", true, MoodPreset.FOCUS);

    companion object {
        fun fromId(raw: String?): FamilyProfileId = entries.firstOrNull { it.id == raw } ?: DEFAULT
    }
}

data class Batch5PrivacySettings(
    val incognitoMode: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val breakReminderMinutes: Int = 0, // 0, 15, 30, 45, 60, 120
    val dailyLimitMinutes: Int = 0, // 0, 30, 60, 120, 180
    val activeProfile: FamilyProfileId = FamilyProfileId.DEFAULT
)

object Batch5PrivacyManager {
    private const val PREFS_NAME = "tricka4if_b5_privacy_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_USAGE_DATE = "usage_date"
    private const val KEY_USAGE_SEC = "usage_sec"

    val BREAK_OPTIONS = listOf(0, 15, 30, 45, 60, 120)
    val DAILY_LIMIT_OPTIONS = listOf(0, 30, 60, 120, 180)

    private val BACKUP_PREF_FILES = listOf(
        "tricka4if_b1_player_prefs_v1",
        "tricka4if_b2_audio_prefs_v1",
        "tricka4if_b3_studio_prefs_v1",
        "tricka4if_b4_prefs_v1",
        PREFS_NAME,
        "tricka4if_b6_player_v1",
        "tricka4if_b7_audio_v1",
        "tricka4if_b8_discovery_v1",
        "tricka4if_b9_library_v1",
        "tricka4if_b10_system_v1"
    )

    private val YT_ID_REGEX = Regex(
        """(?:youtu\.be/|youtube\.com/(?:watch\?[^#\s]*v=|shorts/|embed/|live/))([A-Za-z0-9_-]{11})""",
        RegexOption.IGNORE_CASE
    )
    private val RAW_YT_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

    fun loadSettings(context: Context): Batch5PrivacySettings {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SETTINGS, null) ?: return@runCatching Batch5PrivacySettings()
            val obj = JSONObject(raw)
            val breakMin = obj.optInt("breakReminderMinutes", 0).let { if (it in BREAK_OPTIONS) it else 0 }
            val dailyMin = obj.optInt("dailyLimitMinutes", 0).let { if (it in DAILY_LIMIT_OPTIONS) it else 0 }
            Batch5PrivacySettings(
                incognitoMode = obj.optBoolean("incognitoMode", false),
                biometricLockEnabled = obj.optBoolean("biometricLockEnabled", false),
                flagSecureEnabled = obj.optBoolean("flagSecureEnabled", false),
                breakReminderMinutes = breakMin,
                dailyLimitMinutes = dailyMin,
                activeProfile = FamilyProfileId.fromId(obj.optString("activeProfile", "default"))
            )
        }.getOrDefault(Batch5PrivacySettings())
    }

    fun saveSettings(context: Context, settings: Batch5PrivacySettings) {
        runCatching {
            val obj = JSONObject().apply {
                put("incognitoMode", settings.incognitoMode)
                put("biometricLockEnabled", settings.biometricLockEnabled)
                put("flagSecureEnabled", settings.flagSecureEnabled)
                put("breakReminderMinutes", settings.breakReminderMinutes)
                put("dailyLimitMinutes", settings.dailyLimitMinutes)
                put("activeProfile", settings.activeProfile.id)
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS, obj.toString())
                .apply()
        }
    }

    /** #46 Apply real FLAG_SECURE screenshot & recents protection. */
    fun applyFlagSecure(activity: Activity?, enabled: Boolean) {
        val window = activity?.window ?: return
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** #44 Track real active screen time in SharedPreferences per calendar day. */
    private fun todayKey(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun loadTodayScreenTimeSec(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.getString(KEY_USAGE_DATE, "") == todayKey()) {
            prefs.getInt(KEY_USAGE_SEC, 0).coerceAtLeast(0)
        } else {
            0
        }
    }

    fun addTodayScreenTimeSec(context: Context, deltaSec: Int): Int {
        val next = loadTodayScreenTimeSec(context) + deltaSec.coerceAtLeast(0)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USAGE_DATE, todayKey())
            .putInt(KEY_USAGE_SEC, next)
            .apply()
        return next
    }

    /** #43 Real native BiometricPrompt (API 28+) with graceful device credential fallback. */
    fun promptBiometricAuth(
        activity: Activity,
        title: String = "Unlock TRICK A4IF TUBE",
        subtitle: String = "Confirm fingerprint, face, or device lock",
        onAuthenticated: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!PinBiometricLockHelper.isDeviceCredentialAvailable(activity)) {
            onError("No fingerprint, face, or screen lock is set up on this device.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val builder = BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setSubtitle(subtitle)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }
                val prompt = builder.build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onAuthenticated()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            onError(errString?.toString() ?: "Authentication cancelled.")
                        }
                    }
                )
            }.onFailure { err ->
                onError(err.message ?: "Biometric prompt unavailable.")
            }
        } else {
            onError("Use your device PIN lock (BiometricPrompt requires Android 9+).")
        }
    }

    /** #48 Extract valid 11-char YouTube ID from share intents or deep-link URIs. */
    fun extractSharedYouTubeId(intent: Intent?): String? {
        if (intent == null) return null
        val candidates = mutableListOf<String>()
        if (intent.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { candidates.add(it) }
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.let { candidates.add(it) }
        }
        if (intent.action == Intent.ACTION_VIEW) {
            intent.dataString?.let { candidates.add(it) }
        }
        for (raw in candidates) {
            val trimmed = raw.trim()
            if (RAW_YT_ID_REGEX.matches(trimmed)) return trimmed
            YT_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    /** #47 Export all local Batch 1–10 SharedPreferences groups as a .json backup in Downloads. */
    fun exportBackupJson(context: Context): Result<String> {
        return runCatching {
            val dataObj = JSONObject()
            BACKUP_PREF_FILES.forEach { fileName ->
                val sp = context.applicationContext.getSharedPreferences(fileName, Context.MODE_PRIVATE)
                val mapObj = JSONObject()
                sp.all.forEach { (k, v) ->
                    if (v != null) mapObj.put(k, v)
                }
                if (mapObj.length() > 0) dataObj.put(fileName, mapObj)
            }
            val root = JSONObject().apply {
                put("app", "TRICK_A4IF_TUBE")
                put("schemaVersion", 2)
                put("exportedAt", System.currentTimeMillis())
                put("data", dataObj)
            }
            val bytes = root.toString(2).toByteArray(Charsets.UTF_8)
            val filename = "trick_a4if_tube_backup_${todayKey()}.json"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, filename)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TRICK A4IF TUBE")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.applicationContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create backup file.")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Unable to write backup file.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved $filename to Downloads/TRICK A4IF TUBE"
            } else {
                val dir = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: error("Downloads unavailable.")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, filename)
                FileOutputStream(file).use { it.write(bytes) }
                "Saved backup: ${file.name}"
            }
        }
    }

    /** #47 Safely restore allowlisted SharedPreferences groups from a user-selected JSON backup Uri. */
    fun importBackupJson(context: Context, uri: Uri): Result<String> {
        return runCatching {
            val raw = context.applicationContext.contentResolver.openInputStream(uri)?.use { ins ->
                val text = ins.bufferedReader(Charsets.UTF_8).readText()
                if (text.length > 2_000_000) error("Backup file exceeds 2 MB limit.")
                text
            } ?: error("Could not read selected backup file.")
            val root = JSONObject(raw)
            if (root.optString("app") != "TRICK_A4IF_TUBE") {
                error("Invalid backup file format.")
            }
            val data = root.optJSONObject("data") ?: error("Backup contains no settings data.")
            var restoredGroups = 0
            val allowSet = BACKUP_PREF_FILES.toSet()
            val keys = data.keys()
            while (keys.hasNext()) {
                val prefName = keys.next()
                if (prefName !in allowSet) continue
                val group = data.optJSONObject(prefName) ?: continue
                val editor = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
                val gKeys = group.keys()
                while (gKeys.hasNext()) {
                    val k = gKeys.next()
                    when (val v = group.opt(k)) {
                        is Boolean -> editor.putBoolean(k, v)
                        is Int -> editor.putInt(k, v)
                        is Long -> editor.putLong(k, v)
                        is Double -> editor.putFloat(k, v.toFloat())
                        is String -> editor.putString(k, v)
                    }
                }
                editor.apply()
                restoredGroups++
            }
            if (restoredGroups == 0) error("No recognized settings groups found.")
            "Restored $restoredGroups setting groups."
        }
    }

    fun formatMinutesLabel(min: Int): String = when {
        min <= 0 -> "Off"
        min >= 60 && min % 60 == 0 -> "${min / 60}h"
        else -> "${min}m"
    }
}
