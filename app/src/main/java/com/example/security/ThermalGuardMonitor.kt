package com.example.security

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.model.ThermalGuardSnapshot
import com.example.model.ThermalTier

/**
 * Monitors device battery temperature and Android PowerManager thermal status (API 29+)
 * to balance smooth 1080p playback with automatic thermal cool-down protection.
 */
object ThermalGuardMonitor {

    fun readSnapshot(
        context: Context,
        thermalGuardEnabled: Boolean,
        hdClarity: Boolean,
        smooth1080pEnabled: Boolean
    ): ThermalGuardSnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val batteryTempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE && it > -200 && it < 1200 }
        val batteryTempC = batteryTempTenths?.let { it / 10f }

        val platformThermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.currentThermalStatus
            }.getOrNull()
        } else {
            null
        }

        return evaluateThermalGuard(
            batteryTempC = batteryTempC,
            platformThermalStatus = platformThermalStatus,
            thermalGuardEnabled = thermalGuardEnabled,
            hdClarity = hdClarity,
            smooth1080pEnabled = smooth1080pEnabled
        )
    }

    fun evaluateThermalGuard(
        batteryTempC: Float?,
        platformThermalStatus: Int?,
        thermalGuardEnabled: Boolean,
        hdClarity: Boolean,
        smooth1080pEnabled: Boolean
    ): ThermalGuardSnapshot {
        val rawTier = classifyThermalTier(batteryTempC, platformThermalStatus)
        val baseMaxHeight = when {
            !hdClarity -> 480
            smooth1080pEnabled -> 1080
            else -> 720
        }

        if (!thermalGuardEnabled) {
            return ThermalGuardSnapshot(
                tier = rawTier,
                batteryTempCelsius = batteryTempC,
                platformThermalStatus = platformThermalStatus ?: -1,
                effectiveMaxHeightPx = baseMaxHeight,
                recommendedFaceScanIntervalMs = 200L,
                isThrottled = false,
                statusLabel = formatThermalBadge(rawTier, batteryTempC, effectiveHeight = baseMaxHeight, throttled = false)
            )
        }

        val (cappedHeight, scanIntervalMs, throttled) = when (rawTier) {
            ThermalTier.CRITICAL -> Triple(minOf(baseMaxHeight, 480), 450L, baseMaxHeight > 480)
            ThermalTier.HOT -> Triple(minOf(baseMaxHeight, 720), 320L, baseMaxHeight > 720)
            ThermalTier.WARM -> Triple(baseMaxHeight, 260L, false)
            ThermalTier.NOMINAL -> Triple(baseMaxHeight, 200L, false)
        }

        return ThermalGuardSnapshot(
            tier = rawTier,
            batteryTempCelsius = batteryTempC,
            platformThermalStatus = platformThermalStatus ?: -1,
            effectiveMaxHeightPx = cappedHeight,
            recommendedFaceScanIntervalMs = scanIntervalMs,
            isThrottled = throttled,
            statusLabel = formatThermalBadge(rawTier, batteryTempC, effectiveHeight = cappedHeight, throttled = throttled)
        )
    }

    fun classifyThermalTier(batteryTempC: Float?, platformThermalStatus: Int?): ThermalTier {
        val statusCode = platformThermalStatus ?: -1
        val temp = batteryTempC ?: -1f
        return when {
            statusCode >= 3 || temp >= 45.0f -> ThermalTier.CRITICAL
            statusCode == 2 || temp >= 41.0f -> ThermalTier.HOT
            statusCode == 1 || temp >= 38.0f -> ThermalTier.WARM
            else -> ThermalTier.NOMINAL
        }
    }

    private fun formatThermalBadge(
        tier: ThermalTier,
        tempC: Float?,
        effectiveHeight: Int,
        throttled: Boolean
    ): String {
        val tempPart = tempC?.let { " • ${"%.1f".format(it)}°C" }.orEmpty()
        return when {
            throttled -> "Thermal Guard ${effectiveHeight}p$tempPart"
            tier == ThermalTier.WARM -> "Warm$tempPart"
            effectiveHeight >= 1080 -> "1080p Smooth$tempPart"
            else -> "${effectiveHeight}p$tempPart"
        }
    }
}
