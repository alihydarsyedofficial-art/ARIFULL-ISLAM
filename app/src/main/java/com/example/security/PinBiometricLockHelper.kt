package com.example.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import java.security.MessageDigest

/**
 * Real Android App PIN (salted SHA-256) and device biometric/screen-lock helper.
 * Uses KeyguardManager.createConfirmDeviceCredentialIntent for zero-extra-dependency
 * fingerprint / face / pattern / PIN verification when a device screen lock is enabled.
 */
object PinBiometricLockHelper {

    private const val PREFS_NAME = "tricka4if_app_lock_prefs"
    private const val KEY_PIN_HASH = "salted_pin_sha256"
    private const val KEY_LOCK_ENABLED = "lock_enabled"
    private const val DEFAULT_SALT = "tricka4if_android_pin_v1"

    fun hashPinSalted(pin: String, salt: String = DEFAULT_SALT): String {
        val clean = pin.trim()
        if (clean.isEmpty()) return ""
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$clean".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun setPin(context: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length !in 4..8 || !clean.all { it.isDigit() }) return false
        val hash = hashPinSalted(clean)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_LOCK_ENABLED, true)
            .apply()
        return true
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null)
            .orEmpty()
        if (stored.isBlank()) return true
        return MessageDigest.isEqual(
            stored.toByteArray(Charsets.UTF_8),
            hashPinSalted(pin).toByteArray(Charsets.UTF_8)
        )
    }

    fun clearPin(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_LOCK_ENABLED, false)
            .apply()
    }

    fun isLockConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_LOCK_ENABLED, false) &&
            !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
    }

    fun isDeviceCredentialAvailable(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            km.isDeviceSecure
        } else {
            km.isKeyguardSecure
        }
    }

    @Suppress("DEPRECATION")
    fun createDeviceBiometricUnlockIntent(
        activity: Activity,
        title: String = "Unlock TRICK A4IF TUBE",
        description: String = "Confirm your device fingerprint, face, or screen lock"
    ): Intent? {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && km.isKeyguardSecure) {
            km.createConfirmDeviceCredentialIntent(title, description)
        } else {
            null
        }
    }
}
