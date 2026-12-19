package com.example.util

import java.io.File

data class DownloadHealthReport(
    val healthy: Boolean,
    val reason: String,
    val shouldAutoRepair: Boolean
)

/**
 * Real file integrity & stall monitor for offline downloads (Android APK).
 * Detects 0-byte, truncated, or HTML-error payloads masquerading as MP4/M4A/MP3 files.
 */
object DownloadHealthRepair {

    private const val MIN_VALID_MEDIA_BYTES = 16 * 1024L

    fun inspectFile(path: String?): DownloadHealthReport {
        if (path.isNullOrBlank()) {
            return DownloadHealthReport(false, "Missing local file path", true)
        }
        val file = File(path)
        if (!file.exists()) {
            return DownloadHealthReport(false, "File missing on disk", true)
        }
        val len = file.length()
        if (len <= 0L) {
            return DownloadHealthReport(false, "Empty (0 byte) download", true)
        }
        if (len < MIN_VALID_MEDIA_BYTES) {
            val head = runCatching {
                file.inputStream().use { input ->
                    val buf = ByteArray(128)
                    val read = input.read(buf)
                    if (read > 0) String(buf, 0, read, Charsets.UTF_8).lowercase() else ""
                }
            }.getOrDefault("")
            if (head.contains("<!doctype") || head.contains("<html") || head.contains("\"error\"")) {
                return DownloadHealthReport(false, "Corrupted error page saved instead of media", true)
            }
            return DownloadHealthReport(false, "File appears truncated ($len bytes)", true)
        }
        return DownloadHealthReport(true, "Healthy (${len / 1024} KB)", false)
    }

    fun isStalled(lastBytes: Long, currentBytes: Long, elapsedSinceProgressMs: Long, thresholdMs: Long = 18_000L): Boolean {
        return currentBytes <= lastBytes && elapsedSinceProgressMs >= thresholdMs
    }
}
