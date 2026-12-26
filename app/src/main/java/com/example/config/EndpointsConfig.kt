package com.example.config

import android.content.Context
import android.os.Build
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.net.URI

/**
 * Centralized dynamic Cloudflare Worker endpoint resolver for Android APK.
 * Zero hardcoded vercel.app fallbacks — resolves from:
 *  1) Cached Firestore `app_config/endpoints` document
 *  2) Runtime override saved by Admin Controller
 */
object EndpointsConfig {
    private const val PREFS_NAME = "tricka4if_endpoints_prefs"
    private const val KEY_ACTIVE_WORKER_URL = "active_worker_url"
    private const val KEY_MIN_APK_VERSION = "min_apk_version"

    @Volatile
    private var cachedWorkerUrl: String = ""

    fun init(context: Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            cachedWorkerUrl = sanitizeHttpsBase(prefs.getString(KEY_ACTIVE_WORKER_URL, "").orEmpty())
        }
    }

    fun getActiveWorkerUrl(context: Context? = null): String {
        if (cachedWorkerUrl.isNotBlank()) return cachedWorkerUrl
        if (context != null) {
            runCatching {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                cachedWorkerUrl = sanitizeHttpsBase(prefs.getString(KEY_ACTIVE_WORKER_URL, "").orEmpty())
            }
        }
        return cachedWorkerUrl
    }

    fun setActiveWorkerUrl(context: Context, url: String) {
        val safe = sanitizeHttpsBase(url)
        if (safe.isBlank()) return
        cachedWorkerUrl = safe
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACTIVE_WORKER_URL, safe)
                .apply()
        }
    }

    fun resolveApiUrl(path: String, context: Context? = null): String {
        val base = getActiveWorkerUrl(context)
        if (base.isBlank()) return ""
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$base$cleanPath"
    }

    suspend fun syncFromFirestore(context: Context, firestore: FirebaseFirestore): String {
        return try {
            val snap = firestore.collection("app_config").document("endpoints").get().await()
            val url = sanitizeHttpsBase(snap.getString("activeWorkerUrl").orEmpty())
            val minApk = snap.getString("minApkVersion").orEmpty()
            if (url.isNotBlank()) {
                cachedWorkerUrl = url
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_ACTIVE_WORKER_URL, url)
                    .putString(KEY_MIN_APK_VERSION, minApk)
                    .apply()
            }
            cachedWorkerUrl
        } catch (_: Exception) {
            getActiveWorkerUrl(context)
        }
    }

    fun deviceLabel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val sdk = Build.VERSION.SDK_INT
        return listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { "Android Device" } + " (SDK $sdk)"
    }

    private fun sanitizeHttpsBase(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return try {
            val uri = URI(trimmed)
            if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                "https://${uri.host}${if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""}"
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
