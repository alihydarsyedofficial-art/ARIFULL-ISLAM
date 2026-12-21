package com.example.data

import com.example.model.AppUpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class VersionCheckResult(
    val ok: Boolean,
    val manifest: AppUpdateManifest? = null,
    val isUpdateAvailable: Boolean = false,
    val timedOut: Boolean = false,
    val error: String? = null
)

class AppUpdateService(
    private val manifestUrl: String = DEFAULT_MANIFEST_URL,
    private val releasesApiUrl: String = DEFAULT_RELEASES_API_URL,
    private val proxyManifestUrl: String = DEFAULT_PROXY_MANIFEST_URL
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class FetchAttempt(val text: String?, val timedOut: Boolean)

    suspend fun checkForUpdate(
        currentVersion: String,
        currentVersionCode: Int
    ): VersionCheckResult = withContext(Dispatchers.IO) {
        // 1) Authenticated Cloudflare Worker proxy FIRST — works even when GitHub repository is PRIVATE
        val proxyAttempt = if (proxyManifestUrl.isNotBlank()) {
            fetchTextSafely(proxyManifestUrl)
        } else {
            FetchAttempt(null, false)
        }
        val manifestFromProxy = proxyAttempt.text?.let { parseManifestJson(it) }

        // 2) Direct GitHub raw manifest fallback (public repos)
        val rawAttempt = if (manifestFromProxy == null) {
            fetchTextSafely(manifestUrl)
        } else {
            null
        }
        val manifestFromRaw = manifestFromProxy ?: rawAttempt?.text?.let { parseManifestJson(it) }

        // 3) Direct GitHub Releases API fallback (public repos)
        val releaseAttempt = if (manifestFromRaw == null) {
            fetchTextSafely(releasesApiUrl)
        } else {
            null
        }
        val resolvedManifest = manifestFromRaw
            ?: releaseAttempt?.text?.let { parseGitHubReleaseFallback(it) }

        if (resolvedManifest == null) {
            val didTimeout = proxyAttempt.timedOut ||
                (rawAttempt?.timedOut == true) ||
                (releaseAttempt?.timedOut == true)
            return@withContext VersionCheckResult(
                ok = false,
                timedOut = didTimeout,
                error = if (didTimeout) {
                    "Update check timed out while contacting Official Update Server. Will retry automatically."
                } else {
                    "Could not reach Official Update Server. Check internet connection and try again."
                }
            )
        }

        val hasUpdate = isNewerVersion(
            currentVersion = currentVersion,
            currentVersionCode = currentVersionCode,
            latestVersion = resolvedManifest.version,
            latestVersionCode = resolvedManifest.versionCode
        )

        VersionCheckResult(
            ok = true,
            manifest = resolvedManifest,
            isUpdateAvailable = hasUpdate,
            timedOut = false
        )
    }

    private fun fetchTextSafely(url: String): FetchAttempt {
        if (!isTrustedManifestEndpoint(url)) return FetchAttempt(null, false)
        var didTimeout = false
        val text = runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "TRICK-A4IF-TUBE-Android-Updater/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body ?: return@use null
                val bytes = body.source().use { source ->
                    source.request(MAX_MANIFEST_BYTES + 1L)
                    if (source.buffer.size > MAX_MANIFEST_BYTES) return@use null
                    source.readByteArray()
                }
                bytes?.toString(Charsets.UTF_8)
            }
        }.onFailure { err ->
            if (err is java.net.SocketTimeoutException || err is java.io.InterruptedIOException) {
                didTimeout = true
            }
        }.getOrNull()
        return FetchAttempt(text, didTimeout)
    }

    companion object {
        const val GITHUB_OWNER = "alihydarsyedofficial-art"
        const val GITHUB_REPO = "TRICK-A4IF"
        const val DEFAULT_PROXY_BASE_URL = ""
        const val DEFAULT_PROXY_MANIFEST_URL = ""

        const val DEFAULT_MANIFEST_URL =
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/version-manifest.json"
        const val DEFAULT_RELEASES_API_URL =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/tags/latest"
        const val DEFAULT_RELEASES_PAGE_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/tag/latest"
        const val DEFAULT_APK_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/latest/TRICK-A4IF-TUBE-Android.apk"
        const val DEFAULT_EXE_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/latest/TRICK-A4IF-TUBE-Setup.exe"
        const val DEFAULT_EXE_PORTABLE_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/latest/TRICK-A4IF-TUBE-Portable.exe"

        private const val MAX_MANIFEST_BYTES = 64 * 1024

        private val TRUSTED_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "raw.githubusercontent.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        private val TRUSTED_MANIFEST_HOSTS = setOf(
            "raw.githubusercontent.com",
            "api.github.com",
            "github.com"
        )

        private fun isTrustedProxyHost(host: String): Boolean =
            host.endsWith(".workers.dev")

        fun isTrustedManifestEndpoint(rawUrl: String?): Boolean {
            if (rawUrl.isNullOrBlank()) return false
            return runCatching {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase()
                val host = uri.host?.lowercase()
                scheme == "https" && host != null &&
                    (host in TRUSTED_MANIFEST_HOSTS || isTrustedProxyHost(host))
            }.getOrDefault(false)
        }

        fun isTrustedDownloadUrl(rawUrl: String?): Boolean {
            if (rawUrl.isNullOrBlank()) return false
            val trimmed = rawUrl.trim()
            if (trimmed.length > 1024) return false
            return runCatching {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase()
                val host = uri.host?.lowercase()
                val path = uri.path.orEmpty()
                scheme == "https" &&
                    host != null &&
                    (host in TRUSTED_DOWNLOAD_HOSTS || isTrustedProxyHost(host)) &&
                    uri.userInfo == null &&
                    path.isNotBlank()
            }.getOrDefault(false)
        }

        fun sanitizeDownloadUrl(rawUrl: String?): String? {
            val trimmed = rawUrl?.trim().takeUnless { it.isNullOrBlank() } ?: return null
            val candidate = if (trimmed.startsWith("/api/download/")) {
                if (DEFAULT_PROXY_BASE_URL.isBlank()) return null
                "$DEFAULT_PROXY_BASE_URL$trimmed"
            } else {
                trimmed
            }
            return if (isTrustedDownloadUrl(candidate)) candidate else null
        }

        fun parseSemverParts(version: String): List<Int> {
            val cleaned = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (cleaned.isBlank()) return listOf(0, 0, 0)
            val parts = cleaned.split('.')
                .take(4)
                .map { token -> token.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            return when {
                parts.isEmpty() -> listOf(0, 0, 0)
                parts.size == 1 -> listOf(parts[0], 0, 0)
                parts.size == 2 -> listOf(parts[0], parts[1], 0)
                else -> parts
            }
        }

        fun compareSemver(a: String, b: String): Int {
            val partsA = parseSemverParts(a)
            val partsB = parseSemverParts(b)
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        fun isNewerVersion(
            currentVersion: String,
            currentVersionCode: Int,
            latestVersion: String,
            latestVersionCode: Int
        ): Boolean {
            val semverCmp = compareSemver(latestVersion, currentVersion)
            if (semverCmp > 0) return true
            if (semverCmp < 0) return false
            return latestVersionCode > currentVersionCode
        }

        fun parseManifestJson(rawJson: String): AppUpdateManifest? {
            return runCatching {
                val cleaned = rawJson.removePrefix("\uFEFF").trim()
                if (cleaned.isEmpty() || cleaned.length > MAX_MANIFEST_BYTES) return@runCatching null
                val root = JSONObject(cleaned)
                val obj = root.optJSONObject("manifest") ?: root
                val version = listOf("version", "latestVersion", "latest_version", "tag_name")
                    .firstNotNullOfOrNull { key ->
                        obj.optString(key, "").trim().removePrefix("v").removePrefix("V")
                            .take(32).takeIf { it.isNotBlank() }
                    } ?: return@runCatching null

                val versionCode = (
                    obj.optInt("versionCode", -1).takeIf { it >= 0 }
                        ?: obj.optInt("version_code", 1)
                ).coerceAtLeast(0)

                val notesArr = obj.optJSONArray("releaseNotes") ?: obj.optJSONArray("release_notes")
                val notes = buildList {
                    if (notesArr != null) {
                        val limit = minOf(notesArr.length(), 12)
                        for (i in 0 until limit) {
                            val line = notesArr.optString(i, "").trim().take(200)
                            if (line.isNotEmpty()) add(line)
                        }
                    }
                }
                AppUpdateManifest(
                    appName = (obj.optString("appName", "").ifBlank { obj.optString("app_name", "TRICK A4IF TUBE") })
                        .trim().take(48).ifBlank { "TRICK A4IF TUBE" },
                    version = version,
                    versionCode = versionCode,
                    releaseDate = (obj.optString("releaseDate", "").ifBlank { obj.optString("release_date", "") })
                        .trim().take(32),
                    mandatory = obj.optBoolean("mandatory", false) || obj.optBoolean("forceUpdate", false),
                    releaseNotes = notes,
                    apkUrl = sanitizeDownloadUrl(obj.optString("apkUrl", "").ifBlank { obj.optString("apk_url", "") }) ?: DEFAULT_APK_URL,
                    exeUrl = sanitizeDownloadUrl(obj.optString("exeUrl", "").ifBlank { obj.optString("exe_url", "") }),
                    exePortableUrl = sanitizeDownloadUrl(
                        obj.optString("exePortableUrl", "").ifBlank { obj.optString("exe_portable_url", "") }
                    ),
                    releasesPageUrl = sanitizeDownloadUrl(
                        obj.optString("releasesPageUrl", "").ifBlank { obj.optString("releases_page_url", "") }
                    ) ?: DEFAULT_RELEASES_PAGE_URL
                )
            }.getOrNull()
        }

        fun parseGitHubReleaseFallback(rawJson: String): AppUpdateManifest? {
            return runCatching {
                val obj = JSONObject(rawJson)
                val tag = obj.optString("tag_name", "").trim()
                val title = obj.optString("name", "").trim()
                val versionRegex = Regex("""v?(\d+\.\d+(?:\.\d+)?)""")
                val extractedVersion = versionRegex.find(tag)?.groupValues?.getOrNull(1)
                    ?: versionRegex.find(title)?.groupValues?.getOrNull(1)
                    ?: "1.0.0"

                val assets = obj.optJSONArray("assets")
                var apkUrl: String? = null
                var exeUrl: String? = null
                var exePortableUrl: String? = null

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        val dlUrl = sanitizeDownloadUrl(asset.optString("browser_download_url", ""))
                            ?: continue
                        when {
                            name.endsWith(".apk", ignoreCase = true) && apkUrl == null -> apkUrl = dlUrl
                            name.endsWith(".exe", ignoreCase = true) &&
                                name.contains("Setup", ignoreCase = true) -> exeUrl = dlUrl
                            name.endsWith(".exe", ignoreCase = true) &&
                                exePortableUrl == null -> exePortableUrl = dlUrl
                        }
                    }
                }
                if (exeUrl == null) exeUrl = exePortableUrl

                val bodyLines = obj.optString("body", "")
                    .lines()
                    .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                    .filter { it.isNotBlank() }
                    .take(8)
                    .map { it.take(200) }

                AppUpdateManifest(
                    appName = "TRICK A4IF TUBE",
                    version = extractedVersion,
                    versionCode = 1,
                    releaseDate = obj.optString("published_at", "").take(10),
                    mandatory = false,
                    releaseNotes = bodyLines,
                    apkUrl = apkUrl ?: DEFAULT_APK_URL,
                    exeUrl = exeUrl ?: DEFAULT_EXE_URL,
                    exePortableUrl = exePortableUrl ?: DEFAULT_EXE_PORTABLE_URL,
                    releasesPageUrl = sanitizeDownloadUrl(obj.optString("html_url", ""))
                        ?: DEFAULT_RELEASES_PAGE_URL
                )
            }.getOrNull()
        }
    }
}
