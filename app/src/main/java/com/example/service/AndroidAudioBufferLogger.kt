package com.example.service

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.util.MediaContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class PreloadEventRecord(
    val timestampMs: Long,
    val mediaId: String,
    val host: String,
    val status: String,
    val httpCode: Int = 0,
    val contentType: String = "",
    val sniffedContainer: MediaContainer = MediaContainer.UNKNOWN,
    val preloadedBytes: Int = 0,
    val totalBytes: Long = -1L,
    val supportsRanges: Boolean = false,
    val contentRange: String = "",
    val acceptRanges: String = "",
    val upstreamContentType: String = "",
    val elapsedMs: Long = 0L,
    val reason: String = ""
)

data class Mp3ChunkHeaderRecord(
    val timestampMs: Long,
    val mediaId: String,
    val sliceIndex: Int,
    val rangeHeader: String,
    val httpCode: Int,
    val rawContentType: String,
    val candidateMime: String,
    val contentRange: String,
    val contentLength: Long,
    val accepted: Boolean,
    val source: String = "download",
    val reason: String = ""
)

data class Mp3FormatResolutionRecord(
    val timestampMs: Long,
    val mediaId: String,
    val sniffedContainer: MediaContainer,
    val ftypMajorBrand: String,
    val ftypCompatibleBrands: List<String>,
    val candidateMime: String,
    val responseContentType: String,
    val resolvedMime: String,
    val resolvedExtension: String,
    val isAudio: Boolean,
    val mismatchCorrected: Boolean
)

data class AudioBufferDiagnosticSnapshot(
    val preloadAttempts: Long = 0L,
    val preloadSuccesses: Long = 0L,
    val preloadRejections: Long = 0L,
    val preloadFallbacks: Long = 0L,
    val preloadHitRatePercent: Double = 0.0,
    val totalPreloadedBytes: Long = 0L,
    val averagePreloadLatencyMs: Long = 0L,
    val minPreloadLatencyMs: Long = 0L,
    val maxPreloadLatencyMs: Long = 0L,
    val p95PreloadLatencyMs: Long = 0L,
    val ramBufferHits: Long = 0L,
    val ramBufferBytesServed: Long = 0L,
    val rangeWindowCacheHits: Long = 0L,
    val rangeWindowNetworkFetches: Long = 0L,
    val rangeWindowBytesFetched: Long = 0L,
    val ramHitRatioPercent: Double = 0.0,
    val mp3ChunkSuccessCount: Long = 0L,
    val mp3ChunkFailureCount: Long = 0L,
    val mp3ChunkSuccessRatePercent: Double = 0.0,
    val mp3MimeMismatchCount: Long = 0L,
    val recentPreloadEvents: List<PreloadEventRecord> = emptyList(),
    val recentMp3ChunkHeaders: List<Mp3ChunkHeaderRecord> = emptyList(),
    val recentFormatResolutions: List<Mp3FormatResolutionRecord> = emptyList()
)

object AndroidAudioBufferLogger {
    private const val TAG = "AndroidAudioBufLog"
    private const val MAX_HISTORY = 50
    private const val MAX_LATENCY_SAMPLES = 200
    private const val MAX_LOG_FILE_BYTES = 512 * 1024L
    private const val AUTO_FLUSH_INTERVAL_MS = 8_000L

    private val lock = Any()
    private val _snapshot = MutableStateFlow(AudioBufferDiagnosticSnapshot())
    val snapshot: StateFlow<AudioBufferDiagnosticSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var lastAutoFlushAtMs: Long = 0L
    private val flushScheduled = AtomicBoolean(false)
    private val diskExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AudioBufferLoggerDisk").apply { isDaemon = true }
    }

    private var preloadLatencySumMs: Long = 0L
    private var preloadLatencyCount: Long = 0L
    private val preloadLatencySamples = ArrayDeque<Long>()

    private val preloadEvents = ArrayDeque<PreloadEventRecord>()
    private val mp3ChunkHeaders = ArrayDeque<Mp3ChunkHeaderRecord>()
    private val formatResolutions = ArrayDeque<Mp3FormatResolutionRecord>()

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    private fun maybeScheduleAutoFlush() {
        val ctx = appContext ?: return
        val now = System.currentTimeMillis()
        if (now - lastAutoFlushAtMs < AUTO_FLUSH_INTERVAL_MS) return
        if (!flushScheduled.compareAndSet(false, true)) return
        diskExecutor.execute {
            try {
                writeDiagnosticLogFile(ctx)
                lastAutoFlushAtMs = System.currentTimeMillis()
            } catch (e: Exception) {
                runCatching { Log.w(TAG, "Auto-flush diagnostics skipped: ${e.message}") }
            } finally {
                flushScheduled.set(false)
            }
        }
    }

    private fun extractHostSafe(url: String): String {
        if (url.isBlank()) return ""
        return runCatching { URI(url).host.orEmpty() }.getOrDefault("")
    }

    private fun <T> appendBounded(queue: ArrayDeque<T>, item: T, limit: Int = MAX_HISTORY): List<T> {
        if (queue.size >= limit) {
            queue.removeFirst()
        }
        queue.addLast(item)
        return queue.toList()
    }

    private fun computePercentage(numerator: Long, denominator: Long): Double {
        if (denominator <= 0L) return 0.0
        return (numerator.toDouble() * 100.0) / denominator.toDouble()
    }

    private fun computeRamHitRatio(ramHits: Long, windowCacheHits: Long, windowNetworkFetches: Long): Double {
        return computePercentage(ramHits, ramHits + windowCacheHits + windowNetworkFetches)
    }

    private fun computeP95LatencyMs(): Long {
        if (preloadLatencySamples.isEmpty()) return 0L
        val sorted = preloadLatencySamples.sorted()
        val idx = ((sorted.size - 1) * 95) / 100
        return sorted[idx.coerceIn(0, sorted.lastIndex)]
    }

    fun recordPreloadReady(
        mediaId: String,
        url: String,
        preloadedBytes: Int,
        totalBytes: Long,
        httpCode: Int,
        contentType: String,
        sniffedContainer: MediaContainer,
        supportsRanges: Boolean,
        elapsedMs: Long,
        contentRange: String = "",
        acceptRanges: String = "",
        upstreamContentType: String = ""
    ) {
        val host = extractHostSafe(url)
        val safeElapsed = elapsedMs.coerceAtLeast(0L)
        val record = PreloadEventRecord(
            timestampMs = System.currentTimeMillis(),
            mediaId = mediaId,
            host = host,
            status = "READY",
            httpCode = httpCode,
            contentType = contentType,
            sniffedContainer = sniffedContainer,
            preloadedBytes = preloadedBytes,
            totalBytes = totalBytes,
            supportsRanges = supportsRanges,
            contentRange = contentRange,
            acceptRanges = acceptRanges,
            upstreamContentType = upstreamContentType,
            elapsedMs = safeElapsed
        )
        synchronized(lock) {
            preloadLatencySumMs += safeElapsed
            preloadLatencyCount += 1L
            appendBounded(preloadLatencySamples, safeElapsed, MAX_LATENCY_SAMPLES)
            val cur = _snapshot.value
            val nextAttempts = cur.preloadAttempts + 1L
            val nextSuccesses = cur.preloadSuccesses + 1L
            val minLat = if (cur.minPreloadLatencyMs == 0L) safeElapsed else minOf(cur.minPreloadLatencyMs, safeElapsed)
            val maxLat = maxOf(cur.maxPreloadLatencyMs, safeElapsed)
            val updatedEvents = appendBounded(preloadEvents, record)
            _snapshot.value = cur.copy(
                preloadAttempts = nextAttempts,
                preloadSuccesses = nextSuccesses,
                preloadHitRatePercent = computePercentage(nextSuccesses, nextAttempts),
                totalPreloadedBytes = cur.totalPreloadedBytes + preloadedBytes.coerceAtLeast(0),
                averagePreloadLatencyMs = preloadLatencySumMs / preloadLatencyCount.coerceAtLeast(1L),
                minPreloadLatencyMs = minLat,
                maxPreloadLatencyMs = maxLat,
                p95PreloadLatencyMs = computeP95LatencyMs(),
                recentPreloadEvents = updatedEvents
            )
        }
        maybeScheduleAutoFlush()
        runCatching {
            Log.i(
                TAG,
                "[500KB Preload READY] mediaId=$mediaId host=$host bytes=$preloadedBytes total=$totalBytes " +
                    "http=$httpCode ct=$contentType cr=$contentRange ar=$acceptRanges " +
                    "container=$sniffedContainer ranges=$supportsRanges elapsed=${safeElapsed}ms"
            )
        }
    }

    fun recordPreloadRejected(
        mediaId: String,
        url: String,
        httpCode: Int,
        contentType: String,
        reason: String,
        elapsedMs: Long,
        contentRange: String = "",
        acceptRanges: String = "",
        upstreamContentType: String = ""
    ) {
        val host = extractHostSafe(url)
        val record = PreloadEventRecord(
            timestampMs = System.currentTimeMillis(),
            mediaId = mediaId,
            host = host,
            status = "REJECTED",
            httpCode = httpCode,
            contentType = contentType,
            contentRange = contentRange,
            acceptRanges = acceptRanges,
            upstreamContentType = upstreamContentType,
            elapsedMs = elapsedMs.coerceAtLeast(0L),
            reason = reason
        )
        synchronized(lock) {
            val cur = _snapshot.value
            val nextAttempts = cur.preloadAttempts + 1L
            val updatedEvents = appendBounded(preloadEvents, record)
            _snapshot.value = cur.copy(
                preloadAttempts = nextAttempts,
                preloadRejections = cur.preloadRejections + 1L,
                preloadHitRatePercent = computePercentage(cur.preloadSuccesses, nextAttempts),
                recentPreloadEvents = updatedEvents
            )
        }
        maybeScheduleAutoFlush()
        runCatching {
            Log.w(
                TAG,
                "[500KB Preload REJECTED] mediaId=$mediaId host=$host http=$httpCode ct=$contentType " +
                    "reason=$reason elapsed=${elapsedMs}ms"
            )
        }
    }

    fun recordPreloadFallback(
        mediaId: String,
        url: String,
        reason: String,
        elapsedMs: Long
    ) {
        val host = extractHostSafe(url)
        val record = PreloadEventRecord(
            timestampMs = System.currentTimeMillis(),
            mediaId = mediaId,
            host = host,
            status = "FALLBACK",
            elapsedMs = elapsedMs.coerceAtLeast(0L),
            reason = reason
        )
        synchronized(lock) {
            val cur = _snapshot.value
            val nextAttempts = cur.preloadAttempts + 1L
            val updatedEvents = appendBounded(preloadEvents, record)
            _snapshot.value = cur.copy(
                preloadAttempts = nextAttempts,
                preloadFallbacks = cur.preloadFallbacks + 1L,
                preloadHitRatePercent = computePercentage(cur.preloadSuccesses, nextAttempts),
                recentPreloadEvents = updatedEvents
            )
        }
        runCatching {
            Log.w(
                TAG,
                "[500KB Preload FALLBACK] mediaId=$mediaId host=$host reason=$reason elapsed=${elapsedMs}ms"
            )
        }
    }

    fun recordRamBufferHit(
        mediaId: String,
        position: Long,
        bytesServed: Int
    ) {
        if (bytesServed <= 0) return
        synchronized(lock) {
            val cur = _snapshot.value
            val newRamHits = cur.ramBufferHits + 1L
            val newBytesServed = cur.ramBufferBytesServed + bytesServed.toLong()
            _snapshot.value = cur.copy(
                ramBufferHits = newRamHits,
                ramBufferBytesServed = newBytesServed,
                ramHitRatioPercent = computeRamHitRatio(
                    ramHits = newRamHits,
                    windowCacheHits = cur.rangeWindowCacheHits,
                    windowNetworkFetches = cur.rangeWindowNetworkFetches
                )
            )
        }
        if (position == 0L) {
            runCatching {
                Log.i(TAG, "[500KB RAM Hit] mediaId=$mediaId pos=0 bytes=$bytesServed (0ms RAM start)")
            }
        }
    }

    fun recordRangeWindowRead(
        mediaId: String,
        rangeStart: Long,
        rangeEnd: Long,
        bytesRead: Int,
        cacheHit: Boolean,
        httpCode: Int = 206,
        contentType: String = "",
        elapsedMs: Long = 0L
    ) {
        synchronized(lock) {
            val cur = _snapshot.value
            val newWindowCacheHits = if (cacheHit) cur.rangeWindowCacheHits + 1L else cur.rangeWindowCacheHits
            val newNetworkFetches = if (!cacheHit) cur.rangeWindowNetworkFetches + 1L else cur.rangeWindowNetworkFetches
            val newBytesFetched = if (!cacheHit) cur.rangeWindowBytesFetched + bytesRead.coerceAtLeast(0).toLong() else cur.rangeWindowBytesFetched
            _snapshot.value = cur.copy(
                rangeWindowCacheHits = newWindowCacheHits,
                rangeWindowNetworkFetches = newNetworkFetches,
                rangeWindowBytesFetched = newBytesFetched,
                ramHitRatioPercent = computeRamHitRatio(
                    ramHits = cur.ramBufferHits,
                    windowCacheHits = newWindowCacheHits,
                    windowNetworkFetches = newNetworkFetches
                )
            )
        }
        if (!cacheHit) {
            runCatching {
                Log.i(
                    TAG,
                    "[Range Window Fetch] mediaId=$mediaId bytes=$rangeStart-$rangeEnd fetched=$bytesRead " +
                        "http=$httpCode ct=$contentType elapsed=${elapsedMs}ms"
                )
            }
        }
    }

    fun recordMp3ChunkHeader(
        mediaId: String,
        sliceIndex: Int,
        rangeHeader: String,
        httpCode: Int,
        rawContentType: String,
        candidateMime: String,
        contentRange: String,
        contentLength: Long,
        accepted: Boolean,
        reason: String = "",
        source: String = "download"
    ) {
        val record = Mp3ChunkHeaderRecord(
            timestampMs = System.currentTimeMillis(),
            mediaId = mediaId,
            sliceIndex = sliceIndex,
            rangeHeader = rangeHeader,
            httpCode = httpCode,
            rawContentType = rawContentType,
            candidateMime = candidateMime,
            contentRange = contentRange,
            contentLength = contentLength,
            accepted = accepted,
            source = source,
            reason = reason
        )
        synchronized(lock) {
            val cur = _snapshot.value
            val nextSuccess = if (accepted) cur.mp3ChunkSuccessCount + 1L else cur.mp3ChunkSuccessCount
            val nextFail = if (!accepted) cur.mp3ChunkFailureCount + 1L else cur.mp3ChunkFailureCount
            val updatedHeaders = appendBounded(mp3ChunkHeaders, record)
            _snapshot.value = cur.copy(
                mp3ChunkSuccessCount = nextSuccess,
                mp3ChunkFailureCount = nextFail,
                mp3ChunkSuccessRatePercent = computePercentage(nextSuccess, nextSuccess + nextFail),
                recentMp3ChunkHeaders = updatedHeaders
            )
        }
        maybeScheduleAutoFlush()
        runCatching {
            val msg = "[MP3 Chunk/$source] mediaId=$mediaId slice=$sliceIndex range=$rangeHeader " +
                "http=$httpCode ct=$rawContentType candidateMime=$candidateMime " +
                "contentRange=$contentRange contentLength=$contentLength accepted=$accepted" +
                if (reason.isNotBlank()) " reason=$reason" else ""
            if (accepted) Log.i(TAG, msg) else Log.w(TAG, msg)
        }
    }

    fun recordMp3FormatResolution(
        mediaId: String,
        sniffedContainer: MediaContainer,
        ftypMajorBrand: String,
        ftypCompatibleBrands: List<String>,
        candidateMime: String,
        responseContentType: String,
        resolvedMime: String,
        resolvedExtension: String,
        isAudio: Boolean
    ) {
        val cleanResp = responseContentType.substringBefore(";").trim().lowercase()
        val cleanResolved = resolvedMime.substringBefore(";").trim().lowercase()
        val mismatchCorrected = cleanResp.isNotBlank() && cleanResp != cleanResolved

        val record = Mp3FormatResolutionRecord(
            timestampMs = System.currentTimeMillis(),
            mediaId = mediaId,
            sniffedContainer = sniffedContainer,
            ftypMajorBrand = ftypMajorBrand,
            ftypCompatibleBrands = ftypCompatibleBrands,
            candidateMime = candidateMime,
            responseContentType = responseContentType,
            resolvedMime = resolvedMime,
            resolvedExtension = resolvedExtension,
            isAudio = isAudio,
            mismatchCorrected = mismatchCorrected
        )
        synchronized(lock) {
            val cur = _snapshot.value
            val updated = appendBounded(formatResolutions, record)
            _snapshot.value = cur.copy(
                mp3MimeMismatchCount = if (mismatchCorrected) cur.mp3MimeMismatchCount + 1L else cur.mp3MimeMismatchCount,
                recentFormatResolutions = updated
            )
        }
        runCatching {
            Log.i(
                TAG,
                "[MP3 Format Resolve] mediaId=$mediaId container=$sniffedContainer " +
                    "ftyp=$ftypMajorBrand(${ftypCompatibleBrands.joinToString(",")}) " +
                    "candidate=$candidateMime responseCt=$responseContentType " +
                    "resolved=$resolvedMime (.$resolvedExtension) isAudio=$isAudio mismatchCorrected=$mismatchCorrected"
            )
        }
    }

    fun computeTuningRecommendations(
        s: AudioBufferDiagnosticSnapshot = _snapshot.value
    ): List<String> {
        val hints = mutableListOf<String>()
        if (s.preloadAttempts >= 2L && s.preloadHitRatePercent < 75.0) {
            hints.add(
                "Preload hit rate is ${String.format(Locale.US, "%.0f", s.preloadHitRatePercent)}% " +
                    "(${s.preloadRejections} rejected); prioritize proxy/M4A mirrors earlier."
            )
        }
        if (s.p95PreloadLatencyMs > 500L) {
            hints.add(
                "P95 500KB preload latency is ${s.p95PreloadLatencyMs}ms; consider lowering initial burst or warming mirror DNS."
            )
        }
        if (s.mp3ChunkFailureCount > 0L && s.mp3ChunkSuccessRatePercent < 90.0) {
            hints.add(
                "MP3 chunk success rate is ${String.format(Locale.US, "%.0f", s.mp3ChunkSuccessRatePercent)}% " +
                    "(${s.mp3ChunkFailureCount} failed); inspect Content-Type/403 chunk headers."
            )
        }
        if (s.mp3MimeMismatchCount > 0L) {
            hints.add(
                "${s.mp3MimeMismatchCount} M4A/MP3 Content-Type mismatch(es) auto-corrected via ftyp/magic sniffing."
            )
        }
        if (hints.isEmpty() && (s.preloadSuccesses > 0L || s.mp3ChunkSuccessCount > 0L)) {
            hints.add(
                "500KB preload buffer healthy (${String.format(Locale.US, "%.0f", s.preloadHitRatePercent)}% hit, " +
                    "p95 ${s.p95PreloadLatencyMs}ms)."
            )
        }
        return hints
    }

    fun formatDiagnosticReport(): String {
        val s = _snapshot.value
        val hints = computeTuningRecommendations(s)
        return buildString {
            append("AudioBufferDiagnostics(")
            append("preloads=${s.preloadSuccesses}/${s.preloadAttempts}, ")
            append("preloadHitRate=${String.format(Locale.US, "%.1f", s.preloadHitRatePercent)}%, ")
            append("rejected=${s.preloadRejections}, ")
            append("avgLatencyMs=${s.averagePreloadLatencyMs}, ")
            append("p95LatencyMs=${s.p95PreloadLatencyMs}, ")
            append("ramHits=${s.ramBufferHits}, ")
            append("ramBytes=${s.ramBufferBytesServed}, ")
            append("ramHitRatio=${String.format(Locale.US, "%.1f", s.ramHitRatioPercent)}%, ")
            append("windowCacheHits=${s.rangeWindowCacheHits}, ")
            append("windowFetches=${s.rangeWindowNetworkFetches}, ")
            append("mp3ChunksOk=${s.mp3ChunkSuccessCount}, ")
            append("mp3ChunksFail=${s.mp3ChunkFailureCount}, ")
            append("mp3ChunkSuccessRate=${String.format(Locale.US, "%.1f", s.mp3ChunkSuccessRatePercent)}%, ")
            append("mimeMismatchesCorrected=${s.mp3MimeMismatchCount}")
            if (hints.isNotEmpty()) {
                append(", tuning=[${hints.joinToString("; ")}]")
            }
            append(")")
        }
    }

    fun exportJsonReport(): String {
        val s = _snapshot.value
        val root = JSONObject().apply {
            put("generatedAtMs", System.currentTimeMillis())
            put("preloadBufferTargetBytes", AudioStreamPreloader.PRELOAD_BUFFER_BYTES)
            put("summary", JSONObject().apply {
                put("preloadAttempts", s.preloadAttempts)
                put("preloadSuccesses", s.preloadSuccesses)
                put("preloadRejections", s.preloadRejections)
                put("preloadFallbacks", s.preloadFallbacks)
                put("preloadHitRatePercent", s.preloadHitRatePercent)
                put("totalPreloadedBytes", s.totalPreloadedBytes)
                put("averagePreloadLatencyMs", s.averagePreloadLatencyMs)
                put("minPreloadLatencyMs", s.minPreloadLatencyMs)
                put("maxPreloadLatencyMs", s.maxPreloadLatencyMs)
                put("p95PreloadLatencyMs", s.p95PreloadLatencyMs)
                put("ramBufferHits", s.ramBufferHits)
                put("ramBufferBytesServed", s.ramBufferBytesServed)
                put("ramHitRatioPercent", s.ramHitRatioPercent)
                put("rangeWindowCacheHits", s.rangeWindowCacheHits)
                put("rangeWindowNetworkFetches", s.rangeWindowNetworkFetches)
                put("rangeWindowBytesFetched", s.rangeWindowBytesFetched)
                put("mp3ChunkSuccessCount", s.mp3ChunkSuccessCount)
                put("mp3ChunkFailureCount", s.mp3ChunkFailureCount)
                put("mp3ChunkSuccessRatePercent", s.mp3ChunkSuccessRatePercent)
                put("mp3MimeMismatchCount", s.mp3MimeMismatchCount)
            })
            put("tuningRecommendations", JSONArray(computeTuningRecommendations(s)))
            put("recentPreloadEvents", JSONArray().apply {
                s.recentPreloadEvents.forEach { ev ->
                    put(JSONObject().apply {
                        put("timestampMs", ev.timestampMs)
                        put("mediaId", ev.mediaId)
                        put("host", ev.host)
                        put("status", ev.status)
                        put("httpCode", ev.httpCode)
                        put("contentType", ev.contentType)
                        put("contentRange", ev.contentRange)
                        put("acceptRanges", ev.acceptRanges)
                        put("upstreamContentType", ev.upstreamContentType)
                        put("sniffedContainer", ev.sniffedContainer.name)
                        put("preloadedBytes", ev.preloadedBytes)
                        put("totalBytes", ev.totalBytes)
                        put("supportsRanges", ev.supportsRanges)
                        put("elapsedMs", ev.elapsedMs)
                        put("reason", ev.reason)
                    })
                }
            })
            put("recentMp3ChunkHeaders", JSONArray().apply {
                s.recentMp3ChunkHeaders.forEach { ch ->
                    put(JSONObject().apply {
                        put("timestampMs", ch.timestampMs)
                        put("mediaId", ch.mediaId)
                        put("source", ch.source)
                        put("sliceIndex", ch.sliceIndex)
                        put("rangeHeader", ch.rangeHeader)
                        put("httpCode", ch.httpCode)
                        put("rawContentType", ch.rawContentType)
                        put("candidateMime", ch.candidateMime)
                        put("contentRange", ch.contentRange)
                        put("contentLength", ch.contentLength)
                        put("accepted", ch.accepted)
                        put("reason", ch.reason)
                    })
                }
            })
            put("recentFormatResolutions", JSONArray().apply {
                s.recentFormatResolutions.forEach { res ->
                    put(JSONObject().apply {
                        put("timestampMs", res.timestampMs)
                        put("mediaId", res.mediaId)
                        put("sniffedContainer", res.sniffedContainer.name)
                        put("ftypMajorBrand", res.ftypMajorBrand)
                        put("ftypCompatibleBrands", JSONArray(res.ftypCompatibleBrands))
                        put("candidateMime", res.candidateMime)
                        put("responseContentType", res.responseContentType)
                        put("resolvedMime", res.resolvedMime)
                        put("resolvedExtension", res.resolvedExtension)
                        put("isAudio", res.isAudio)
                        put("mismatchCorrected", res.mismatchCorrected)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun writeDiagnosticLogFile(context: Context): File {
        val dir = File(context.filesDir, "diagnostics").apply { mkdirs() }
        val latestFile = File(dir, "audio_buffer_metrics.json")
        val json = exportJsonReport()
        latestFile.writeText(json, Charsets.UTF_8)

        val historyFile = File(dir, "audio_buffer_history.jsonl")
        if (historyFile.exists() && historyFile.length() > MAX_LOG_FILE_BYTES) {
            val rotated = File(dir, "audio_buffer_history.prev.jsonl")
            if (rotated.exists()) rotated.delete()
            historyFile.renameTo(rotated)
        }
        val compactLine = JSONObject(json).toString() + "\n"
        historyFile.appendText(compactLine, Charsets.UTF_8)
        return latestFile
    }

    fun readPersistedDiagnosticLog(context: Context): String? {
        val latestFile = File(File(context.filesDir, "diagnostics"), "audio_buffer_metrics.json")
        return if (latestFile.exists()) runCatching { latestFile.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    fun createShareDiagnosticsIntent(): Intent {
        val report = exportJsonReport()
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "TRICK A4IF TUBE — MP3 Audio Buffer Diagnostics")
            putExtra(Intent.EXTRA_TEXT, report)
        }
    }

    fun reset() {
        synchronized(lock) {
            preloadLatencySumMs = 0L
            preloadLatencyCount = 0L
            preloadLatencySamples.clear()
            preloadEvents.clear()
            mp3ChunkHeaders.clear()
            formatResolutions.clear()
            _snapshot.value = AudioBufferDiagnosticSnapshot()
        }
    }
}
