package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Real Android network capability checker for Data Saver & Wi-Fi-Only Download Guard.
 */
object NetworkDataSaver {

    fun isOnUnmeteredWifi(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    fun shouldBlockDownload(
        context: Context,
        wifiOnlyEnabled: Boolean
    ): Boolean {
        if (!wifiOnlyEnabled) return false
        return !isOnUnmeteredWifi(context)
    }

    fun recommendedMaxVideoHeight(dataSaverEnabled: Boolean, isWifi: Boolean): Int {
        return when {
            dataSaverEnabled && !isWifi -> 360
            dataSaverEnabled -> 480
            isWifi -> 1080
            else -> 720
        }
    }
}
