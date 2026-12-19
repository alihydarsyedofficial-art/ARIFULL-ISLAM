package com.example.service

import android.media.MediaDataSource
import android.util.Log
import com.example.util.DownloadFormatResolver
import com.example.util.MediaContainer
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.math.min

data class AudioHeadPreloadResult(
    val ok: Boolean,
    val rejected: Boolean,
    val httpCode: Int = 0,
    val contentType: String = "",
    val sniffedContainer: MediaContainer = MediaContainer.UNKNOWN,
    val headBytes: ByteArray = ByteArray(0),
    val totalSize: Long = -1L,
    val supportsRanges: Boolean = false,
    val elapsedMs: Long = 0L,
    val error: String = ""
)

data class PrewarmedVideoHeadEntry(
    val videoId: String,
    val url: String,
    val userAgent: String,
    val isHls: Boolean,
    val preload: AudioHeadPreloadResult?,
    val verifiedAtMs: Long = System.currentTimeMillis()
)

object PrewarmedVideoHeadCache {
    private const val MAX_ENTRIES = 18
    private const val ENTRY_TTL_MS = 15 * 60 * 1000L
    private val map = object : LinkedHashMap<String, PrewarmedVideoHeadEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PrewarmedVideoHeadEntry>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(videoId: String): PrewarmedVideoHeadEntry? {
        if (videoId.isBlank()) return null
        val entry = map[videoId] ?: return null
        if (System.currentTimeMillis() - entry.verifiedAtMs > ENTRY_TTL_MS) {
            map.remove(videoId)
            return null
        }
        return entry
    }

    @Synchronized
    fun put(entry: PrewarmedVideoHeadEntry) {
        if (entry.videoId.isBlank() || entry.url.isBlank()) return
        map[entry.videoId] = entry
    }

    @Synchronized
    fun invalidate(videoId: String) {
        if (videoId.isNotBlank()) map.remove(videoId)
    }
}

object AudioStreamPreloader {
    private const val TAG = "Mp3AudioPreload"
    const val PRELOAD_BUFFER_BYTES = 500 * 1024
    const val VIDEO_PREBUFFER_BYTES = 256 * 1024
    const val VIDEO_PRELOAD_BUFFER_BYTES = 128 * 1024
    const val VIDEO_FAST_PROBE_BYTES = 4 * 1024
    const val VIDEO_INSTANT_PROBE_BYTES = 64 * 1024
    const val WINDOW_CHUNK_BYTES = 512 * 1024
    const val VIDEO_WINDOW_CHUNK_BYTES = 1536 * 1024

    fun createDefaultClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun createFastVideoPreloadClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2400, TimeUnit.MILLISECONDS)
        .readTimeout(3000, TimeUnit.MILLISECONDS)
        .callTimeout(3800, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun createStreamingClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun isBrowserUserAgent(ua: String): Boolean {
        val lower = ua.lowercase()
        return lower.contains("mozilla/5.0") &&
            !lower.contains("com.google.android.apps.youtube") &&
            !lower.contains("com.google.android.youtube") &&
            !lower.contains("com.google.ios.youtube")
    }

    internal fun buildAudioRequest(
        url: String,
        userAgent: String,
        rangeHeader: String?
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "*/*")
        if (userAgent.isNotBlank()) {
            builder.header("User-Agent", userAgent)
        }
        val lowerUrl = url.lowercase()
        val isGoogleMediaHost = lowerUrl.contains("googlevideo.com") || lowerUrl.contains("youtube.com")
        if (isBrowserUserAgent(userAgent) && isGoogleMediaHost) {
            builder.header("Origin", "https://www.youtube.com")
            builder.header("Referer", "https://www.youtube.com/")
        }
        if (!rangeHeader.isNullOrBlank()) {
            builder.header("Range", rangeHeader)
        }
        return builder.build()
    }

    private fun parseContentRangeTotal(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val slashIdx = contentRange.lastIndexOf('/')
        if (slashIdx < 0) return -1L
        return contentRange.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
    }

    private fun isRejectedContentType(rawContentType: String): Boolean {
        val clean = rawContentType.substringBefore(";").trim().lowercase()
        return clean.startsWith("text/") ||
            clean.contains("application/json") ||
            clean.contains("application/xml") ||
            clean.contains("mpegurl")
    }

    private fun looksLikeNonMediaText(bytes: ByteArray, length: Int): Boolean {
        if (length <= 0) return true
        val sample = String(bytes, 0, min(length, 128), Charsets.UTF_8).trimStart().lowercase()
        return sample.startsWith("<!doctype") ||
            sample.startsWith("<html") ||
            sample.startsWith("#extm3u") ||
            sample.startsWith("{")
    }

    fun preloadHead(
        client: OkHttpClient,
        url: String,
        userAgent: String,
        preloadBytes: Int = PRELOAD_BUFFER_BYTES,
        mediaId: String = ""
    ): AudioHeadPreloadResult {
        val targetCap = preloadBytes.coerceIn(VIDEO_FAST_PROBE_BYTES, 1024 * 1024)
        val startedAt = System.nanoTime()
        return try {
            val rangeHeader = "bytes=0-${targetCap - 1}"
            val req = buildAudioRequest(url, userAgent, rangeHeader)
            client.newCall(req).execute().use { res ->
                parsePreloadResponse(
                    res = res,
                    url = url,
                    rangeHeader = rangeHeader,
                    targetCap = targetCap,
                    mediaId = mediaId,
                    startedAt = startedAt
                )
            }
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
            AndroidAudioBufferLogger.recordPreloadFallback(
                mediaId = mediaId,
                url = url,
                reason = e.message ?: "Preload timeout",
                elapsedMs = elapsedMs
            )
            AudioHeadPreloadResult(
                ok = false,
                rejected = false,
                elapsedMs = elapsedMs,
                error = e.message ?: "Preload timeout"
            )
        }
    }

    suspend fun preloadHeadCancellable(
        client: OkHttpClient,
        url: String,
        userAgent: String,
        preloadBytes: Int = PRELOAD_BUFFER_BYTES,
        mediaId: String = ""
    ): AudioHeadPreloadResult = suspendCancellableCoroutine { cont ->
        val targetCap = preloadBytes.coerceIn(VIDEO_FAST_PROBE_BYTES, 1024 * 1024)
        val startedAt = System.nanoTime()
        val rangeHeader = "bytes=0-${targetCap - 1}"
        val req = buildAudioRequest(url, userAgent, rangeHeader)
        val call = client.newCall(req)
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isActive) return
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                if (!call.isCanceled()) {
                    AndroidAudioBufferLogger.recordPreloadFallback(
                        mediaId = mediaId,
                        url = url,
                        reason = e.message ?: "Preload timeout",
                        elapsedMs = elapsedMs
                    )
                }
                cont.resume(
                    AudioHeadPreloadResult(
                        ok = false,
                        rejected = false,
                        elapsedMs = elapsedMs,
                        error = e.message ?: "Preload timeout"
                    )
                )
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use { res ->
                        parsePreloadResponse(
                            res = res,
                            url = url,
                            rangeHeader = rangeHeader,
                            targetCap = targetCap,
                            mediaId = mediaId,
                            startedAt = startedAt
                        )
                    }
                } catch (e: Exception) {
                    val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                    if (!call.isCanceled()) {
                        AndroidAudioBufferLogger.recordPreloadFallback(
                            mediaId = mediaId,
                            url = url,
                            reason = e.message ?: "Preload timeout",
                            elapsedMs = elapsedMs
                        )
                    }
                    AudioHeadPreloadResult(
                        ok = false,
                        rejected = false,
                        elapsedMs = elapsedMs,
                        error = e.message ?: "Preload timeout"
                    )
                }
                if (cont.isActive) {
                    cont.resume(result)
                }
            }
        })
    }

    private fun parsePreloadResponse(
        res: Response,
        url: String,
        rangeHeader: String,
        targetCap: Int,
        mediaId: String,
        startedAt: Long
    ): AudioHeadPreloadResult {
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
        val rawCt = res.header("Content-Type").orEmpty().trim()
        val contentRange = res.header("Content-Range").orEmpty().trim()
        val acceptRangesRaw = res.header("Accept-Ranges").orEmpty().trim()
        val upstreamCt = res.header("X-Upstream-Content-Type").orEmpty().trim()
        val headerLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                if (!res.isSuccessful) {
                    val hardReject = res.code == 403 || res.code == 404 || res.code == 410 || res.code >= 500
                    AndroidAudioBufferLogger.recordPreloadRejected(
                        mediaId = mediaId,
                        url = url,
                        httpCode = res.code,
                        contentType = rawCt,
                        reason = "HTTP ${res.code}",
                        elapsedMs = elapsedMs,
                        contentRange = contentRange,
                        acceptRanges = acceptRangesRaw,
                        upstreamContentType = upstreamCt
                    )
                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                        mediaId = mediaId,
                        sliceIndex = 0,
                        rangeHeader = rangeHeader,
                        httpCode = res.code,
                        rawContentType = rawCt,
                        candidateMime = upstreamCt,
                        contentRange = contentRange,
                        contentLength = headerLen,
                        accepted = false,
                        reason = "HTTP ${res.code}",
                        source = "preload"
                    )
                    return AudioHeadPreloadResult(
                        ok = false,
                        rejected = hardReject,
                        httpCode = res.code,
                        contentType = rawCt,
                        elapsedMs = elapsedMs,
                        error = "HTTP ${res.code}"
                    )
                }

                if (isRejectedContentType(rawCt)) {
                    AndroidAudioBufferLogger.recordPreloadRejected(
                        mediaId = mediaId,
                        url = url,
                        httpCode = res.code,
                        contentType = rawCt,
                        reason = "Rejected content-type ($rawCt)",
                        elapsedMs = elapsedMs,
                        contentRange = contentRange,
                        acceptRanges = acceptRangesRaw,
                        upstreamContentType = upstreamCt
                    )
                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                        mediaId = mediaId,
                        sliceIndex = 0,
                        rangeHeader = rangeHeader,
                        httpCode = res.code,
                        rawContentType = rawCt,
                        candidateMime = upstreamCt,
                        contentRange = contentRange,
                        contentLength = headerLen,
                        accepted = false,
                        reason = "Rejected content-type ($rawCt)",
                        source = "preload"
                    )
                    return AudioHeadPreloadResult(
                        ok = false,
                        rejected = true,
                        httpCode = res.code,
                        contentType = rawCt,
                        elapsedMs = elapsedMs,
                        error = "Rejected content-type ($rawCt)"
                    )
                }

                val body = res.body ?: run {
                    AndroidAudioBufferLogger.recordPreloadRejected(
                        mediaId = mediaId,
                        url = url,
                        httpCode = res.code,
                        contentType = rawCt,
                        reason = "Empty body",
                        elapsedMs = elapsedMs,
                        contentRange = contentRange,
                        acceptRanges = acceptRangesRaw,
                        upstreamContentType = upstreamCt
                    )
                    return AudioHeadPreloadResult(
                        ok = false,
                        rejected = true,
                        httpCode = res.code,
                        contentType = rawCt,
                        elapsedMs = elapsedMs,
                        error = "Empty body"
                    )
                }

                val isPartial = res.code == 206
                val rangeTotal = if (isPartial) parseContentRangeTotal(contentRange) else -1L
                val resolvedHeaderLen = if (headerLen > 0L) headerLen else body.contentLength()
                val acceptRanges = acceptRangesRaw.lowercase()

                val out = ByteArrayOutputStream(min(targetCap, 64 * 1024))
                val buf = ByteArray(16 * 1024)
                var totalRead = 0
                var hitEof = false

                body.byteStream().use { input ->
                    while (totalRead < targetCap) {
                        val toRead = min(buf.size, targetCap - totalRead)
                        val read = input.read(buf, 0, toRead)
                        if (read <= 0) {
                            hitEof = true
                            break
                        }
                        out.write(buf, 0, read)
                        totalRead += read
                    }
                }

                val headBytes = out.toByteArray()
                val finalElapsedMs = (System.nanoTime() - startedAt) / 1_000_000L

                if (headBytes.size < 256 || looksLikeNonMediaText(headBytes, headBytes.size)) {
                    AndroidAudioBufferLogger.recordPreloadRejected(
                        mediaId = mediaId,
                        url = url,
                        httpCode = res.code,
                        contentType = rawCt,
                        reason = "Non-media payload (${headBytes.size}B)",
                        elapsedMs = finalElapsedMs,
                        contentRange = contentRange,
                        acceptRanges = acceptRangesRaw,
                        upstreamContentType = upstreamCt
                    )
                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                        mediaId = mediaId,
                        sliceIndex = 0,
                        rangeHeader = rangeHeader,
                        httpCode = res.code,
                        rawContentType = rawCt,
                        candidateMime = upstreamCt,
                        contentRange = contentRange,
                        contentLength = headBytes.size.toLong(),
                        accepted = false,
                        reason = "Non-media payload (${headBytes.size}B)",
                        source = "preload"
                    )
                    return AudioHeadPreloadResult(
                        ok = false,
                        rejected = true,
                        httpCode = res.code,
                        contentType = rawCt,
                        elapsedMs = finalElapsedMs,
                        error = "Non-media payload"
                    )
                }

                val container = DownloadFormatResolver.sniffContainer(headBytes, headBytes.size)
                val resolvedTotal = when {
                    rangeTotal > 0L -> rangeTotal
                    !isPartial && hitEof -> headBytes.size.toLong()
                    !isPartial && resolvedHeaderLen > 0L -> resolvedHeaderLen
                    else -> -1L
                }
                val supportsRanges = isPartial ||
                    acceptRanges.contains("bytes") ||
                    (resolvedTotal > 0L && resolvedTotal <= headBytes.size.toLong())

                AndroidAudioBufferLogger.recordPreloadReady(
                    mediaId = mediaId,
                    url = url,
                    preloadedBytes = headBytes.size,
                    totalBytes = resolvedTotal,
                    httpCode = res.code,
                    contentType = rawCt,
                    sniffedContainer = container,
                    supportsRanges = supportsRanges,
                    elapsedMs = finalElapsedMs,
                    contentRange = contentRange,
                    acceptRanges = acceptRangesRaw,
                    upstreamContentType = upstreamCt
                )
                AndroidAudioBufferLogger.recordMp3ChunkHeader(
                    mediaId = mediaId,
                    sliceIndex = 0,
                    rangeHeader = rangeHeader,
                    httpCode = res.code,
                    rawContentType = rawCt,
                    candidateMime = upstreamCt,
                    contentRange = contentRange,
                    contentLength = headBytes.size.toLong(),
                    accepted = true,
                    source = "preload"
                )

        return AudioHeadPreloadResult(
            ok = true,
            rejected = false,
            httpCode = res.code,
            contentType = rawCt,
            sniffedContainer = container,
            headBytes = headBytes,
            totalSize = resolvedTotal,
            supportsRanges = supportsRanges,
            elapsedMs = finalElapsedMs
        )
    }
}

class PrebufferedHttpMediaDataSource(
    private val client: OkHttpClient,
    private val url: String,
    private val userAgent: String,
    private val headBytes: ByteArray,
    private val totalLength: Long,
    private val windowBytes: Int = AudioStreamPreloader.WINDOW_CHUNK_BYTES,
    private val mediaId: String = "",
    private val streamClient: OkHttpClient = client
) : MediaDataSource() {

    private val lock = Any()
    private val prefetchLock = Any()

    @Volatile
    private var closed: Boolean = false

    // Multi-window LRU cache (up to 6 windows) prevents interleaved MP4 video+audio track reads
    // from thrashing and triggering synchronous HTTP Range fetches on every frame.
    private val windowLru = LinkedHashMap<Long, ByteArray>(8, 0.75f, true)
    private val maxCachedWindows = 6

    // Dedicated tail cache so MP4 moov-at-end seeks never evict sequential playback buffers
    private val tailPrefetchSizeBytes: Long = 192L * 1024L
    private var tailWindowStart: Long = -1L
    private var tailWindowBytes: ByteArray = ByteArray(0)
    private var tailPrefetchFuture: java.util.concurrent.Future<ByteArray?>? = null

    private var prefetchedWindowStart: Long = -1L
    private var prefetchedWindowBytes: ByteArray = ByteArray(0)
    private var prefetchInFlightStart: Long = -1L
    private var prefetchInFlightFuture: java.util.concurrent.Future<ByteArray?>? = null

    companion object {
        private val prefetchThreadCounter = AtomicInteger(1)
        private val SHARED_PREFETCH_EXECUTOR: ExecutorService = Executors.newFixedThreadPool(4) { runnable ->
            Thread(runnable, "MediaRangePrefetch-${prefetchThreadCounter.getAndIncrement()}").apply {
                isDaemon = true
            }
        }
    }

    private val activeCalls = Collections.synchronizedSet(mutableSetOf<Call>())

    /**
     * Trigger eager prefetch of BOTH the first streaming window after the RAM head AND the MP4 tail
     * (in case moov atom sits at the end of the file) so prepareAsync() completes from RAM with zero network stall.
     */
    fun startInitialPrefetch() {
        if (!closed && headBytes.isNotEmpty() && (totalLength <= 0L || headBytes.size.toLong() < totalLength)) {
            schedulePrefetch(headBytes.size.toLong())
            scheduleTailMetadataPrefetch()
        }
    }

    private fun scheduleTailMetadataPrefetch() {
        if (closed || SHARED_PREFETCH_EXECUTOR.isShutdown) return
        val headEnd = headBytes.size.toLong()
        if (totalLength <= headEnd + 32L * 1024L) return
        val targetStart = maxOf(headEnd, totalLength - tailPrefetchSizeBytes)
        val targetEnd = totalLength - 1L
        if (targetEnd <= targetStart) return
        synchronized(prefetchLock) {
            if (closed || SHARED_PREFETCH_EXECUTOR.isShutdown) return
            if (tailWindowBytes.isNotEmpty() || tailPrefetchFuture != null) return
            tailPrefetchFuture = runCatching {
                SHARED_PREFETCH_EXECUTOR.submit<ByteArray?> {
                    try {
                        if (closed) return@submit null
                        val bytes = fetchRangeWindow(targetStart, targetEnd)
                        if (!closed && bytes.isNotEmpty()) {
                            synchronized(lock) {
                                if (!closed && tailWindowBytes.isEmpty()) {
                                    tailWindowStart = targetStart
                                    tailWindowBytes = bytes
                                }
                            }
                            bytes
                        } else {
                            null
                        }
                    } catch (e: Exception) {
                        Log.d("PrebufferedAudio", "Async tail prefetch skipped at $targetStart: ${e.message}")
                        null
                    }
                }
            }.getOrNull()
        }
    }

    private fun putCachedWindowLocked(start: Long, bytes: ByteArray) {
        windowLru[start] = bytes
        while (windowLru.size > maxCachedWindows) {
            val eldestKey = windowLru.entries.iterator().next().key
            windowLru.remove(eldestKey)
        }
    }

    private fun findCachedWindowLocked(position: Long): Pair<Long, ByteArray>? {
        for ((wStart, wData) in windowLru) {
            if (position >= wStart && position < wStart + wData.size.toLong()) {
                // Touch entry to refresh LRU recency
                windowLru[wStart]
                return wStart to wData
            }
        }
        return null
    }

    override fun getSize(): Long = totalLength

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || size <= 0) return 0
        if (offset < 0 || offset + size > buffer.size) return -1
        if (position < 0L || (totalLength > 0L && position >= totalLength)) return -1

        if (position < headBytes.size.toLong()) {
            val headPos = position.toInt()
            val available = headBytes.size - headPos
            val toCopy = min(size, available)
            System.arraycopy(headBytes, headPos, buffer, offset, toCopy)
            AndroidAudioBufferLogger.recordRamBufferHit(
                mediaId = mediaId,
                position = position,
                bytesServed = toCopy
            )
            if (headPos + toCopy >= headBytes.size / 2) {
                schedulePrefetch(headBytes.size.toLong())
            }
            return toCopy
        }

        synchronized(lock) {
            if (closed) return -1
            val hit = findCachedWindowLocked(position)
            if (hit != null) {
                val (winStart, winData) = hit
                val rel = (position - winStart).toInt()
                val toCopy = min(size, winData.size - rel)
                System.arraycopy(winData, rel, buffer, offset, toCopy)
                AndroidAudioBufferLogger.recordRangeWindowRead(
                    mediaId = mediaId,
                    rangeStart = position,
                    rangeEnd = position + toCopy - 1L,
                    bytesRead = toCopy,
                    cacheHit = true
                )
                if (rel + toCopy >= winData.size / 2) {
                    schedulePrefetch(winStart + winData.size.toLong())
                }
                return toCopy
            }

            val tStart = tailWindowStart
            val tData = tailWindowBytes
            if (tStart >= 0L && position >= tStart && position < tStart + tData.size.toLong()) {
                val rel = (position - tStart).toInt()
                val toCopy = min(size, tData.size - rel)
                System.arraycopy(tData, rel, buffer, offset, toCopy)
                return toCopy
            }

            if (totalLength > tailPrefetchSizeBytes && position >= totalLength - tailPrefetchSizeBytes) {
                val pendingTail = synchronized(prefetchLock) { tailPrefetchFuture }
                if (pendingTail != null) {
                    val tailLoaded = runCatching { pendingTail.get(4, TimeUnit.SECONDS) }.getOrNull()
                    if (tailLoaded != null && tailLoaded.isNotEmpty()) {
                        val readyTailStart = tailWindowStart
                        val readyTailData = tailWindowBytes
                        if (readyTailStart >= 0L && position >= readyTailStart && position < readyTailStart + readyTailData.size.toLong()) {
                            val rel = (position - readyTailStart).toInt()
                            val toCopy = min(size, readyTailData.size - rel)
                            System.arraycopy(readyTailData, rel, buffer, offset, toCopy)
                            return toCopy
                        }
                    }
                }
            }

            // Promote completed prefetch OR coalesce with an already in-flight prefetch covering `position`
            val promoted: Pair<Long, ByteArray>? = run {
                var inFlightMatch: Pair<Long, java.util.concurrent.Future<ByteArray?>>? = null
                val ready = synchronized(prefetchLock) {
                    val pStart = prefetchedWindowStart
                    val pBytes = prefetchedWindowBytes
                    if (pStart >= 0L && position >= pStart && position < pStart + pBytes.size.toLong()) {
                        prefetchedWindowStart = -1L
                        prefetchedWindowBytes = ByteArray(0)
                        pStart to pBytes
                    } else {
                        val flightStart = prefetchInFlightStart
                        val flightFuture = prefetchInFlightFuture
                        if (
                            flightStart >= 0L &&
                            flightFuture != null &&
                            position >= flightStart &&
                            position < flightStart + windowBytes.toLong()
                        ) {
                            inFlightMatch = flightStart to flightFuture
                        }
                        null
                    }
                }
                if (ready != null) {
                    ready
                } else if (inFlightMatch != null) {
                    val (flightStart, future) = inFlightMatch!!
                    val awaited = runCatching { future.get(8, TimeUnit.SECONDS) }.getOrNull()
                    if (awaited != null && awaited.isNotEmpty() && position < flightStart + awaited.size.toLong()) {
                        synchronized(prefetchLock) {
                            if (prefetchedWindowStart == flightStart) {
                                prefetchedWindowStart = -1L
                                prefetchedWindowBytes = ByteArray(0)
                            }
                        }
                        flightStart to awaited
                    } else {
                        null
                    }
                } else {
                    null
                }
            }

            if (promoted != null) {
                putCachedWindowLocked(promoted.first, promoted.second)
                val rel = (position - promoted.first).toInt()
                val toCopy = min(size, promoted.second.size - rel)
                System.arraycopy(promoted.second, rel, buffer, offset, toCopy)
                AndroidAudioBufferLogger.recordRangeWindowRead(
                    mediaId = mediaId,
                    rangeStart = position,
                    rangeEnd = position + toCopy - 1L,
                    bytesRead = toCopy,
                    cacheHit = true
                )
                schedulePrefetch(promoted.first + promoted.second.size.toLong())
                return toCopy
            }

            val fetchStart = position
            val isTailMetadataRead = totalLength > windowBytes.toLong() * 2L &&
                position >= totalLength - windowBytes.toLong()
            val fetchEnd = if (isTailMetadataRead) {
                totalLength - 1L
            } else {
                computeWindowEnd(fetchStart)
            }
            if (totalLength > 0L && fetchStart >= totalLength) return -1

            val fetched = try {
                fetchRangeWindow(fetchStart, fetchEnd)
            } catch (e: IOException) {
                if (closed) return -1
                // Rethrow mid-stream IOException so MediaPlayer fires onError (and fails over to the next mirror)
                // rather than silently treating a network drop or expired URL as normal EOF (onCompletion).
                throw e
            }
            if (fetched.isEmpty()) return -1

            if (isTailMetadataRead) {
                tailWindowStart = fetchStart
                tailWindowBytes = fetched
            } else {
                putCachedWindowLocked(fetchStart, fetched)
                schedulePrefetch(fetchStart + fetched.size.toLong())
            }
            val toCopy = min(size, fetched.size)
            System.arraycopy(fetched, 0, buffer, offset, toCopy)
            return toCopy
        }
    }

    private fun computeWindowEnd(start: Long): Long {
        val rawEnd = start + windowBytes.toLong().coerceAtLeast(16L * 1024L) - 1L
        return if (totalLength > 0L) min(totalLength - 1L, rawEnd) else rawEnd
    }

    private fun schedulePrefetch(nextStart: Long) {
        if (closed || SHARED_PREFETCH_EXECUTOR.isShutdown || nextStart < 0L) return
        if (totalLength > 0L && nextStart >= totalLength) return
        synchronized(prefetchLock) {
            if (closed || SHARED_PREFETCH_EXECUTOR.isShutdown) return
            if (prefetchedWindowStart == nextStart && prefetchedWindowBytes.isNotEmpty()) return
            if (prefetchInFlightStart == nextStart) return
            prefetchInFlightStart = nextStart
            prefetchInFlightFuture = runCatching {
                SHARED_PREFETCH_EXECUTOR.submit<ByteArray?> {
                    try {
                        if (closed) return@submit null
                        val end = computeWindowEnd(nextStart)
                        if (totalLength > 0L && nextStart >= totalLength) return@submit null
                        val bytes = fetchRangeWindow(nextStart, end)
                        if (!closed && bytes.isNotEmpty()) {
                            synchronized(prefetchLock) {
                                if (!closed) {
                                    prefetchedWindowStart = nextStart
                                    prefetchedWindowBytes = bytes
                                }
                            }
                            bytes
                        } else {
                            null
                        }
                    } catch (e: Exception) {
                        Log.d("PrebufferedAudio", "Async prefetch skipped at $nextStart: ${e.message}")
                        null
                    } finally {
                        synchronized(prefetchLock) {
                            if (prefetchInFlightStart == nextStart) {
                                prefetchInFlightStart = -1L
                                prefetchInFlightFuture = null
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }

    private fun fetchRangeWindow(start: Long, end: Long): ByteArray {
        val rangeHeader = "bytes=$start-$end"
        val windowSliceIndex = ((start / windowBytes.toLong().coerceAtLeast(1L)) + 1L).toInt()
        val retryDelaysMs = longArrayOf(150L, 400L, 800L)
        var lastError: IOException? = null

        for (attempt in 0..retryDelaysMs.size) {
            if (closed) throw IOException("DataSource closed")
            val req = AudioStreamPreloader.buildAudioRequest(url, userAgent, rangeHeader)
            val startedAt = System.nanoTime()
            val call = streamClient.newCall(req)
            activeCalls.add(call)
            try {
                call.execute().use { res ->
                    val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                    val rawCt = res.header("Content-Type").orEmpty().trim()
                    val contentRange = res.header("Content-Range").orEmpty().trim()
                    val upstreamCt = res.header("X-Upstream-Content-Type").orEmpty().trim()
                    if (!res.isSuccessful) {
                        AndroidAudioBufferLogger.recordMp3ChunkHeader(
                            mediaId = mediaId,
                            sliceIndex = windowSliceIndex,
                            rangeHeader = rangeHeader,
                            httpCode = res.code,
                            rawContentType = rawCt,
                            candidateMime = upstreamCt,
                            contentRange = contentRange,
                            contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L,
                            accepted = false,
                            reason = "Range window HTTP ${res.code} (try ${attempt + 1})",
                            source = "stream_window"
                        )
                        val hardFail = res.code == 403 || res.code == 404 || res.code == 410
                        val err = IOException("Range window HTTP ${res.code} at $rangeHeader")
                        if (hardFail) throw err
                        lastError = err
                        return@use
                    }
                    // Reject unexpected HTTP 200 on non-zero Range requests so body reading never downloads a full 250MB MP4 into RAM
                    if (res.code != 206 && start > 0L) {
                        throw IOException("Range not honored (HTTP ${res.code}) at $rangeHeader")
                    }
                    val body = res.body ?: return ByteArray(0)
                    val maxExpectedBytes = ((end - start) + 1L)
                        .coerceIn(16L * 1024L, 2L * 1024L * 1024L)
                        .toInt()
                    val out = ByteArrayOutputStream(min(maxExpectedBytes, 64 * 1024))
                    val readBuf = ByteArray(16 * 1024)
                    var totalRead = 0
                    body.byteStream().use { input ->
                        while (totalRead < maxExpectedBytes) {
                            if (closed) throw IOException("DataSource closed")
                            val toRead = min(readBuf.size, maxExpectedBytes - totalRead)
                            val n = input.read(readBuf, 0, toRead)
                            if (n <= 0) break
                            out.write(readBuf, 0, n)
                            totalRead += n
                        }
                    }
                    val bytes = out.toByteArray()
                    if (bytes.isEmpty() && attempt < retryDelaysMs.size) {
                        lastError = IOException("Empty range window body at $rangeHeader")
                        return@use
                    }
                    AndroidAudioBufferLogger.recordRangeWindowRead(
                        mediaId = mediaId,
                        rangeStart = start,
                        rangeEnd = end,
                        bytesRead = bytes.size,
                        cacheHit = false,
                        httpCode = res.code,
                        contentType = rawCt,
                        elapsedMs = elapsedMs
                    )
                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                        mediaId = mediaId,
                        sliceIndex = windowSliceIndex,
                        rangeHeader = rangeHeader,
                        httpCode = res.code,
                        rawContentType = rawCt,
                        candidateMime = upstreamCt,
                        contentRange = contentRange,
                        contentLength = bytes.size.toLong(),
                        accepted = true,
                        source = "stream_window"
                    )
                    return bytes
                }
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                if (msg.contains("HTTP 403") || msg.contains("HTTP 404") || msg.contains("HTTP 410") || closed) {
                    throw e
                }
                lastError = e
            } catch (e: Exception) {
                lastError = IOException(e.message ?: "Range window fetch failed", e)
            } finally {
                activeCalls.remove(call)
            }

            if (attempt < retryDelaysMs.size && !closed) {
                runCatching { Thread.sleep(retryDelaysMs[attempt]) }
            }
        }
        throw lastError ?: IOException("Range window fetch failed at $rangeHeader")
    }

    override fun close() {
        closed = true
        var tailFuture: java.util.concurrent.Future<*>? = null
        val inFlight = synchronized(prefetchLock) {
            val f = prefetchInFlightFuture
            tailFuture = tailPrefetchFuture
            prefetchedWindowStart = -1L
            prefetchedWindowBytes = ByteArray(0)
            prefetchInFlightStart = -1L
            prefetchInFlightFuture = null
            tailPrefetchFuture = null
            f
        }
        runCatching { inFlight?.cancel(true) }
        runCatching { tailFuture?.cancel(true) }
        val callsToCancel = synchronized(activeCalls) { activeCalls.toList() }
        callsToCancel.forEach { runCatching { it.cancel() } }
        activeCalls.clear()
        synchronized(lock) {
            windowLru.clear()
            tailWindowStart = -1L
            tailWindowBytes = ByteArray(0)
        }
    }
}
