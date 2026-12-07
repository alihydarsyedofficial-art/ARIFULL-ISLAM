package com.example.util

import java.net.URI
import java.security.MessageDigest

data class UrlValidationResult(
    val valid: Boolean,
    val reason: String? = null,
    val normalizedUrl: String? = null
)

object UrlSecurity {
    private val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{6,15}$")

    private val PRIVATE_HOST_PATTERNS = listOf(
        Regex("^localhost$", RegexOption.IGNORE_CASE),
        Regex("^127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$"),
        Regex("^10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$"),
        Regex("^192\\.168\\.\\d{1,3}\\.\\d{1,3}$"),
        Regex("^172\\.(1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3}$"),
        Regex("^169\\.254\\.\\d{1,3}\\.\\d{1,3}$"),
        Regex("^0\\.0\\.0\\.0$"),
        Regex("^::1$"),
        Regex("^\\[::1]$"),
        Regex("^fc[0-9a-f]{2}:.*", RegexOption.IGNORE_CASE),
        Regex("^fd[0-9a-f]{2}:.*", RegexOption.IGNORE_CASE),
        Regex("^fe80:.*", RegexOption.IGNORE_CASE),
        Regex("^\\[fc[0-9a-f]{2}:.*]$", RegexOption.IGNORE_CASE),
        Regex("^\\[fd[0-9a-f]{2}:.*]$", RegexOption.IGNORE_CASE),
        Regex("^\\[fe80:.*]$", RegexOption.IGNORE_CASE),
        Regex(".*\\.local$", RegexOption.IGNORE_CASE),
        Regex(".*\\.internal$", RegexOption.IGNORE_CASE),
        Regex(".*\\.lan$", RegexOption.IGNORE_CASE),
        Regex(".*\\.home$", RegexOption.IGNORE_CASE)
    )

    fun validateStrictHttpsUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(false, "Endpoint URL is required.")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult(false, "Invalid URL format.")
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return UrlValidationResult(false, "Only strict https:// endpoints are allowed.")
        }

        val host = uri.host?.lowercase()
        if (host.isNullOrBlank() || host.contains("..") || !host.contains(".")) {
            return UrlValidationResult(false, "Invalid public hostname.")
        }

        if (PRIVATE_HOST_PATTERNS.any { it.matches(host) }) {
            return UrlValidationResult(
                false,
                "Local, loopback, and private network addresses are blocked."
            )
        }

        return UrlValidationResult(true, normalizedUrl = uri.toASCIIString())
    }

    fun isValidYouTubeId(id: String): Boolean = YOUTUBE_ID_REGEX.matches(id)

    fun hashPin(pin: String): String {
        val salted = "trick_a4if_tube_pin_v1::$pin"
        val bytes = MessageDigest.getInstance("SHA-256").digest(salted.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun sanitizeFilename(name: String, extension: String): String {
        val base = name.replace(Regex("[^a-zA-Z0-9\\-_ ]"), "_")
            .trim()
            .take(48)
            .ifBlank { "media_${System.currentTimeMillis()}" }
        return "$base.$extension"
    }
}
