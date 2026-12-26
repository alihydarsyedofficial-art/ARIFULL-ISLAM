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

    private val BLOCKED_HOST_SUFFIXES = listOf(
        ".local",
        ".internal",
        ".lan",
        ".home",
        ".localhost"
    )

    private val BLOCKED_EXACT_HOSTS = setOf(
        "localhost",
        "ip6-localhost",
        "ip6-loopback",
        "metadata.google.internal",
        "metadata.goog",
        "metadata",
        "instance-data"
    )

    private fun parseIpv4Part(part: String): Long? {
        if (part.isEmpty()) return null
        return try {
            when {
                part.startsWith("0x", ignoreCase = true) -> part.substring(2).toLong(16)
                part.length > 1 && part.startsWith("0") -> part.toLong(8)
                else -> part.toLong(10)
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun parseAlternateIpv4(host: String): IntArray? {
        if (host.isEmpty() || !host.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == 'x' || it == 'X' || it == '.' }) {
            return null
        }
        val parts = host.split(".")
        if (parts.isEmpty() || parts.size > 4 || parts.any { it.isEmpty() }) return null
        val nums = parts.map { parseIpv4Part(it) ?: return null }
        val ipVal: Long = when (nums.size) {
            1 -> {
                if (nums[0] < 0 || nums[0] > 0xFFFFFFFFL) return null
                nums[0]
            }
            2 -> {
                if (nums[0] !in 0..255 || nums[1] !in 0..0xFFFFFFL) return null
                (nums[0] shl 24) or nums[1]
            }
            3 -> {
                if (nums[0] !in 0..255 || nums[1] !in 0..255 || nums[2] !in 0..0xFFFFL) return null
                (nums[0] shl 24) or (nums[1] shl 16) or nums[2]
            }
            4 -> {
                if (nums.any { it !in 0..255 }) return null
                (nums[0] shl 24) or (nums[1] shl 16) or (nums[2] shl 8) or nums[3]
            }
            else -> return null
        }
        return intArrayOf(
            ((ipVal ushr 24) and 0xFF).toInt(),
            ((ipVal ushr 16) and 0xFF).toInt(),
            ((ipVal ushr 8) and 0xFF).toInt(),
            (ipVal and 0xFF).toInt()
        )
    }

    private fun isPrivateIpv4(octets: IntArray): Boolean {
        val a = octets[0]
        val b = octets[1]
        if (a == 0 || a == 10 || a == 127) return true
        if (a == 100 && b in 64..127) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 192 && b == 0) return true
        if (a == 198 && (b == 18 || b == 19)) return true
        if (a >= 224) return true
        return false
    }

    fun isPrivateOrBlockedHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
        if (host.isEmpty()) return true
        if (host in BLOCKED_EXACT_HOSTS) return true
        if (BLOCKED_HOST_SUFFIXES.any { host.endsWith(it) }) return true
        if (host == "::" || host == "::1" || host == "0:0:0:0:0:0:0:1" || host == "0:0:0:0:0:0:0:0") return true

        val ipv4 = parseAlternateIpv4(host)
        if (ipv4 != null) {
            return isPrivateIpv4(ipv4)
        }

        if (host.contains(":")) {
            val mappedDotted = Regex("^::ffff:([0-9a-fx.]+)$", RegexOption.IGNORE_CASE).matchEntire(host)
            if (mappedDotted != null) {
                val mappedIp = parseAlternateIpv4(mappedDotted.groupValues[1])
                return mappedIp == null || isPrivateIpv4(mappedIp)
            }
            val mappedHex = Regex("^::ffff:([0-9a-f]{1,4}):([0-9a-f]{1,4})$", RegexOption.IGNORE_CASE).matchEntire(host)
            if (mappedHex != null) {
                val hi = mappedHex.groupValues[1].toIntOrNull(16) ?: return true
                val lo = mappedHex.groupValues[2].toIntOrNull(16) ?: return true
                val mappedOctets = intArrayOf((hi ushr 8) and 0xFF, hi and 0xFF, (lo ushr 8) and 0xFF, lo and 0xFF)
                return isPrivateIpv4(mappedOctets)
            }
            if (host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe8") ||
                host.startsWith("fe9") || host.startsWith("fea") || host.startsWith("feb") ||
                host.startsWith("ff")
            ) {
                return true
            }
            return true
        }

        return false
    }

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

        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return UrlValidationResult(false, "Credentials in endpoint URLs are not allowed.")
        }

        val host = uri.host?.lowercase()
        if (host.isNullOrBlank() || host.contains("..") || !host.contains(".")) {
            return UrlValidationResult(false, "Invalid public hostname.")
        }

        if (isPrivateOrBlockedHost(host)) {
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
