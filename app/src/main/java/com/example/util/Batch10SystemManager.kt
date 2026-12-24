package com.example.util

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class SystemProfileId(val label: String) {
    ADULT("Adult"),
    KIDS("Kids"),
    GUEST("Guest")
}

enum class UiDensityMode(val label: String) {
    COMFORT("Comfort"),
    COMPACT("Compact")
}

data class AccentPreset(
    val id: String,
    val label: String,
    val hex: String
)

data class WorkerLatencySample(
    val tsMs: Long,
    val latencyMs: Long,
    val ok: Boolean,
    val statusCode: Int
)

data class WorkerLatencyStats(
    val count: Int,
    val avgMs: Long,
    val p95Ms: Long,
    val errorRatePct: Float,
    val maxMs: Long,
    val samples: List<WorkerLatencySample>
)

data class ProfileSnapshot(
    val blockShorts: Boolean,
    val moodPresetName: String,
    val activeZoneId: String,
    val savedAtMs: Long
)

data class CleanedUrlResult(
    val cleaned: String,
    val removedParams: List<String>,
    val valid: Boolean
)

data class Batch10SystemSettings(
    val activeProfile: SystemProfileId = SystemProfileId.ADULT,
    val autoLockMinutes: Int = 0, // 0 = off, 1, 5, 15, 30
    val pinSaltHex: String = "",
    val pinHashHex: String = "",
    val accentColorHex: String = "",
    val uiDensity: UiDensityMode = UiDensityMode.COMFORT,
    val fontScale: Float = 1.0f,
    val highContrastMode: Boolean = false,
    val stripTrackingOnShare: Boolean = true,
    val announcementStartAtMs: Long = 0L,
    val announcementEndAtMs: Long = 0L
)

object Batch10SystemManager {
    private const val PREFS_NAME = "tricka4if_b10_system_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_USAGE_STATS = "usage_stats_json"
    private const val KEY_LATENCY_SAMPLES = "worker_latency_json"
    private const val KEY_PROFILE_PREFIX = "profile_snapshot_"

    private const val MAX_LATENCY_SAMPLES = 240
    private const val LATENCY_WINDOW_MS = 24L * 60L * 60L * 1000L

    private val TRACKING_PARAMS = setOf(
        "si", "pp", "feature", "fbclid", "gclid", "ref",
        "ref_src", "igshid", "mc_cid", "mc_eid", "yclid", "dclid"
    )

    val ACCENT_PRESETS: List<AccentPreset> = listOf(
        AccentPreset("default", "Default", ""),
        AccentPreset("crimson", "Crimson", "#FF4B6E"),
        AccentPreset("cyan", "Cyan", "#38BDF8"),
        AccentPreset("emerald", "Emerald", "#34D399"),
        AccentPreset("amber", "Amber", "#FBBF24"),
        AccentPreset("violet", "Violet", "#A78BFA"),
        AccentPreset("rose", "Rose", "#FB7185")
    )

    private val ALLOWED_LOCK_MINUTES = setOf(0, 1, 5, 15, 30)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun clampFontScale(raw: Float): Float {
        if (!raw.isFinite()) return 1.0f
        return (raw.coerceIn(0.9f, 1.25f) * 100f).roundToInt() / 100f
    }

    fun loadSettings(context: Context): Batch10SystemSettings {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return Batch10SystemSettings()
        return runCatching {
            val obj = JSONObject(raw)
            val profile = runCatching {
                SystemProfileId.valueOf(obj.optString("activeProfile", SystemProfileId.ADULT.name))
            }.getOrDefault(SystemProfileId.ADULT)
            val density = runCatching {
                UiDensityMode.valueOf(obj.optString("uiDensity", UiDensityMode.COMFORT.name))
            }.getOrDefault(UiDensityMode.COMFORT)
            val lockMin = obj.optInt("autoLockMinutes", 0).let {
                if (it in ALLOWED_LOCK_MINUTES) it else 0
            }
            val accentRaw = obj.optString("accentColorHex", "")
            val validAccent = if (accentRaw.isEmpty() || Regex("^#[0-9A-Fa-f]{6}$").matches(accentRaw)) {
                accentRaw
            } else {
                ""
            }
            Batch10SystemSettings(
                activeProfile = profile,
                autoLockMinutes = lockMin,
                pinSaltHex = obj.optString("pinSaltHex", ""),
                pinHashHex = obj.optString("pinHashHex", ""),
                accentColorHex = validAccent,
                uiDensity = density,
                fontScale = clampFontScale(obj.optDouble("fontScale", 1.0).toFloat()),
                highContrastMode = obj.optBoolean("highContrastMode", false),
                stripTrackingOnShare = obj.optBoolean("stripTrackingOnShare", true),
                announcementStartAtMs = obj.optLong("announcementStartAtMs", 0L).coerceAtLeast(0L),
                announcementEndAtMs = obj.optLong("announcementEndAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrDefault(Batch10SystemSettings())
    }

    fun saveSettings(context: Context, settings: Batch10SystemSettings) {
        val obj = JSONObject().apply {
            put("activeProfile", settings.activeProfile.name)
            put("autoLockMinutes", if (settings.autoLockMinutes in ALLOWED_LOCK_MINUTES) settings.autoLockMinutes else 0)
            put("pinSaltHex", settings.pinSaltHex)
            put("pinHashHex", settings.pinHashHex)
            put("accentColorHex", settings.accentColorHex)
            put("uiDensity", settings.uiDensity.name)
            put("fontScale", clampFontScale(settings.fontScale).toDouble())
            put("highContrastMode", settings.highContrastMode)
            put("stripTrackingOnShare", settings.stripTrackingOnShare)
            put("announcementStartAtMs", settings.announcementStartAtMs.coerceAtLeast(0L))
            put("announcementEndAtMs", settings.announcementEndAtMs.coerceAtLeast(0L))
        }
        prefs(context).edit().putString(KEY_SETTINGS, obj.toString()).apply()
    }

    // #91 Multi-Profile Family Switcher
    fun saveProfileSnapshot(context: Context, profile: SystemProfileId, snapshot: ProfileSnapshot) {
        val obj = JSONObject().apply {
            put("blockShorts", snapshot.blockShorts)
            put("moodPresetName", snapshot.moodPresetName)
            put("activeZoneId", snapshot.activeZoneId)
            put("savedAtMs", snapshot.savedAtMs)
        }
        prefs(context).edit().putString("$KEY_PROFILE_PREFIX${profile.name}", obj.toString()).apply()
    }

    fun loadProfileSnapshot(context: Context, profile: SystemProfileId): ProfileSnapshot? {
        val raw = prefs(context).getString("$KEY_PROFILE_PREFIX${profile.name}", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            ProfileSnapshot(
                blockShorts = obj.optBoolean("blockShorts", false),
                moodPresetName = obj.optString("moodPresetName", "all"),
                activeZoneId = obj.optString("activeZoneId", "explore"),
                savedAtMs = obj.optLong("savedAtMs", 0L)
            )
        }.getOrNull()
    }

    fun defaultProfileSnapshot(profile: SystemProfileId): ProfileSnapshot {
        val now = System.currentTimeMillis()
        return when (profile) {
            SystemProfileId.KIDS -> ProfileSnapshot(true, "focus", "islamic", now)
            SystemProfileId.GUEST -> ProfileSnapshot(true, "all", "explore", now)
            SystemProfileId.ADULT -> ProfileSnapshot(false, "all", "explore", now)
        }
    }

    // #92 Idle Auto-Lock Salted SHA-256 PIN (never stores plaintext)
    fun hasPinConfigured(settings: Batch10SystemSettings): Boolean =
        settings.pinSaltHex.isNotEmpty() && settings.pinHashHex.length == 64

    fun hashPinWithNewSalt(pin: String): Pair<String, String>? {
        val clean = pin.trim()
        if (!Regex("^\\d{4,8}$").matches(clean)) return null
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val saltHex = bytesToHex(saltBytes)
        val hashHex = sha256Hex("$saltHex:$clean")
        return saltHex to hashHex
    }

    fun verifyPin(pin: String, settings: Batch10SystemSettings): Boolean {
        if (!hasPinConfigured(settings)) return true
        val candidate = sha256Hex("${settings.pinSaltHex}:${pin.trim()}")
        return constantTimeEquals(candidate, settings.pinHashHex)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytesToHex(digest)
    }

    private fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            append(((b.toInt() ushr 4) and 0xF).toString(16))
            append((b.toInt() and 0xF).toString(16))
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    // #96 Tracking-Free Share Link Cleaner
    fun cleanTrackingUrl(rawUrl: String): CleanedUrlResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return CleanedUrlResult("", emptyList(), false)
        return runCatching {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") {
                return@runCatching CleanedUrlResult(trimmed, emptyList(), false)
            }
            val removed = mutableListOf<String>()
            val builder = uri.buildUpon().clearQuery()
            for (name in uri.queryParameterNames) {
                val lower = name.lowercase()
                if (lower in TRACKING_PARAMS || lower.startsWith("utm_")) {
                    removed.add(name)
                } else {
                    for (value in uri.getQueryParameters(name)) {
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
            CleanedUrlResult(
                cleaned = builder.build().toString(),
                removedParams = removed.distinct(),
                valid = true
            )
        }.getOrDefault(CleanedUrlResult(trimmed, emptyList(), false))
    }

    // #97 Anonymized Feature Usage Stats (NO personal watch history or video IDs)
    fun loadFeatureUsageStats(context: Context): Map<String, Int> {
        val raw = prefs(context).getString(KEY_USAGE_STATS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (Regex("^[a-z0-9_]{2,40}$").matches(k)) {
                    result[k] = obj.optInt(k, 0).coerceAtLeast(0)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun incrementFeatureUsage(context: Context, featureKey: String) {
        val safeKey = featureKey.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(40)
        if (safeKey.length < 2) return
        val current = loadFeatureUsageStats(context).toMutableMap()
        current[safeKey] = (current[safeKey] ?: 0) + 1
        val obj = JSONObject()
        current.forEach { (k, v) -> obj.put(k, v) }
        prefs(context).edit().putString(KEY_USAGE_STATS, obj.toString()).apply()
    }

    fun resetFeatureUsageStats(context: Context) {
        prefs(context).edit().remove(KEY_USAGE_STATS).apply()
    }

    // #98 Scheduled Admin Announcements
    fun isAnnouncementActiveAt(
        enabled: Boolean,
        startAtMs: Long,
        endAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!enabled) return false
        if (startAtMs > 0L && nowMs < startAtMs) return false
        if (endAtMs > 0L && nowMs > endAtMs) return false
        return true
    }

    // #99 Worker Latency & Error History (24h ring buffer)
    fun loadLatencySamples(context: Context, nowMs: Long = System.currentTimeMillis()): List<WorkerLatencySample> {
        val raw = prefs(context).getString(KEY_LATENCY_SAMPLES, null) ?: return emptyList()
        val cutoff = nowMs - LATENCY_WINDOW_MS
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<WorkerLatencySample>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ts = obj.optLong("tsMs", 0L)
                if (ts < cutoff) continue
                list.add(
                    WorkerLatencySample(
                        tsMs = ts,
                        latencyMs = obj.optLong("latencyMs", 0L).coerceAtLeast(0L),
                        ok = obj.optBoolean("ok", true),
                        statusCode = obj.optInt("statusCode", 0)
                    )
                )
            }
            list.takeLast(MAX_LATENCY_SAMPLES)
        }.getOrDefault(emptyList())
    }

    fun recordLatencySample(context: Context, sample: WorkerLatencySample) {
        val now = if (sample.tsMs > 0L) sample.tsMs else System.currentTimeMillis()
        val current = loadLatencySamples(context, now).toMutableList()
        current.add(sample.copy(tsMs = now, latencyMs = sample.latencyMs.coerceAtLeast(0L)))
        val trimmed = current.takeLast(MAX_LATENCY_SAMPLES)
        val arr = JSONArray()
        for (item in trimmed) {
            arr.put(JSONObject().apply {
                put("tsMs", item.tsMs)
                put("latencyMs", item.latencyMs)
                put("ok", item.ok)
                put("statusCode", item.statusCode)
            })
        }
        prefs(context).edit().putString(KEY_LATENCY_SAMPLES, arr.toString()).apply()
    }

    fun clearLatencySamples(context: Context) {
        prefs(context).edit().remove(KEY_LATENCY_SAMPLES).apply()
    }

    fun computeLatencyStats(context: Context, nowMs: Long = System.currentTimeMillis()): WorkerLatencyStats {
        val samples = loadLatencySamples(context, nowMs)
        if (samples.isEmpty()) {
            return WorkerLatencyStats(0, 0L, 0L, 0f, 0L, emptyList())
        }
        val sorted = samples.map { it.latencyMs }.sorted()
        val avg = sorted.average().roundToLong()
        val p95Idx = ((sorted.size * 0.95).toInt()).coerceIn(0, sorted.lastIndex)
        val p95 = sorted[p95Idx]
        val max = sorted.last()
        val errCount = samples.count { !it.ok }
        val errPct = ((errCount.toFloat() / samples.size.toFloat()) * 1000f).roundToInt() / 10f
        return WorkerLatencyStats(
            count = samples.size,
            avgMs = avg,
            p95Ms = p95,
            errorRatePct = errPct,
            maxMs = max,
            samples = samples
        )
    }
}
