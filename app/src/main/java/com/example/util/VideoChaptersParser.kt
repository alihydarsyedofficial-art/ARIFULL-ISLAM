package com.example.util

data class VideoChapter(
    val title: String,
    val startSec: Int
) {
    val formattedTime: String
        get() = formatTimestamp(startSec)

    companion object {
        fun formatTimestamp(totalSec: Int): String {
            val s = totalSec.coerceAtLeast(0)
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
        }
    }
}

/**
 * Parses real YouTube video chapter timestamps from a video description
 * (supports `0:00 Intro`, `1:23 - Topic`, `[01:02:03] Ending`).
 */
object VideoChaptersParser {

    private val lineTimestampRegex = Regex(
        """^\s*[\[\(]?(\d{1,2}):(\d{2})(?::(\d{2}))?[\]\)]?\s*[-–—:|•]?\s*(.{2,90}?)\s*$"""
    )

    fun parse(description: String?): List<VideoChapter> {
        if (description.isNullOrBlank()) return emptyList()
        val found = LinkedHashMap<Int, String>()
        for (rawLine in description.lines()) {
            val match = lineTimestampRegex.find(rawLine) ?: continue
            val g1 = match.groupValues[1].toIntOrNull() ?: continue
            val g2 = match.groupValues[2].toIntOrNull() ?: continue
            val g3Raw = match.groupValues[3]
            val startSec = if (g3Raw.isNotEmpty()) {
                val g3 = g3Raw.toIntOrNull() ?: continue
                if (g2 >= 60 || g3 >= 60) continue
                g1 * 3600 + g2 * 60 + g3
            } else {
                if (g2 >= 60) continue
                g1 * 60 + g2
            }
            val title = match.groupValues[4].trim().trimEnd('-', '–', '—', ':')
            if (title.length >= 2 && !found.containsKey(startSec)) {
                found[startSec] = title
            }
        }
        val sorted = found.entries.sortedBy { it.key }.map { VideoChapter(it.value, it.key) }
        return if (sorted.size >= 2) sorted else emptyList()
    }

    fun activeChapterIndex(chapters: List<VideoChapter>, currentSec: Int): Int {
        if (chapters.isEmpty()) return -1
        var idx = 0
        for (i in chapters.indices) {
            if (currentSec >= chapters[i].startSec) idx = i else break
        }
        return idx
    }
}
