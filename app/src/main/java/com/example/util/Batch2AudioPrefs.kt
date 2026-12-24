package com.example.util

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

data class Batch2AudioSettings(
    val loudnessNormalize: Boolean = false,
    val slowedReverb: Boolean = false,
    val manualBassStrength: Int = 0, // 0..1000 (Android BassBoost millistrength scale)
    val manualVocalBoostMb: Int = 0, // -600..+1200 millibels
    val smoothFade: Boolean = false,
    val stereoBalance: Float = 0f, // -1f (Left) .. 0f (Center) .. +1f (Right)
    val monoOutput: Boolean = false
) {
    val hasManualEqChanges: Boolean
        get() = manualBassStrength > 0 || manualVocalBoostMb != 0
}

object Batch2AudioStore {
    private const val PREFS_NAME = "tricka4if_b2_audio_prefs_v1"
    private const val KEY_SETTINGS = "settings_json"

    fun loadSettings(context: Context): Batch2AudioSettings {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SETTINGS, null) ?: return@runCatching Batch2AudioSettings()
            val obj = JSONObject(raw)
            Batch2AudioSettings(
                loudnessNormalize = obj.optBoolean("loudnessNormalize", false),
                slowedReverb = obj.optBoolean("slowedReverb", false),
                manualBassStrength = obj.optInt("manualBassStrength", 0).coerceIn(0, 1000),
                manualVocalBoostMb = obj.optInt("manualVocalBoostMb", 0).coerceIn(-600, 1200),
                smoothFade = obj.optBoolean("smoothFade", false),
                stereoBalance = obj.optDouble("stereoBalance", 0.0).toFloat().coerceIn(-1f, 1f),
                monoOutput = obj.optBoolean("monoOutput", false)
            )
        }.getOrDefault(Batch2AudioSettings())
    }

    fun saveSettings(context: Context, settings: Batch2AudioSettings) {
        runCatching {
            val obj = JSONObject().apply {
                put("loudnessNormalize", settings.loudnessNormalize)
                put("slowedReverb", settings.slowedReverb)
                put("manualBassStrength", settings.manualBassStrength.coerceIn(0, 1000))
                put("manualVocalBoostMb", settings.manualVocalBoostMb.coerceIn(-600, 1200))
                put("smoothFade", settings.smoothFade)
                put("stereoBalance", settings.stereoBalance.coerceIn(-1f, 1f).toDouble())
                put("monoOutput", settings.monoOutput)
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS, obj.toString())
                .apply()
        }
    }

    fun computeChannelGains(baseVolume: Float, balance: Float): Pair<Float, Float> {
        val vol = baseVolume.coerceIn(0f, 1f)
        val pan = balance.coerceIn(-1f, 1f)
        val left = if (pan > 0f) vol * (1f - pan) else vol
        val right = if (pan < 0f) vol * (1f + pan) else vol
        return left.coerceIn(0f, 1f) to right.coerceIn(0f, 1f)
    }

    fun formatBalanceLabel(balance: Float): String {
        val safe = balance.coerceIn(-1f, 1f)
        if (abs(safe) < 0.05f) return "Center"
        val pct = (abs(safe) * 100f).toInt()
        return if (safe < 0f) "L $pct%" else "R $pct%"
    }

    fun formatBassPercent(strength: Int): String {
        return String.format(Locale.US, "%d%%", (strength.coerceIn(0, 1000) / 10))
    }

    fun formatVocalDb(mb: Int): String {
        val db = mb / 100
        return if (db > 0) "+${db} dB" else "$db dB"
    }
}
