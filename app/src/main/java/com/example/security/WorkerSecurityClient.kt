package com.example.security

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.config.EndpointsConfig
import com.example.util.UrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class WorkerSecurityVerdict(
    val checkedOnline: Boolean,
    val allowed: Boolean,
    val blocked: Boolean,
    val reason: String,
    val vpnDetectedLocally: Boolean,
    val sessionToken: String = "",
    val attemptsUsed: Int = 0,
    val maxAttempts: Int = 2,
    val message: String = "",
)

/**
 * Connects Android APK Activation Gate & startup guard to the hardened Cloudflare Worker API
 * (`/api/security/check` and `/api/auth/activate`) with OS-level TRANSPORT_VPN detection.
 */
object WorkerSecurityClient {

    fun isLocalVpnTransportActive(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkStartupSecurity(
        context: Context,
        deviceId: String,
    ): WorkerSecurityVerdict = withContext(Dispatchers.IO) {
        val localVpn = isLocalVpnTransportActive(context)
        val url = EndpointsConfig.resolveApiUrl("/api/security/check", context)
        if (url.isBlank()) {
            return@withContext WorkerSecurityVerdict(
                checkedOnline = false,
                allowed = true,
                blocked = false,
                reason = if (localVpn) "LOCAL_VPN_TRANSPORT" else "WORKER_URL_UNSET",
                vpnDetectedLocally = localVpn,
            )
        }
        val payload = JSONObject().apply {
            put("deviceId", deviceId)
            put("deviceName", EndpointsConfig.deviceLabel())
            put("platform", "apk")
            put("localVpnHint", localVpn)
        }
        try {
            val (code, body) = postJson(url, payload, deviceId)
            val json = JSONObject(body.ifBlank { "{}" })
            val blocked = code == 403 || json.optBoolean("blocked", false)
            val allowed = !blocked && json.optBoolean("allowed", code in 200..299)
            WorkerSecurityVerdict(
                checkedOnline = true,
                allowed = allowed,
                blocked = blocked,
                reason = json.optString("reason", if (blocked) "BLOCKED" else "CLEAN"),
                vpnDetectedLocally = localVpn,
                message = json.optJSONObject("error")?.optString("message").orEmpty(),
            )
        } catch (_: Exception) {
            WorkerSecurityVerdict(
                checkedOnline = false,
                allowed = true,
                blocked = false,
                reason = if (localVpn) "LOCAL_VPN_TRANSPORT" else "OFFLINE",
                vpnDetectedLocally = localVpn,
            )
        }
    }

    suspend fun redeemCodeViaWorker(
        context: Context,
        code: String,
        deviceId: String,
        nickname: String,
        appVersion: String,
    ): WorkerSecurityVerdict = withContext(Dispatchers.IO) {
        val localVpn = isLocalVpnTransportActive(context)
        val url = EndpointsConfig.resolveApiUrl("/api/auth/activate", context)
        if (url.isBlank()) {
            return@withContext WorkerSecurityVerdict(
                checkedOnline = false,
                allowed = false,
                blocked = false,
                reason = "WORKER_URL_UNSET",
                vpnDetectedLocally = localVpn,
            )
        }
        val payload = JSONObject().apply {
            put("code", code.trim().uppercase())
            put("deviceId", deviceId)
            put("deviceName", EndpointsConfig.deviceLabel())
            put("nickname", nickname.trim())
            put("platform", "apk")
            put("appVersion", appVersion)
        }
        try {
            val (httpCode, body) = postJson(url, payload, deviceId)
            val json = JSONObject(body.ifBlank { "{}" })
            if (httpCode in 200..299 && json.optBoolean("activated", false)) {
                return@withContext WorkerSecurityVerdict(
                    checkedOnline = true,
                    allowed = true,
                    blocked = false,
                    reason = "ACTIVATED",
                    vpnDetectedLocally = localVpn,
                    sessionToken = json.optString("sessionToken", ""),
                )
            }
            val errObj = json.optJSONObject("error")
            val errCode = errObj?.optString("code").orEmpty()
            val errMsg = errObj?.optString("message").orEmpty()
            WorkerSecurityVerdict(
                checkedOnline = true,
                allowed = false,
                blocked = httpCode == 403 || errCode == "PERMANENTLY_BLOCKED" || errCode == "VPN_BLOCKED",
                reason = errCode.ifBlank { "INVALID_CODE" },
                vpnDetectedLocally = localVpn,
                attemptsUsed = json.optInt("attemptsUsed", 0),
                maxAttempts = json.optInt("maxAttempts", 2),
                message = errMsg,
            )
        } catch (_: Exception) {
            WorkerSecurityVerdict(
                checkedOnline = false,
                allowed = false,
                blocked = false,
                reason = "NETWORK_ERROR",
                vpnDetectedLocally = localVpn,
            )
        }
    }

    suspend fun createAdminCodeViaWorker(
        context: Context,
        idToken: String,
        label: String,
        maxDevices: Int,
        durationDays: Int,
        prefix: String = "TA4",
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val url = EndpointsConfig.resolveApiUrl("/api/admin/codes", context)
        if (url.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Cloudflare Worker URL is required for server-side activation code generation.")
            )
        }
        val payload = JSONObject().apply {
            put("label", label.trim().ifBlank { "Customer License" }.take(120))
            put("maxDevices", maxDevices.coerceIn(1, 50))
            put("durationDays", durationDays.coerceIn(1, 3650))
            put("count", 1)
            put("prefix", prefix.trim().ifBlank { "TA4" }.take(6))
            put("allowedPlatforms", org.json.JSONArray(listOf("web", "exe", "apk")))
        }
        try {
            val (httpCode, body) = postJson(
                urlStr = url,
                body = payload,
                deviceId = "admin-panel",
                bearerToken = idToken,
            )
            val json = JSONObject(body.ifBlank { "{}" })
            if (httpCode in 200..299 && json.optBoolean("ok", false)) {
                val createdArr = json.optJSONArray("created")
                val first = createdArr?.optJSONObject(0)
                if (first != null && first.optString("code").isNotBlank()) {
                    return@withContext Result.success(first)
                }
            }
            val msg = json.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: "Server failed to generate activation code (HTTP $httpCode)."
            Result.failure(IllegalStateException(msg))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Network error contacting activation server."))
        }
    }

    suspend fun listAdminCodesViaWorker(
        context: Context,
        idToken: String,
    ): Result<org.json.JSONArray> = withContext(Dispatchers.IO) {
        val url = EndpointsConfig.resolveApiUrl("/api/admin/codes", context)
        if (url.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Cloudflare Worker URL is required to list activation codes.")
            )
        }
        try {
            val (httpCode, body) = requestJson(
                method = "GET",
                urlStr = url,
                body = null,
                deviceId = "admin-panel",
                bearerToken = idToken,
            )
            val json = JSONObject(body.ifBlank { "{}" })
            if (httpCode in 200..299 && json.optBoolean("ok", false)) {
                return@withContext Result.success(json.optJSONArray("codes") ?: org.json.JSONArray())
            }
            val msg = json.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: "Server failed to load activation codes (HTTP $httpCode)."
            Result.failure(IllegalStateException(msg))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Network error contacting activation server."))
        }
    }

    suspend fun deleteAdminCodeViaWorker(
        context: Context,
        idToken: String,
        code: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(code.trim().uppercase(), "UTF-8")
        val url = EndpointsConfig.resolveApiUrl("/api/admin/codes?code=$encoded", context)
        if (url.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Cloudflare Worker URL is required to delete activation codes.")
            )
        }
        try {
            val (httpCode, body) = requestJson(
                method = "DELETE",
                urlStr = url,
                body = null,
                deviceId = "admin-panel",
                bearerToken = idToken,
            )
            val json = JSONObject(body.ifBlank { "{}" })
            if (httpCode in 200..299 && json.optBoolean("ok", false)) {
                return@withContext Result.success(Unit)
            }
            val msg = json.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: "Server failed to delete activation code (HTTP $httpCode)."
            Result.failure(IllegalStateException(msg))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Network error contacting activation server."))
        }
    }

    private fun postJson(
        urlStr: String,
        body: JSONObject,
        deviceId: String,
        bearerToken: String = "",
    ): Pair<Int, String> = requestJson("POST", urlStr, body, deviceId, bearerToken)

    private fun requestJson(
        method: String,
        urlStr: String,
        body: JSONObject?,
        deviceId: String,
        bearerToken: String = "",
    ): Pair<Int, String> {
        val validation = UrlSecurity.validateStrictHttpsUrl(urlStr)
        if (!validation.valid || validation.normalizedUrl.isNullOrBlank()) {
            throw IllegalArgumentException(validation.reason ?: "Blocked unsafe API endpoint.")
        }
        val conn = (URL(validation.normalizedUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 5000
            readTimeout = 6000
            doOutput = body != null
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-App-Platform", "apk")
            setRequestProperty("X-Device-Id", deviceId)
            if (body != null) {
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (bearerToken.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        return try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body.toString())
                    it.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }
}
