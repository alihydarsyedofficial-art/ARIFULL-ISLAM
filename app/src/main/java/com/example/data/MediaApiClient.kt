package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.CountryFilter
import com.example.model.DownloadDestination
import com.example.model.DownloadQuality
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.SearchSortOption
import com.example.model.SponsorSegment
import com.example.model.TimedCaptionCue
import com.example.service.AndroidAudioBufferLogger
import com.example.util.DownloadFormatResolver
import com.example.util.UrlSecurity
import com.example.util.ZoneCatalog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class StreamCandidate(
    val url: String,
    val mimeType: String,
    val isAudioOnly: Boolean,
    val heightPx: Int = 0,
    val qualityLabel: String = "",
    val userAgent: String = DEFAULT_STREAM_UA,
    val bitrate: Int = 0,
    val fps: Int = 30
)

data class StreamUrlsResult(
    val streamUrl: String?,
    val audioUrl: String?,
    val videoCandidates: List<StreamCandidate> = emptyList(),
    val audioCandidates: List<StreamCandidate> = emptyList(),
    val adaptiveVideoCandidates: List<StreamCandidate> = emptyList(),
    val dashManifestUrl: String? = null,
    val requiresCipherCount: Int = 0,
    val cipherSolvedCount: Int = 0,
    val isLive: Boolean = false,
    val botBlocked: Boolean = false
)

object StreamRetryPolicy {
    const val DEFAULT_MAX_AUTO_RETRIES: Int = 3
    const val BASE_BACKOFF_MS: Long = 500L
    const val MAX_BACKOFF_MS: Long = 3200L

    /**
     * Exponential backoff delay in milliseconds for automatic stream retries:
     * retryAttempt 1 -> 500ms, retryAttempt 2 -> 1000ms, retryAttempt 3 -> 2000ms (capped at MAX_BACKOFF_MS).
     */
    fun computeBackoffMs(
        retryAttempt: Int,
        baseMs: Long = BASE_BACKOFF_MS,
        maxMs: Long = MAX_BACKOFF_MS
    ): Long {
        if (retryAttempt <= 0) return 0L
        val shift = (retryAttempt - 1).coerceIn(0, 6)
        return (baseMs * (1L shl shift)).coerceAtMost(maxMs)
    }

    /**
     * Deterministic circular rotation of mirror/client pools across fallback attempts so each
     * automatic retry prioritizes a fresh subset of mirrors instead of repeating failed endpoints.
     */
    fun <T> rotatePool(items: List<T>, rotationOffset: Int): List<T> {
        if (items.size <= 1) return items
        val shift = ((rotationOffset % items.size) + items.size) % items.size
        if (shift == 0) return items
        return items.drop(shift) + items.take(shift)
    }
}

private const val DEFAULT_STREAM_UA =
    "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
private const val ANDROID_VR_171_UA =
    "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
private const val ANDROID_VR_LEGACY_UA =
    "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
private const val ANDROID_2010_UA =
    "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
private const val ANDROID_KIDS_UA =
    "com.google.android.apps.youtube.kids/10.10.2 (Linux; U; Android 14) gzip"
private const val IOS_2011_UA =
    "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
private const val TVHTML5_COBALT_UA =
    "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
private const val WEB_SAFARI_UA =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"

class DownloadControlSignal {
    private val paused = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val activeCalls = CopyOnWriteArrayList<Call>()

    fun isPaused(): Boolean = paused.get()
    fun isCancelled(): Boolean = cancelled.get()
    fun isStopped(): Boolean = paused.get() || cancelled.get()

    fun pause() {
        paused.set(true)
        abortActiveCalls()
    }

    fun cancel() {
        cancelled.set(true)
        abortActiveCalls()
    }

    fun registerCall(call: Call) {
        if (isStopped()) {
            runCatching { call.cancel() }
        } else {
            activeCalls.add(call)
        }
    }

    fun unregisterCall(call: Call) {
        activeCalls.remove(call)
    }

    private fun abortActiveCalls() {
        activeCalls.forEach { call -> runCatching { call.cancel() } }
        activeCalls.clear()
    }
}

data class DownloadResult(
    val ok: Boolean,
    val message: String,
    val offlineEntity: OfflineMediaEntity? = null,
    val paused: Boolean = false,
    val cancelled: Boolean = false,
    val partialFilePath: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val resumableUrl: String = "",
    val resumableUserAgent: String = "",
    val resumableContentType: String = ""
)

data class FeedPageResult(
    val items: List<MediaItem>,
    val continuationToken: String = "",
    val hasMore: Boolean = true,
    val source: String = "",
    val correctedQuery: String = "",
    val originalQuery: String = "",
    val suggestions: List<String> = emptyList()
)

data class MirrorHealthSnapshot(
    val name: String,
    val category: String,
    val okCount: Int = 0,
    val failCount: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastStatus: String = "idle",
    val rateLimitCount: Int = 0,
    val coolingDown: Boolean = false
)

enum class MirrorProbePhase {
    IDLE,
    PROBING,
    READY,
    FAILOVER,
    DEGRADED
}

data class MirrorProbeStatus(
    val phase: MirrorProbePhase = MirrorProbePhase.IDLE,
    val label: String = "",
    val mirrorHost: String = "",
    val latencyMs: Long = 0L,
    val viaCloudflare: Boolean = false,
    val edgeColo: String = "",
    val attempt: Int = 0,
    val totalAttempts: Int = 0,
    val detail: String = ""
)

data class YouTubeCookieHealthStatus(
    val reachable: Boolean = false,
    val configured: Boolean = false,
    val authReady: Boolean = false,
    val expired: Boolean = false
)

class MediaApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val preProbeCache = ConcurrentHashMap<String, Pair<Long, Boolean>>()

    /**
     * Silent playable pre-probe cache: quickly checks if a direct stream URL returns HTTP 200/206
     * (cached 3 minutes) so dead links are skipped instantaneously without stalling playback startup.
     */
    suspend fun silentPreProbePlayable(url: String, userAgent: String = DEFAULT_STREAM_UA): Boolean =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("https://")) return@withContext false
            val now = System.currentTimeMillis()
            preProbeCache[url]?.let { (ts, ok) ->
                if (now - ts < 180_000L) return@withContext ok
            }
            val ok = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent.ifBlank { DEFAULT_STREAM_UA })
                    .header("Range", "bytes=0-0")
                    .get()
                    .build()
                fastMirrorClient.executeCancellable(req).use { res ->
                    res.code in setOf(200, 206)
                }
            }.getOrDefault(false)
            if (preProbeCache.size > 160) preProbeCache.clear()
            preProbeCache[url] = now to ok
            ok
        }

    /**
     * Fetches strictly boolean YouTube Cookie Auth health status from the active Cloud/Edge relay /health
     * endpoint (never reads or returns raw cookie secrets).
     */
    suspend fun fetchYouTubeCookieHealthStatus(): YouTubeCookieHealthStatus = withContext(Dispatchers.IO) {
        val targets = buildList {
            if (cloudflareEnabled) {
                val active = getActiveCloudflareWorkerUrl()
                if (active.startsWith("https://")) add("$active/health")
            }
            add("$DEFAULT_CLOUD_ORIGIN/api/yt?action=health")
        }
        for (target in targets) {
            val status = runCatching {
                val req = Request.Builder()
                    .url(target)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                fastMirrorClient.executeCancellable(req).use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    val json = JSONObject(body)
                    val totals = json.optJSONObject("totals")
                    val configured = json.optBoolean("youtubeCookieConfigured", false) ||
                        (totals?.optBoolean("youtubeCookieConfigured", false) == true)
                    val authReady = json.optBoolean("youtubeCookieAuthReady", false) ||
                        (totals?.optBoolean("youtubeCookieAuthReady", false) == true)
                    val expired = json.optBoolean("youtubeCookieExpired", false) ||
                        (totals?.optBoolean("youtubeCookieExpired", false) == true)
                    YouTubeCookieHealthStatus(
                        reachable = true,
                        configured = configured,
                        authReady = authReady,
                        expired = expired
                    )
                }
            }.getOrNull()
            if (status != null) return@withContext status
        }
        YouTubeCookieHealthStatus()
    }
    private val downloadHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES)
            .followRedirects(true)
            .build()
    }

    private val fastMirrorClient: OkHttpClient by lazy {
        val fastDispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        httpClient.newBuilder()
            .dispatcher(fastDispatcher)
            .connectTimeout(2800, TimeUnit.MILLISECONDS)
            .readTimeout(3800, TimeUnit.MILLISECONDS)
            .writeTimeout(3000, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    private val cloudUnblockerClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3200, TimeUnit.MILLISECONDS)
            .readTimeout(5500, TimeUnit.MILLISECONDS)
            .writeTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(6500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    private val backgroundHeadPreloadClient: OkHttpClient by lazy {
        com.example.service.AudioStreamPreloader.createFastVideoPreloadClient()
    }

    @Volatile
    private var cachedVisitorData: String = ""

    @Volatile
    private var visitorDataFetchedAtMs: Long = 0L

    private data class CachedStreamEntry(
        val fetchedAtMs: Long,
        val result: StreamUrlsResult
    )

    private data class MirrorReliabilityEntry(
        val baseUrl: String,
        val category: String,
        val okCount: Int = 0,
        val failCount: Int = 0,
        val rateLimitCount: Int = 0,
        val avgLatencyMs: Long = 0L,
        val lastHttpStatus: Int = 0,
        val lastStatus: String = "idle",
        val cooldownUntilMs: Long = 0L
    )

    private val streamCache = ConcurrentHashMap<String, CachedStreamEntry>()
    private val inFlightStreamFetches = ConcurrentHashMap<String, CompletableDeferred<StreamUrlsResult>>()
    private val mirrorHealthMap = ConcurrentHashMap<String, MirrorHealthSnapshot>()
    private val streamMirrorHealth = ConcurrentHashMap<String, MirrorReliabilityEntry>()

    @Volatile
    private var lastMirrorProbeAtMs: Long = 0L

    @Volatile
    private var directIpBotBlockedUntilMs: Long = 0L

    @Volatile
    private var startupWarmupCompleted: Boolean = false

    fun isDirectIpBotBlocked(nowMs: Long = System.currentTimeMillis()): Boolean =
        directIpBotBlockedUntilMs > nowMs

    fun markDirectIpBotBlocked(durationMs: Long = 90_000L) {
        directIpBotBlockedUntilMs = System.currentTimeMillis() + durationMs.coerceAtLeast(25_000L)
    }

    fun resetDirectIpBotBlock() {
        directIpBotBlockedUntilMs = 0L
    }

    fun getCachedStreamFor(videoId: String, preferAudioOnly: Boolean = false): StreamUrlsResult? {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return null
        val cached = streamCache[videoId] ?: return null
        if (System.currentTimeMillis() - cached.fetchedAtMs >= STREAM_CACHE_TTL_MS) return null
        val hasNeeded = if (preferAudioOnly) {
            cached.result.audioCandidates.isNotEmpty()
        } else {
            cached.result.videoCandidates.isNotEmpty() || cached.result.audioCandidates.isNotEmpty()
        }
        return if (hasNeeded) cached.result else null
    }

    fun hasCachedStreamFor(videoId: String, preferAudioOnly: Boolean = false): Boolean =
        getCachedStreamFor(videoId, preferAudioOnly) != null

    fun isVideoPrebuffered(videoId: String): Boolean {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return false
        return hasCachedStreamFor(videoId, preferAudioOnly = false) ||
            com.example.service.PrewarmedVideoHeadCache.get(videoId) != null
    }

    /**
     * Background pre-warmer: verifies & pre-buffers the top playable video candidate in memory
     * so tapping the video skips network probing and starts MediaPlayer in <300ms.
     */
    suspend fun prewarmVideoStreamHead(videoId: String, streams: StreamUrlsResult): Boolean = withContext(Dispatchers.IO) {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return@withContext false
        if (com.example.service.PrewarmedVideoHeadCache.get(videoId) != null) return@withContext true
        val candidates = streams.videoCandidates.take(4)
        if (candidates.isEmpty()) return@withContext false
        val winner = withTimeoutOrNull(4500L) {
            coroutineScope {
                val found = CompletableDeferred<com.example.service.PrewarmedVideoHeadEntry?>()
                val remaining = AtomicInteger(candidates.size)
                val jobs = candidates.map { cand ->
                    launch(Dispatchers.IO) {
                        val u = cand.url
                        val ua = cand.userAgent.ifBlank { DEFAULT_STREAM_UA }
                        val isHls = u.contains(".m3u8", ignoreCase = true) || cand.mimeType.contains("mpegurl", ignoreCase = true)
                        val entry = if (isHls) {
                            val ok = runCatching {
                                val req = Request.Builder()
                                    .url(u)
                                    .header("User-Agent", ua)
                                    .header("Accept", "*/*")
                                    .build()
                                backgroundHeadPreloadClient.newCall(req).execute().use { res ->
                                    res.isSuccessful && res.body?.string()?.take(256)?.trimStart()?.startsWith("#EXTM3U", ignoreCase = true) == true
                                }
                            }.getOrDefault(false)
                            if (ok) com.example.service.PrewarmedVideoHeadEntry(videoId, u, ua, true, null) else null
                        } else {
                            // True 256KB MP4 head pre-buffering in RAM with socket-level cancellation when another mirror wins
                            val preload = com.example.service.AudioStreamPreloader.preloadHeadCancellable(
                                client = backgroundHeadPreloadClient,
                                url = u,
                                userAgent = ua,
                                preloadBytes = com.example.service.AudioStreamPreloader.VIDEO_PREBUFFER_BYTES,
                                mediaId = videoId
                            )
                            if (preload.ok) {
                                com.example.service.PrewarmedVideoHeadEntry(videoId, u, ua, false, preload)
                            } else null
                        }
                        if (entry != null) {
                            found.complete(entry)
                        } else if (remaining.decrementAndGet() <= 0) {
                            found.complete(null)
                        }
                    }
                }
                try {
                    found.await()
                } finally {
                    jobs.forEach { it.cancel() }
                }
            }
        }
        if (winner != null) {
            com.example.service.PrewarmedVideoHeadCache.put(winner)
            true
        } else {
            false
        }
    }

    /**
     * Silent cold-start network pre-warmer: runs automatically after install/launch in the background
     * so DNS, visitorData, Cloudflare Edge workers, and healthy Piped/Invidious mirrors are already
     * probed and ranked BEFORE the user taps their first video.
     */
    suspend fun warmUpStartupNetwork(sampleVideoId: String? = null) = withContext(Dispatchers.IO) {
        withTimeoutOrNull(4500L) {
            coroutineScope {
                launch { runCatching { getVisitorDataFast() } }
                launch {
                    runCatching {
                        val (code, _) = getTextFastWithCode("$DEFAULT_CLOUD_ORIGIN/api/yt?action=health")
                        if (code == 451 || code == 404 || code == 410) {
                            defaultCloudOriginCooldownUntilMs = System.currentTimeMillis() + 10 * 60 * 1000L
                        }
                    }
                }
                launch { runCatching { refreshDynamicInvidiousInstancesIfStale() } }
                launch { runCatching { probeMirrorsIfStale(force = !startupWarmupCompleted) } }
                val cfPool = getCloudflareWorkerPool()
                if (cloudflareEnabled && cfPool.isNotEmpty()) {
                    launch { runCatching { probeAllCloudflareWorkers(cfPool) } }
                }
            }
        }
        startupWarmupCompleted = true
        if (!sampleVideoId.isNullOrBlank() && UrlSecurity.isValidYouTubeId(sampleVideoId)) {
            runCatching {
                fetchDirectStreams(
                    videoId = sampleVideoId,
                    fastStartup = true,
                    preferAudioOnly = false,
                    forceFresh = false
                )
            }
        }
    }

    data class CloudflareWorkerProbeResult(
        val url: String,
        val ok: Boolean,
        val latencyMs: Long,
        val colo: String = "",
        val version: String = "",
        val message: String = "",
        val rateLimited: Boolean = false
    )

    @Volatile
    var cloudflareWorkerUrl: String = sanitizeCloudflareWorkerUrl(com.example.BuildConfig.CLOUDFLARE_WORKER_URL)
        private set

    @Volatile
    var cloudflareBackupWorkerUrls: List<String> = emptyList()
        private set

    @Volatile
    var cloudflareEnabled: Boolean = cloudflareWorkerUrl.isNotBlank()
        private set

    private val cloudflareWorkerCooldownUntil = ConcurrentHashMap<String, Long>()
    private val cloudflareWorkerLatencyMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var defaultCloudOriginCooldownUntilMs: Long = 0L

    fun hasHealthyCloudRelay(nowMs: Long = System.currentTimeMillis()): Boolean {
        val cfHealthy = cloudflareEnabled && getActiveCloudflareWorkerUrl().startsWith("https://")
        val defaultHealthy = defaultCloudOriginCooldownUntilMs <= nowMs
        return cfHealthy || defaultHealthy
    }

    fun configureCloudflareEdge(
        url: String,
        enabled: Boolean,
        backupUrls: List<String> = emptyList()
    ) {
        val clean = sanitizeCloudflareWorkerUrl(url)
            .ifBlank { sanitizeCloudflareWorkerUrl(com.example.BuildConfig.CLOUDFLARE_WORKER_URL) }
        val cleanBackups = backupUrls
            .map { sanitizeCloudflareWorkerUrl(it) }
            .filter { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
            .distinct()
            .take(5)
        val builtInDefault = sanitizeCloudflareWorkerUrl(com.example.BuildConfig.CLOUDFLARE_WORKER_URL)
        cloudflareWorkerUrl = clean
        cloudflareBackupWorkerUrls = cleanBackups
        cloudflareEnabled = (enabled && (clean.isNotBlank() || cleanBackups.isNotEmpty())) ||
            (url.isBlank() && backupUrls.isEmpty() && builtInDefault.isNotBlank())
    }

    fun getCloudflareWorkerPool(): List<String> = buildList {
        if (cloudflareWorkerUrl.startsWith("https://")) add(cloudflareWorkerUrl)
        cloudflareBackupWorkerUrls.forEach { u ->
            if (u.startsWith("https://") && none { it.equals(u, ignoreCase = true) }) add(u)
        }
    }

    fun reportCloudflareWorkerOutcome(
        workerUrl: String,
        ok: Boolean,
        httpCode: Int = 200,
        latencyMs: Long = 0L
    ) {
        val clean = sanitizeCloudflareWorkerUrl(workerUrl)
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        if (ok) {
            cloudflareWorkerCooldownUntil.remove(clean)
            if (latencyMs > 0L) cloudflareWorkerLatencyMs[clean] = latencyMs
        } else {
            val cooldownMs = when {
                httpCode == 429 -> 120_000L
                httpCode >= 500 || httpCode == 0 -> 45_000L
                else -> 20_000L
            }
            cloudflareWorkerCooldownUntil[clean] = now + cooldownMs
        }
    }

    fun getActiveCloudflareWorkerUrl(): String {
        if (!cloudflareEnabled) return ""
        val pool = getCloudflareWorkerPool()
        if (pool.isEmpty()) return ""
        val now = System.currentTimeMillis()
        val healthy = pool.filter { (cloudflareWorkerCooldownUntil[it] ?: 0L) <= now }
        if (healthy.isEmpty()) return ""
        // Prefer primary when healthy; otherwise pick lowest-latency healthy backup
        val primary = cloudflareWorkerUrl
        if (primary.isNotBlank() && healthy.any { it.equals(primary, ignoreCase = true) }) {
            return primary
        }
        return healthy.minByOrNull { cloudflareWorkerLatencyMs[it] ?: 250L } ?: healthy.first()
    }

    fun getEffectiveCloudApiBase(): String {
        val activeCf = getActiveCloudflareWorkerUrl()
        return if (activeCf.startsWith("https://")) activeCf else DEFAULT_CLOUD_ORIGIN
    }

    suspend fun probeCloudflareWorkerDetailed(workerUrl: String): CloudflareWorkerProbeResult = withContext(Dispatchers.IO) {
        val clean = sanitizeCloudflareWorkerUrl(workerUrl)
        if (clean.isBlank()) {
            return@withContext CloudflareWorkerProbeResult(
                url = workerUrl.trim(),
                ok = false,
                latencyMs = 0L,
                message = "Invalid public HTTPS Worker URL"
            )
        }
        val t0 = System.nanoTime()
        runCatching {
            val req = Request.Builder()
                .url("$clean/health")
                .get()
                .header("Accept", "application/json")
                .header("User-Agent", DEFAULT_STREAM_UA)
                .build()
            fastMirrorClient.newCall(req).execute().use { res ->
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val bodyStr = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                val colo = res.header("X-Edge-Colo").orEmpty()
                    .ifBlank { json?.optString("colo").orEmpty() }
                    .ifBlank { res.header("CF-RAY").orEmpty().substringAfterLast('-', "") }
                val version = res.header("X-Worker-Version").orEmpty()
                    .ifBlank { json?.optString("version").orEmpty() }
                val rateLimited = res.code == 429
                val hasEdgeHeaders = res.header("X-Edge-Cache").equals("EDGE-HEALTH", ignoreCase = true) ||
                    !res.header("X-Worker-Version").isNullOrBlank()
                val jsonOk = json != null && json.optBoolean("ok", false)
                val ok = res.isSuccessful && (jsonOk || hasEdgeHeaders)
                reportCloudflareWorkerOutcome(clean, ok, res.code, ms)
                val hostTag = clean.removePrefix("https://").substringBefore('/').take(28)
                if (ok) {
                    recordMirrorHealth("cf_$hostTag", "Cloudflare Edge CDN", true, ms, "ok ($colo)")
                    val details = buildList {
                        add("Online")
                        if (colo.isNotBlank()) add("POP $colo")
                        if (version.isNotBlank()) add("v$version")
                        add("${ms}ms")
                    }.joinToString(" • ")
                    CloudflareWorkerProbeResult(
                        url = clean,
                        ok = true,
                        latencyMs = ms,
                        colo = colo,
                        version = version,
                        message = details
                    )
                } else {
                    val failureReason = when {
                        rateLimited -> "Quota/Rate Limit (HTTP 429)"
                        res.isSuccessful && json == null && !hasEdgeHeaders ->
                            "Endpoint is not a Trick A4if Worker (/health returned non-JSON)"
                        res.isSuccessful && json?.optBoolean("ok", true) == false ->
                            json.optString("error").ifBlank { "Worker health reported unhealthy" }
                        else -> "Worker HTTP ${res.code}"
                    }
                    recordMirrorHealth("cf_$hostTag", "Cloudflare Edge CDN", false, ms, failureReason.take(36))
                    CloudflareWorkerProbeResult(
                        url = clean,
                        ok = false,
                        latencyMs = ms,
                        colo = colo,
                        version = version,
                        rateLimited = rateLimited,
                        message = failureReason
                    )
                }
            }
        }.getOrElse { err ->
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            reportCloudflareWorkerOutcome(clean, false, 0, ms)
            val hostTag = clean.removePrefix("https://").substringBefore('/').take(28)
            recordMirrorHealth("cf_$hostTag", "Cloudflare Edge CDN", false, ms, err.message.orEmpty().take(36))
            CloudflareWorkerProbeResult(
                url = clean,
                ok = false,
                latencyMs = ms,
                message = err.message ?: "Cloudflare Worker unreachable"
            )
        }
    }

    suspend fun probeAllCloudflareWorkers(urls: List<String>): List<CloudflareWorkerProbeResult> = coroutineScope {
        urls.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { u -> async { probeCloudflareWorkerDetailed(u) } }
            .awaitAll()
    }

    suspend fun testCloudflareEdgeRelay(workerUrl: String): Triple<Boolean, Long, String> {
        val result = probeCloudflareWorkerDetailed(workerUrl)
        return Triple(result.ok, result.latencyMs, result.message)
    }

    private fun extractHostForBadge(url: String): String {
        return runCatching {
            val uri = android.net.Uri.parse(url)
            val embedded = uri.getQueryParameter("url")
            val target = if (!embedded.isNullOrBlank()) android.net.Uri.parse(embedded) else uri
            target.host.orEmpty().lowercase()
        }.getOrElse {
            url.removePrefix("https://").removePrefix("http://").substringBefore("/").lowercase()
        }
    }

    private fun classifyMirrorBadgeLabel(host: String, viaCloudflare: Boolean): String {
        val h = host.lowercase()
        val base = when {
            h.contains("googlevideo.com") -> "YouTube CDN"
            h.contains("piped") -> "Piped Mirror"
            h.contains("invidious") || h.contains("yewtu") || h.contains("nadeko") -> "Invidious Mirror"
            h.contains("cobalt") -> "Cobalt Mirror"
            h.contains("workers.dev") -> "CF Edge"
            h.contains("vercel.app") -> "Cloud Relay"
            h.isNotBlank() -> h.substringBefore(".")
            else -> "Direct Stream"
        }
        return if (viaCloudflare && !base.startsWith("CF Edge")) "CF Edge • $base" else base
    }

    /**
     * Fast HEAD pre-probe before committing to a download or direct playback stream.
     * Automatically falls back to a 1-byte Range GET if the upstream rejects HEAD with 405/501.
     * Returns Pair(healthy, httpStatusCode) and records 429 cooldowns immediately.
     */
    suspend fun probeCandidateWithHead(
        candidate: StreamCandidate,
        attempt: Int = 1,
        totalAttempts: Int = 1,
        onStatus: ((MirrorProbeStatus) -> Unit)? = null
    ): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        val url = candidate.url.trim()
        val host = extractHostForBadge(url)
        val matchedCfWorker = getCloudflareWorkerPool().firstOrNull { url.startsWith(it, ignoreCase = true) }
        val viaCf = cloudflareEnabled && matchedCfWorker != null
        val mirrorLabel = classifyMirrorBadgeLabel(host, viaCf)
        onStatus?.invoke(
            MirrorProbeStatus(
                phase = MirrorProbePhase.PROBING,
                label = "HEAD probe $attempt/$totalAttempts • $mirrorLabel",
                mirrorHost = host,
                viaCloudflare = viaCf,
                attempt = attempt,
                totalAttempts = totalAttempts,
                detail = "Checking mirror reliability before transfer"
            )
        )
        val t0 = System.nanoTime()
        val result = runCatching {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", candidate.userAgent.ifBlank { DEFAULT_STREAM_UA })
                .header("Accept", "*/*")
                .build()
            var code = 0
            var ok = false
            var colo = ""
            fastMirrorClient.newCall(headReq).execute().use { res ->
                code = res.code
                colo = res.header("X-Edge-Colo").orEmpty()
                    .ifBlank { res.header("CF-RAY").orEmpty().substringAfterLast('-', "") }
                val ct = res.header("Content-Type").orEmpty().lowercase()
                ok = res.isSuccessful && !ct.startsWith("text/html")
            }
            if (!ok && (code == 405 || code == 501)) {
                val rangeReq = Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", candidate.userAgent.ifBlank { DEFAULT_STREAM_UA })
                    .header("Range", "bytes=0-1")
                    .header("Accept", "*/*")
                    .build()
                fastMirrorClient.newCall(rangeReq).execute().use { res ->
                    code = res.code
                    colo = res.header("X-Edge-Colo").orEmpty()
                        .ifBlank { res.header("CF-RAY").orEmpty().substringAfterLast('-', "") }
                    val ct = res.header("Content-Type").orEmpty().lowercase()
                    ok = (res.code == 200 || res.code == 206) && !ct.startsWith("text/html")
                }
            }
            Triple(ok, code, colo)
        }.getOrElse {
            Triple(false, 0, "")
        }
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        val (ok, code, colo) = result
        if (matchedCfWorker != null && (!ok && (code == 429 || code >= 500 || code == 0))) {
            reportCloudflareWorkerOutcome(matchedCfWorker, ok = false, httpCode = code, latencyMs = elapsedMs)
        } else if (matchedCfWorker != null && ok) {
            reportCloudflareWorkerOutcome(matchedCfWorker, ok = true, httpCode = code, latencyMs = elapsedMs)
        }
        recordStreamUrlOutcome(
            url = url,
            ok = ok,
            httpCode = code,
            latencyMs = elapsedMs,
            error = if (ok) "" else if (code == 429) "rate_limited_429" else "HTTP $code"
        )
        if (ok) {
            onStatus?.invoke(
                MirrorProbeStatus(
                    phase = MirrorProbePhase.READY,
                    label = mirrorLabel,
                    mirrorHost = host,
                    latencyMs = elapsedMs,
                    viaCloudflare = viaCf || colo.isNotBlank(),
                    edgeColo = colo,
                    attempt = attempt,
                    totalAttempts = totalAttempts,
                    detail = "HEAD $code OK"
                )
            )
        } else {
            onStatus?.invoke(
                MirrorProbeStatus(
                    phase = MirrorProbePhase.FAILOVER,
                    label = if (code == 429) "429 Failover • Switching mirror" else "Mirror busy • Rotating",
                    mirrorHost = host,
                    latencyMs = elapsedMs,
                    viaCloudflare = viaCf,
                    attempt = attempt,
                    totalAttempts = totalAttempts,
                    detail = if (code == 429) "HTTP 429 rate-limit detected" else "HTTP $code probe error"
                )
            )
        }
        Pair(ok, code)
    }

    private fun wrapWithCloudflareProxyIfEnabled(candidate: StreamCandidate): StreamCandidate {
        val activeCf = getActiveCloudflareWorkerUrl()
        if (activeCf.isBlank()) return candidate
        val raw = candidate.url.trim()
        if (!raw.startsWith("https://") || raw.contains("/api/yt?")) return candidate
        val encoded = java.net.URLEncoder.encode(raw, "UTF-8")
        val proxyUrl = "$activeCf/api/yt?action=proxy&url=$encoded&ua=vr"
        return candidate.copy(url = proxyUrl)
    }

    private fun recordMirrorHealth(
        name: String,
        category: String,
        ok: Boolean,
        latencyMs: Long,
        status: String = if (ok) "ok" else "error"
    ) {
        mirrorHealthMap.compute(name) { _, prev ->
            MirrorHealthSnapshot(
                name = name,
                category = category,
                okCount = (prev?.okCount ?: 0) + if (ok) 1 else 0,
                failCount = (prev?.failCount ?: 0) + if (ok) 0 else 1,
                lastLatencyMs = latencyMs.coerceAtLeast(0L),
                lastStatus = status,
                rateLimitCount = prev?.rateLimitCount ?: 0,
                coolingDown = prev?.coolingDown ?: false
            )
        }
    }

    private fun recordMirrorOutcome(
        baseUrl: String,
        category: String,
        ok: Boolean,
        latencyMs: Long,
        httpCode: Int = 0,
        error: String = ""
    ) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) return
        val now = System.currentTimeMillis()
        val isRateLimit = httpCode == 429
        val cooldownMs = when {
            ok -> 0L
            isRateLimit -> 120_000L
            httpCode == 403 || httpCode >= 500 || httpCode == 0 -> 60_000L
            else -> 30_000L
        }
        val statusLabel = when {
            ok -> "ok (${httpCode.takeIf { it > 0 } ?: 200})"
            isRateLimit -> "rate_limited_429"
            httpCode > 0 -> "HTTP $httpCode"
            error.isNotBlank() -> error.take(40)
            else -> "error"
        }
        streamMirrorHealth.compute(cleanBase) { _, prev ->
            val prevAvg = prev?.avgLatencyMs ?: 0L
            val nextAvg = if (latencyMs > 0L) {
                if (prevAvg > 0L) ((prevAvg * 7L + latencyMs * 3L) / 10L) else latencyMs
            } else {
                prevAvg
            }
            MirrorReliabilityEntry(
                baseUrl = cleanBase,
                category = category,
                okCount = (prev?.okCount ?: 0) + if (ok) 1 else 0,
                failCount = (prev?.failCount ?: 0) + if (ok) 0 else 1,
                rateLimitCount = (prev?.rateLimitCount ?: 0) + if (isRateLimit) 1 else 0,
                avgLatencyMs = nextAvg.coerceAtLeast(0L),
                lastHttpStatus = httpCode,
                lastStatus = statusLabel,
                cooldownUntilMs = if (ok) 0L else maxOf(prev?.cooldownUntilMs ?: 0L, now + cooldownMs)
            )
        }
        val hostLabel = cleanBase.removePrefix("https://").removePrefix("http://").substringBefore("/")
        recordMirrorHealth(
            name = "${category}_$hostLabel",
            category = "Stream Mirror ($category)",
            ok = ok,
            latencyMs = latencyMs,
            status = statusLabel
        )
    }

    private fun recordStreamUrlOutcome(
        url: String,
        ok: Boolean,
        httpCode: Int,
        latencyMs: Long = 0L,
        error: String = ""
    ) {
        val clean = url.trim()
        val pipedMatch = pipedInstances.firstOrNull { clean.startsWith(it.trimEnd('/'), ignoreCase = true) }
        if (pipedMatch != null) {
            recordMirrorOutcome(pipedMatch, "piped", ok, latencyMs, httpCode, error)
            return
        }
        val invMatch = invidiousInstances.firstOrNull { clean.startsWith(it.trimEnd('/'), ignoreCase = true) }
        if (invMatch != null) {
            recordMirrorOutcome(invMatch, "invidious", ok, latencyMs, httpCode, error)
            return
        }
        if (clean.contains("googlevideo.com", ignoreCase = true)) {
            val status = if (ok) "ok" else if (httpCode == 429) "rate_limited_429" else "HTTP $httpCode"
            recordMirrorHealth("youtube_cdn_stream", "Direct Stream CDN", ok, latencyMs, status)
        }
    }

    private fun rankHealthyMirrors(
        pool: List<String>,
        category: String,
        limit: Int = 4,
        exclude: Set<String> = emptySet()
    ): List<String> {
        val now = System.currentTimeMillis()
        val candidates = pool.map { it.trimEnd('/') }.filter { it !in exclude }
        if (candidates.isEmpty()) return emptyList()

        fun score(base: String): Double {
            val entry = streamMirrorHealth[base] ?: return 0.72
            val total = (entry.okCount + entry.failCount).coerceAtLeast(1)
            val okRate = entry.okCount.toDouble() / total.toDouble()
            val latencyPenalty = (entry.avgLatencyMs.coerceAtMost(4000L) / 4000.0) * 0.25
            val rlPenalty = (entry.rateLimitCount.coerceAtMost(5) * 0.14)
            return okRate - latencyPenalty - rlPenalty
        }

        val ready = candidates
            .filter { (streamMirrorHealth[it]?.cooldownUntilMs ?: 0L) <= now }
            .sortedByDescending { score(it) }

        if (ready.size >= limit) return ready.take(limit)

        val cooling = candidates
            .filter { (streamMirrorHealth[it]?.cooldownUntilMs ?: 0L) > now }
            .sortedBy { streamMirrorHealth[it]?.cooldownUntilMs ?: Long.MAX_VALUE }

        return (ready + cooling).take(limit)
    }

    private suspend fun probeMirrorsIfStale(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastMirrorProbeAtMs < 45_000L && streamMirrorHealth.isNotEmpty()) {
            return
        }
        lastMirrorProbeAtMs = now
        val pipedProbeList = rankHealthyMirrors(pipedInstances, "piped", limit = 4)
        val invProbeList = rankHealthyMirrors(invidiousInstances, "invidious", limit = 4)
        withTimeoutOrNull(1800L) {
            coroutineScope {
                val jobs = buildList {
                    pipedProbeList.forEach { base ->
                        add(
                            async(Dispatchers.IO) {
                                val t0 = System.nanoTime()
                                val (code, body) = getTextFastWithCode("$base/trending?region=BD")
                                val ms = (System.nanoTime() - t0) / 1_000_000L
                                val ok = code in 200..299 && !body.isNullOrBlank() && body.trimStart().startsWith("[")
                                recordMirrorOutcome(base, "piped", ok, ms, code, if (ok) "" else "probe_failed")
                            }
                        )
                    }
                    invProbeList.forEach { base ->
                        add(
                            async(Dispatchers.IO) {
                                val t0 = System.nanoTime()
                                val (code, body) = getTextFastWithCode("$base/api/v1/stats")
                                val ms = (System.nanoTime() - t0) / 1_000_000L
                                val ok = code in 200..299 && !body.isNullOrBlank() && body.trimStart().startsWith("{")
                                recordMirrorOutcome(base, "invidious", ok, ms, code, if (ok) "" else "probe_failed")
                            }
                        )
                    }
                }
                jobs.awaitAll()
            }
        }
    }

    fun getMirrorHealthSnapshots(): List<MirrorHealthSnapshot> {
        val now = System.currentTimeMillis()
        val combined = LinkedHashMap<String, MirrorHealthSnapshot>()
        mirrorHealthMap.values.forEach { snap -> combined[snap.name] = snap }
        streamMirrorHealth.values.forEach { entry ->
            val hostLabel = entry.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            val key = "${entry.category}_$hostLabel"
            combined[key] = MirrorHealthSnapshot(
                name = key,
                category = "Stream Mirror (${entry.category})",
                okCount = entry.okCount,
                failCount = entry.failCount,
                lastLatencyMs = entry.avgLatencyMs,
                lastStatus = if (entry.cooldownUntilMs > now) "cooldown (${(entry.cooldownUntilMs - now) / 1000}s)" else entry.lastStatus,
                rateLimitCount = entry.rateLimitCount,
                coolingDown = entry.cooldownUntilMs > now
            )
        }
        val current = combined.values.toList()
        if (current.isNotEmpty()) {
            return current.sortedWith(
                compareBy<MirrorHealthSnapshot> { it.coolingDown }
                    .thenByDescending { it.okCount }
                    .thenBy { it.failCount }
                    .thenBy { it.lastLatencyMs }
            )
        }
        return listOf(
            MirrorHealthSnapshot("youtube_innertube_home", "YouTube Feed", 0, 0, 0, "ready"),
            MirrorHealthSnapshot("youtube_innertube_search", "YouTube Search", 0, 0, 0, "ready"),
            MirrorHealthSnapshot("youtube_android_vr", "Stream Tier 1", 0, 0, 0, "ready"),
            MirrorHealthSnapshot("piped_cluster", "Backup Mirror", 0, 0, 0, "ready"),
            MirrorHealthSnapshot("invidious_cluster", "Backup Mirror", 0, 0, 0, "ready")
        )
    }

    /**
     * Clears rate-limit/error cooldowns and resets circuit-broken mirrors or a single mirror entry.
     * Returns the count of reset entries so the Admin Studio debugger can verify remediation.
     */
    fun clearAllCooldownsAndResetMirrors(specificKey: String? = null): Int {
        var cleared = 0
        if (!specificKey.isNullOrBlank()) {
            val cleanTarget = specificKey.trim()
            if (mirrorHealthMap.remove(cleanTarget) != null) cleared++
            val matchingBases = streamMirrorHealth.entries
                .filter { (base, entry) ->
                    val host = base.removePrefix("https://").removePrefix("http://").substringBefore("/")
                    val composed = "${entry.category}_$host"
                    composed.equals(cleanTarget, ignoreCase = true) ||
                        base.equals(cleanTarget, ignoreCase = true) ||
                        host.equals(cleanTarget, ignoreCase = true)
                }
                .map { it.key }
            matchingBases.forEach { base ->
                val prev = streamMirrorHealth[base]
                if (prev != null) {
                    streamMirrorHealth[base] = prev.copy(
                        cooldownUntilMs = 0L,
                        lastStatus = "reset"
                    )
                    cleared++
                }
            }
            if (cleanTarget.startsWith("cf_", ignoreCase = true)) {
                cloudflareWorkerCooldownUntil.clear()
                cleared++
            }
            if (cleanTarget.contains("youtube", ignoreCase = true) || cleanTarget.contains("vr", ignoreCase = true)) {
                directIpBotBlockedUntilMs = 0L
                cleared++
            }
            return cleared.coerceAtLeast(1)
        }

        if (directIpBotBlockedUntilMs > 0L) {
            directIpBotBlockedUntilMs = 0L
            cleared++
        }
        if (defaultCloudOriginCooldownUntilMs > 0L) {
            defaultCloudOriginCooldownUntilMs = 0L
            cleared++
        }
        if (cloudflareWorkerCooldownUntil.isNotEmpty()) {
            cleared += cloudflareWorkerCooldownUntil.size
            cloudflareWorkerCooldownUntil.clear()
        }
        streamMirrorHealth.keys.toList().forEach { base ->
            val prev = streamMirrorHealth[base]
            if (prev != null && (prev.cooldownUntilMs > 0L || prev.failCount > prev.okCount)) {
                streamMirrorHealth[base] = prev.copy(
                    cooldownUntilMs = 0L,
                    lastStatus = "reset"
                )
                cleared++
            }
        }
        mirrorHealthMap.entries
            .filter { it.value.coolingDown || it.value.lastStatus.startsWith("HTTP", ignoreCase = true) || it.value.lastStatus == "fail" }
            .map { it.key }
            .forEach { key ->
                val prev = mirrorHealthMap[key]
                if (prev != null) {
                    mirrorHealthMap[key] = prev.copy(coolingDown = false, lastStatus = "reset")
                    cleared++
                }
            }
        lastMirrorProbeAtMs = 0L
        streamCache.entries
            .filter { (_, v) -> v.result.videoCandidates.isEmpty() && v.result.audioCandidates.isEmpty() }
            .map { it.key }
            .forEach { k ->
                streamCache.remove(k)
                cleared++
            }
        return cleared
    }

    /**
     * Real network HTTP probe for Admin Studio live connectivity diagnostics.
     * Returns Pair(httpStatusCode, latencyMs); statusCode == 0 denotes transport/DNS error.
     */
    suspend fun probeNetworkEndpoint(url: String, timeoutMs: Long = 3500L): Pair<Int, Long> =
        withContext(Dispatchers.IO) {
            val t0 = System.nanoTime()
            runCatching {
                val client = fastMirrorClient.newBuilder()
                    .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .callTimeout(timeoutMs + 500L, TimeUnit.MILLISECONDS)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", DEFAULT_STREAM_UA)
                    .build()
                client.newCall(req).execute().use { res ->
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    res.code to ms
                }
            }.getOrElse {
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                0 to ms
            }
        }

    private val pipedInstances = listOf(
        "https://api.piped.private.coffee",
        "https://pipedapi.ducks.party",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.leptons.xyz",
        "https://pipedapi-libre.kavin.rocks",
        "https://pipedapi.reallyaweso.me",
        "https://pipedapi.orangenet.cc"
    )

    private val invidiousInstances = listOf(
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://invidious.tiekoetter.com",
        "https://yt.chocolatemoo53.com",
        "https://yewtu.be",
        "https://invidious.darkness.services"
    )

    @Volatile
    private var dynamicInvidiousInstances: List<String> = emptyList()

    @Volatile
    private var dynamicInvidiousFetchedAtMs: Long = 0L

    private fun getEffectiveInvidiousPool(): List<String> =
        (dynamicInvidiousInstances + invidiousInstances).distinct()

    private fun refreshDynamicInvidiousInstancesIfStale() {
        val now = System.currentTimeMillis()
        if (now - dynamicInvidiousFetchedAtMs < 15 * 60 * 1000L && dynamicInvidiousInstances.isNotEmpty()) {
            return
        }
        dynamicInvidiousFetchedAtMs = now
        runCatching {
            val (code, body) = getTextFastWithCode("https://api.invidious.io/instances.json?sort_by=health")
            if (code !in 200..299 || body.isNullOrBlank()) return@runCatching
            val arr = JSONArray(body)
            val live = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONArray(i) ?: continue
                val meta = entry.optJSONObject(1) ?: continue
                if (!meta.optBoolean("api", false)) continue
                val type = meta.optString("type", "")
                if (!type.equals("https", ignoreCase = true)) continue
                val uri = meta.optString("uri", "").trim().trimEnd('/')
                if (uri.startsWith("https://") && !uri.contains(".onion")) {
                    live.add(uri)
                }
                if (live.size >= 10) break
            }
            if (live.isNotEmpty()) {
                dynamicInvidiousInstances = live
            }
        }
    }

    private fun currentCalendarYear(): Int =
        java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).coerceAtLeast(2026)

    private fun buildFreshDiscoveryQueries(countryFilter: CountryFilter = CountryFilter.BD): List<String> {
        val y = currentCalendarYear()
        return when (countryFilter) {
            CountryFilter.BD -> listOf(
                "bangladesh trending viral video today $y",
                "new bangla natok cmv official full drama $y",
                "new bangladeshi bangla song official music video $y",
                "bangladesh cricket highlights tigers sports news $y",
                "bangladeshi full movie dhallywood shakib khan official $y",
                "bangla tech review smartphone gadget bangladesh $y",
                "bangla waz mahfil islamic lecture official $y",
                "dhaka street food travel vlog bangla $y",
                "coke studio bangla official song $y",
                "funny bangla comedy natok telefilm chorki $y",
                "bangladesh latest news somoy jamuna live $y",
                "easy bangladeshi recipe cooking home food $y",
                "science space documentary bangla $y",
                "bangla lofi acoustic chill music official $y"
            )
            CountryFilter.IN -> listOf(
                "india trending viral video today $y",
                "bollywood new official hindi music video t-series $y",
                "south indian hindi dubbed full movie goldmines official $y",
                "indian cricket team highlights ipl bcci $y",
                "hindi comedy standup show india official $y",
                "latest tech smartphone review india hindi $y",
                "CID full episode sony pal official $y",
                "indian street food travel vlog mumbai delhi $y",
                "hindi podcast self improvement motivation india $y",
                "arijit singh bollywood official hits jukebox $y",
                "taarak mehta ka ooltah chashmah sony sab official $y",
                "science mystery documentary hindi india $y"
            )
            CountryFilter.ALL -> listOf(
                "new bangla natok cmv official full drama $y",
                "bollywood new official hindi music video t-series $y",
                "new bangladeshi bangla song official music video $y",
                "south indian hindi dubbed full movie goldmines official $y",
                "bangladesh cricket highlights tigers sports news $y",
                "indian cricket team highlights ipl bcci $y",
                "bangladeshi full movie dhallywood shakib khan official $y",
                "CID full episode sony pal official $y",
                "bangla waz mahfil islamic lecture official $y",
                "coke studio bangla official song $y",
                "arijit singh bollywood official hits jukebox $y",
                "funny bangla comedy natok telefilm chorki $y",
                "taarak mehta ka ooltah chashmah sony sab official $y",
                "bangla tech review smartphone gadget bangladesh $y",
                "dhaka kolkata street food travel vlog bangla hindi $y",
                "bangladesh latest news somoy jamuna live $y"
            )
        }
    }

    private fun buildFreshShortsQueries(countryFilter: CountryFilter = CountryFilter.BD): List<String> {
        val y = currentCalendarYear()
        return when (countryFilter) {
            CountryFilter.BD -> listOf(
                "bangladesh trending viral bangla #shorts $y",
                "bangla natok comedy clips #shorts $y",
                "bangladesh cricket tigers #shorts $y",
                "bangla song music clip #shorts $y",
                "bangla tech tips gadgets #shorts $y",
                "dhaka street food travel #shorts $y"
            )
            CountryFilter.IN -> listOf(
                "india trending viral hindi #shorts $y",
                "bollywood hindi comedy clips #shorts $y",
                "indian cricket ipl skills #shorts $y",
                "india tech tips gadgets hindi #shorts $y",
                "amazing facts science hindi #shorts $y",
                "indian street food mumbai delhi #shorts $y"
            )
            CountryFilter.ALL -> listOf(
                "bangladesh trending viral bangla #shorts $y",
                "bollywood hindi comedy clips #shorts $y",
                "bangla natok funny clips #shorts $y",
                "indian cricket ipl highlights #shorts $y",
                "bangla hindi song music clip #shorts $y",
                "dhaka mumbai street food #shorts $y"
            )
        }
    }

    suspend fun fetchTrending(): List<MediaItem> = fetchTrendingPage().items

    suspend fun fetchTrendingPage(
        continuationToken: String = "",
        page: Int = 0,
        refreshSeed: Int = 0,
        region: String = "BD",
        hl: String = "en",
        countryFilter: CountryFilter = CountryFilter.ALL,
        verifiedOnly: Boolean = false
    ): FeedPageResult = withContext(Dispatchers.IO) {
        val effectiveRegion = when (countryFilter) {
            CountryFilter.BD -> "BD"
            CountryFilter.IN -> "IN"
            CountryFilter.ALL -> region.ifBlank { "BD" }.let { if (it.equals("US", ignoreCase = true)) "BD" else it }
        }
        val cleanCont = continuationToken.trim()
        val effectiveSeed = if (refreshSeed > 0) {
            refreshSeed
        } else {
            ((System.currentTimeMillis() / 1000L) % 90000L).toInt() + 1
        }

        val freshQueries = buildFreshDiscoveryQueries(countryFilter)
        val shortsQueries = buildFreshShortsQueries(countryFilter)
        val qCount = freshQueries.size
        val idxA = (effectiveSeed + page * 5) % qCount
        val idxB = (effectiveSeed * 3 + page * 7 + 5) % qCount
        val idxC = (effectiveSeed * 7 + page * 11 + 11) % qCount
        val shortsIdx = (effectiveSeed + page * 3) % shortsQueries.size

        fun rankPage(items: List<MediaItem>): List<MediaItem> =
            ZoneCatalog.rankAndFilterByAuthenticity(
                items = items,
                verifiedOnly = verifiedOnly,
                countryFilter = countryFilter
            )

        fun pickSort(offset: Int): SearchSortOption = when ((effectiveSeed + page + offset) % 3) {
            0 -> SearchSortOption.MOST_RELEVANT
            1 -> SearchSortOption.LATEST_UPLOADS
            else -> SearchSortOption.MOST_VIEWED
        }

        fun normalizeShortsBucket(raw: List<MediaItem>): List<MediaItem> =
            raw.filter { it.isShort || it.durationSec in 1L..75L || it.title.contains("#short", ignoreCase = true) }
                .ifEmpty { raw.take(10) }
                .take(12)
                .map { item ->
                    item.copy(
                        isShort = true,
                        durationText = item.durationText.ifBlank { "SHORTS" },
                        durationSec = if (item.durationSec > 0L) item.durationSec else 30L
                    )
                }

        // 1. Follow real YouTube continuation token AND mix in 1 diverse random bucket + Shorts so scrolling stays varied!
        if (cleanCont.startsWith("browse:") || cleanCont.startsWith("search:") || cleanCont.startsWith("next:")) {
            val (contPage, extraDiverse, extraShorts) = coroutineScope {
                val contDeferred = async(Dispatchers.IO) {
                    when {
                        cleanCont.startsWith("browse:") -> fetchYouTubeBrowseInnerTube(
                            browseId = "FEtrending",
                            continuation = cleanCont.removePrefix("browse:"),
                            region = effectiveRegion,
                            hl = hl
                        )
                        cleanCont.startsWith("search:") -> searchYouTubeInnerTubePage(
                            query = "",
                            sortOption = SearchSortOption.MOST_RELEVANT,
                            continuation = cleanCont.removePrefix("search:"),
                            region = effectiveRegion,
                            hl = hl
                        )
                        else -> fetchRelatedVideosInnerTube(
                            videoId = "",
                            continuation = cleanCont.removePrefix("next:"),
                            region = effectiveRegion
                        )
                    }
                }
                val diverseDeferred = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = freshQueries[idxA],
                        sortOption = pickSort(1),
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = (page % 2 == 0)
                    )
                }
                val shortsDeferred = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = shortsQueries[shortsIdx],
                        sortOption = SearchSortOption.MOST_RELEVANT,
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = true
                    )
                }
                Triple(contDeferred.await(), diverseDeferred.await(), shortsDeferred.await())
            }
            val merged = rankPage(
                interleaveMultiPools(
                    pools = listOf(contPage.items, extraDiverse.items),
                    shorts = normalizeShortsBucket(extraShorts.items).take(8),
                    seed = effectiveSeed + page * 31
                )
            )
            if (merged.isNotEmpty()) {
                val nextCont = contPage.continuationToken.ifBlank { extraDiverse.continuationToken }
                return@withContext FeedPageResult(
                    items = merged,
                    continuationToken = nextCont,
                    hasMore = true,
                    source = contPage.source.ifBlank { "youtube_live_dynamic" }
                )
            }
        }

        // 2. Page 0 (App Launch OR Pull-to-Refresh): fetch Live YouTube Browse + 3 distinct random topic buckets + YouTube Shorts
        // Cap each bucket to 3.5s so one slow endpoint NEVER stalls app startup!
        if (page == 0) {
            val emptyPage = FeedPageResult(items = emptyList(), hasMore = true, source = "timeout")
            val pools = coroutineScope {
                val homeDeferred = async(Dispatchers.IO) {
                    withTimeoutOrNull(3500L) {
                        // Always use FEtrending (which strictly honors gl=BD / gl=IN) instead of FEwhat_to_watch
                        // which leaks US/foreign videos from cloud/emulator IPs.
                        if (countryFilter != CountryFilter.ALL) {
                            fetchYouTubeBrowseInnerTube(browseId = "FEtrending", continuation = "", region = effectiveRegion, hl = hl)
                        } else {
                            val bdTrend = fetchYouTubeBrowseInnerTube(browseId = "FEtrending", continuation = "", region = "BD", hl = hl)
                            val inTrend = fetchYouTubeBrowseInnerTube(browseId = "FEtrending", continuation = "", region = "IN", hl = hl)
                            val combined = interleaveMultiPools(
                                pools = listOf(bdTrend.items, inTrend.items),
                                shorts = emptyList(),
                                seed = effectiveSeed
                            )
                            bdTrend.copy(
                                items = combined.ifEmpty { bdTrend.items + inTrend.items },
                                continuationToken = bdTrend.continuationToken.ifBlank { inTrend.continuationToken }
                            )
                        }
                    } ?: emptyPage
                }
                val bucketADeferred = async(Dispatchers.IO) {
                    withTimeoutOrNull(3500L) {
                        searchYouTubeInnerTubePage(
                            query = freshQueries[idxA],
                            sortOption = pickSort(0),
                            continuation = "",
                            region = effectiveRegion,
                            hl = hl,
                            freshWeekFilter = (effectiveSeed % 2 == 0)
                        )
                    } ?: emptyPage
                }
                val bucketBDeferred = async(Dispatchers.IO) {
                    withTimeoutOrNull(3500L) {
                        searchYouTubeInnerTubePage(
                            query = freshQueries[idxB],
                            sortOption = pickSort(1),
                            continuation = "",
                            region = effectiveRegion,
                            hl = hl,
                            freshWeekFilter = (effectiveSeed % 2 == 1)
                        )
                    } ?: emptyPage
                }
                val bucketCDeferred = async(Dispatchers.IO) {
                    withTimeoutOrNull(3500L) {
                        searchYouTubeInnerTubePage(
                            query = freshQueries[idxC],
                            sortOption = pickSort(2),
                            continuation = "",
                            region = effectiveRegion,
                            hl = hl,
                            freshWeekFilter = false
                        )
                    } ?: emptyPage
                }
                val shortsDeferred = async(Dispatchers.IO) {
                    withTimeoutOrNull(3200L) {
                        searchYouTubeInnerTubePage(
                            query = shortsQueries[shortsIdx],
                            sortOption = SearchSortOption.MOST_RELEVANT,
                            continuation = "",
                            region = effectiveRegion,
                            hl = hl,
                            freshWeekFilter = true
                        )
                    } ?: emptyPage
                }
                listOf(
                    homeDeferred.await(),
                    bucketADeferred.await(),
                    bucketBDeferred.await(),
                    bucketCDeferred.await(),
                    shortsDeferred.await()
                )
            }
            val homePage = pools[0]
            val bucketA = pools[1]
            val bucketB = pools[2]
            val bucketC = pools[3]
            val shortsPage = pools[4]

            val mixed = rankPage(
                interleaveMultiPools(
                    pools = listOf(homePage.items, bucketA.items, bucketB.items, bucketC.items),
                    shorts = normalizeShortsBucket(shortsPage.items),
                    seed = effectiveSeed
                )
            )
            if (mixed.isNotEmpty()) {
                val bestCont = homePage.continuationToken
                    .ifBlank { bucketA.continuationToken }
                    .ifBlank { bucketB.continuationToken }
                return@withContext FeedPageResult(
                    items = mixed,
                    continuationToken = bestCont,
                    hasMore = true,
                    source = "youtube_live_dynamic"
                )
            }
        }

        // 3. Deeper scroll page without active continuation: fetch 2 distinct random categories + Shorts in parallel
        if (page > 0) {
            val (bucketA, bucketB, shortsPage) = coroutineScope {
                val aDef = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = freshQueries[idxA],
                        sortOption = pickSort(0),
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = (page % 2 == 0)
                    )
                }
                val bDef = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = freshQueries[idxB],
                        sortOption = pickSort(1),
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = (page % 2 == 1)
                    )
                }
                val sDef = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = shortsQueries[shortsIdx],
                        sortOption = SearchSortOption.MOST_RELEVANT,
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = true
                    )
                }
                Triple(aDef.await(), bDef.await(), sDef.await())
            }
            val mixed = rankPage(
                interleaveMultiPools(
                    pools = listOf(bucketA.items, bucketB.items),
                    shorts = normalizeShortsBucket(shortsPage.items).take(8),
                    seed = effectiveSeed + page * 19
                )
            )
            if (mixed.isNotEmpty()) {
                return@withContext FeedPageResult(
                    items = mixed,
                    continuationToken = bucketA.continuationToken.ifBlank { bucketB.continuationToken },
                    hasMore = true,
                    source = "youtube_live_dynamic"
                )
            }
        }

        // 4. Direct YouTube Browse fallback (strictly regional BD/IN trending, never US GeoIP FEwhat_to_watch)
        val trendPage = fetchYouTubeBrowseInnerTube(browseId = "FEtrending", continuation = "", region = effectiveRegion, hl = hl)
        if (trendPage.items.isNotEmpty()) return@withContext trendPage.copy(items = rankPage(trendPage.items), hasMore = true)

        if (countryFilter == CountryFilter.ALL) {
            val inFallback = fetchYouTubeBrowseInnerTube(browseId = "FEtrending", continuation = "", region = "IN", hl = hl)
            if (inFallback.items.isNotEmpty()) return@withContext inFallback.copy(items = rankPage(inFallback.items), hasMore = true)
        }

        // 5. Dynamic current-year YouTube InnerTube Search
        val fallbackQuery = freshQueries[(effectiveSeed + page) % freshQueries.size]
        val innerTubeFallback = searchYouTubeInnerTubePage(
            query = fallbackQuery,
            sortOption = SearchSortOption.LATEST_UPLOADS,
            continuation = "",
            region = effectiveRegion,
            hl = hl,
            freshWeekFilter = true
        )
        if (innerTubeFallback.items.isNotEmpty()) {
            return@withContext innerTubeFallback.copy(items = rankPage(innerTubeFallback.items), hasMore = true)
        }

        // 6. Hardened YouTube Web initial-data fallback (with gl/hl region injection)
        val htmlItems = rankPage(
            searchYouTubeHtml(
                query = fallbackQuery,
                sortOption = SearchSortOption.LATEST_UPLOADS,
                region = effectiveRegion,
                hl = hl
            )
        )
        if (htmlItems.isNotEmpty()) {
            return@withContext FeedPageResult(items = htmlItems, hasMore = true, source = "youtube_html")
        }

        // 7. Health-ranked Piped / Invidious mirror fallback
        for (base in rankHealthyMirrors(pipedInstances, "piped", limit = 4)) {
            val t0 = System.nanoTime()
            val (code, body) = getTextFastWithCode("$base/trending?region=$effectiveRegion")
            val ms = (System.nanoTime() - t0) / 1_000_000L
            val parsed = if (code in 200..299 && !body.isNullOrBlank()) {
                runCatching { parsePipedArray(JSONArray(body)) }.getOrDefault(emptyList())
            } else emptyList()
            recordMirrorOutcome(base, "piped", parsed.isNotEmpty(), ms, code)
            if (parsed.isNotEmpty()) {
                return@withContext FeedPageResult(items = rankPage(parsed), hasMore = true, source = "piped_trending")
            }
        }
        for (base in rankHealthyMirrors(invidiousInstances, "invidious", limit = 4)) {
            val t0 = System.nanoTime()
            val (code, body) = getTextFastWithCode("$base/api/v1/trending?region=$effectiveRegion")
            val ms = (System.nanoTime() - t0) / 1_000_000L
            val parsed = if (code in 200..299 && !body.isNullOrBlank()) {
                runCatching { parseInvidiousArray(JSONArray(body)) }.getOrDefault(emptyList())
            } else emptyList()
            recordMirrorOutcome(base, "invidious", parsed.isNotEmpty(), ms, code)
            if (parsed.isNotEmpty()) {
                return@withContext FeedPageResult(items = rankPage(parsed), hasMore = true, source = "invidious_trending")
            }
        }

        // 8. Backup Layer 5: Cloudflare Edge / Cloud Origin API relay (works even if YouTube & public mirrors are ISP-blocked)
        val cloudTrending = fetchCloudFeedItems(
            action = "trending",
            region = effectiveRegion,
            hl = hl,
            countryFilter = countryFilter
        )
        if (cloudTrending.isNotEmpty()) {
            return@withContext FeedPageResult(items = rankPage(cloudTrending), hasMore = true, source = "cloud_edge_trending")
        }

        FeedPageResult(items = emptyList(), hasMore = false, source = "none")
    }

    private fun fetchCloudFeedItems(
        action: String,
        query: String = "",
        region: String = "BD",
        hl: String = "en",
        countryFilter: CountryFilter = CountryFilter.ALL
    ): List<MediaItem> {
        val primaryBase = getEffectiveCloudApiBase()
        val bases = if (primaryBase != DEFAULT_CLOUD_ORIGIN) {
            listOf(primaryBase, DEFAULT_CLOUD_ORIGIN)
        } else {
            listOf(DEFAULT_CLOUD_ORIGIN)
        }
        val countryParam = when (countryFilter) {
            CountryFilter.BD -> "BD"
            CountryFilter.IN -> "IN"
            CountryFilter.ALL -> "ALL"
        }
        for (base in bases) {
            val url = buildString {
                append("$base/api/yt?action=$action&gl=$region&hl=$hl&country=$countryParam")
                if (query.isNotBlank()) {
                    append("&q=${URLEncoder.encode(query, "UTF-8")}")
                }
            }
            val (code, body) = getTextFastWithCode(url)
            if (code in 200..299 && !body.isNullOrBlank()) {
                val parsed = runCatching {
                    val root = JSONObject(body)
                    val arr = root.optJSONArray("items") ?: JSONArray()
                    val out = mutableListOf<MediaItem>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        if (!UrlSecurity.isValidYouTubeId(id)) continue
                        val title = obj.optString("title").trim()
                        if (title.isBlank()) continue
                        val durSec = obj.optLong("durationSec", 0L)
                        out.add(
                            MediaItem(
                                id = id,
                                title = title,
                                channel = obj.optString("channel", "YouTube").ifBlank { "YouTube" },
                                thumbnailUrl = obj.optString("thumbnailUrl")
                                    .ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
                                durationText = obj.optString("durationText").ifBlank { formatDuration(durSec) },
                                durationSec = durSec,
                                viewsText = obj.optString("viewsText"),
                                viewsCount = obj.optLong("viewsCount", 0L),
                                uploadedTimestamp = obj.optLong("uploadedTimestamp", 0L),
                                isShort = obj.optBoolean("isShort", false),
                                source = MediaSource.YOUTUBE
                            )
                        )
                    }
                    out
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    suspend fun searchVideos(
        query: String,
        sortOption: SearchSortOption = SearchSortOption.MOST_RELEVANT
    ): List<MediaItem> = searchVideosPage(query = query, sortOption = sortOption).items

    suspend fun searchVideosPage(
        query: String,
        sortOption: SearchSortOption = SearchSortOption.MOST_RELEVANT,
        continuationToken: String = "",
        page: Int = 0,
        refreshSeed: Int = 0,
        region: String = "BD",
        hl: String = "en",
        countryFilter: CountryFilter = CountryFilter.BD,
        verifiedOnly: Boolean = false,
        isVoiceQuery: Boolean = false,
        voiceAlternatives: List<String> = emptyList(),
        exactOnly: Boolean = false
    ): FeedPageResult = withContext(Dispatchers.IO) {
        val effectiveRegion = when (countryFilter) {
            CountryFilter.BD -> "BD"
            CountryFilter.IN -> "IN"
            CountryFilter.ALL -> region.ifBlank { "BD" }.let { if (it.equals("US", ignoreCase = true)) "BD" else it }
        }
        val y = currentCalendarYear()
        val cleanQuery = query.trim().ifEmpty { "trending bangla hindi movie natok $y" }
        val cleanCont = continuationToken.trim()

        fun rankSearch(items: List<MediaItem>): List<MediaItem> =
            ZoneCatalog.rankAndFilterByAuthenticity(
                items = items,
                verifiedOnly = verifiedOnly,
                countryFilter = countryFilter,
                query = cleanQuery
            )

        // 0. Direct YouTube URL or 11-char video ID lookup (full YouTube access)
        val directId = if (cleanCont.isEmpty() && page == 0) extractDirectVideoId(cleanQuery) else null
        if (directId != null) {
            val directItem = fetchVideoById(directId)
            val related = fetchRelatedVideosInnerTube(videoId = directId, continuation = "", region = effectiveRegion)
            val merged = buildList {
                if (directItem != null) add(ZoneCatalog.annotateAuthenticity(directItem, cleanQuery))
                related.items.forEach { if (it.id != directId) add(ZoneCatalog.annotateAuthenticity(it, cleanQuery)) }
            }
            if (merged.isNotEmpty()) {
                return@withContext FeedPageResult(
                    items = merged,
                    continuationToken = related.continuationToken,
                    hasMore = true,
                    source = "youtube_direct_id",
                    originalQuery = cleanQuery
                )
            }
        }

        // 1. Follow real continuation token when present
        if (cleanCont.startsWith("search:")) {
            val raw = cleanCont.removePrefix("search:")
            val next = searchYouTubeInnerTubePage(
                query = cleanQuery,
                sortOption = sortOption,
                continuation = raw,
                region = effectiveRegion,
                hl = hl
            )
            if (next.items.isNotEmpty()) {
                return@withContext next.copy(items = rankSearch(next.items), hasMore = true, originalQuery = cleanQuery)
            }
        } else if (cleanCont.startsWith("next:")) {
            val raw = cleanCont.removePrefix("next:")
            val next = fetchRelatedVideosInnerTube(videoId = "", continuation = raw, region = effectiveRegion)
            if (next.items.isNotEmpty()) {
                return@withContext next.copy(items = rankSearch(next.items), hasMore = true, originalQuery = cleanQuery)
            }
        }

        // Build rotated query variant for refresh or deeper pages when continuation ends
        val modifiers = listOf("", "new $y", "latest $y", "full hd", "official", "trending $y", "best")
        val modIndex = (refreshSeed + page) % modifiers.size
        val effectiveQuery = if ((refreshSeed > 0 || page > 0) && modifiers[modIndex].isNotEmpty() && !cleanQuery.contains(modifiers[modIndex], ignoreCase = true)) {
            "$cleanQuery ${modifiers[modIndex]}".trim()
        } else {
            cleanQuery
        }
        val effectiveSort = if (refreshSeed > 0 && sortOption == SearchSortOption.MOST_RELEVANT && refreshSeed % 2 == 1) {
            SearchSortOption.LATEST_UPLOADS
        } else {
            sortOption
        }

        // 2. Primary: Direct YouTube InnerTube Search + YouTube Official Suggest in parallel on page 0
        val shouldCheckSpelling = cleanCont.isEmpty() && page == 0 && !exactOnly
        val (innerTubePage, ytSuggestions) = if (shouldCheckSpelling) {
            coroutineScope {
                val searchDeferred = async(Dispatchers.IO) {
                    searchYouTubeInnerTubePage(
                        query = effectiveQuery,
                        sortOption = effectiveSort,
                        continuation = "",
                        region = effectiveRegion,
                        hl = hl,
                        freshWeekFilter = false
                    )
                }
                val suggestDeferred = async(Dispatchers.IO) {
                    val primarySuggestions = fetchYouTubeSpellSuggestions(cleanQuery, effectiveRegion, hl)
                    val altSuggestions = voiceAlternatives
                        .filter { it.isNotBlank() && !it.equals(cleanQuery, ignoreCase = true) }
                        .take(2)
                        .flatMap { fetchYouTubeSpellSuggestions(it, effectiveRegion, hl).take(3) }
                    (primarySuggestions + altSuggestions).distinctBy { it.lowercase() }.take(8)
                }
                searchDeferred.await() to suggestDeferred.await()
            }
        } else {
            searchYouTubeInnerTubePage(
                query = effectiveQuery,
                sortOption = effectiveSort,
                continuation = "",
                region = effectiveRegion,
                hl = hl,
                freshWeekFilter = (page > 0 && page % 2 == 1 && sortOption == SearchSortOption.MOST_RELEVANT)
            ) to emptyList()
        }

        val ytCorrected = innerTubePage.correctedQuery.trim()
        val chosenCorrection = if (shouldCheckSpelling) {
            pickBestSpellCorrection(
                rawQuery = cleanQuery,
                alternatives = voiceAlternatives,
                suggestions = ytSuggestions,
                ytCorrected = ytCorrected,
                isVoice = isVoiceQuery
            )
        } else ""

        // If spelling correction found a proper query different from what InnerTube already auto-corrected, fetch proper-spelling results first
        val finalPrimaryPage = if (
            chosenCorrection.isNotBlank() &&
            !chosenCorrection.equals(cleanQuery, ignoreCase = true) &&
            !chosenCorrection.equals(ytCorrected, ignoreCase = true) &&
            (isVoiceQuery || innerTubePage.items.size < 8)
        ) {
            val correctedPage = searchYouTubeInnerTubePage(
                query = chosenCorrection,
                sortOption = effectiveSort,
                continuation = "",
                region = effectiveRegion,
                hl = hl,
                freshWeekFilter = false
            )
            if (correctedPage.items.isNotEmpty()) {
                val mergedItems = LinkedHashMap<String, MediaItem>()
                correctedPage.items.forEach { mergedItems[it.id] = it }
                innerTubePage.items.forEach { if (!mergedItems.containsKey(it.id)) mergedItems[it.id] = it }
                correctedPage.copy(
                    items = mergedItems.values.toList(),
                    continuationToken = correctedPage.continuationToken.ifBlank { innerTubePage.continuationToken },
                    hasMore = true,
                    correctedQuery = chosenCorrection,
                    originalQuery = cleanQuery,
                    suggestions = ytSuggestions.filterNot { it.equals(chosenCorrection, ignoreCase = true) }.take(5)
                )
            } else {
                innerTubePage.copy(
                    correctedQuery = ytCorrected.ifBlank { chosenCorrection },
                    originalQuery = cleanQuery,
                    suggestions = ytSuggestions.take(5)
                )
            }
        } else {
            innerTubePage.copy(
                correctedQuery = if (chosenCorrection.isNotBlank() && !chosenCorrection.equals(cleanQuery, ignoreCase = true)) {
                    chosenCorrection
                } else {
                    ytCorrected
                },
                originalQuery = cleanQuery,
                suggestions = ytSuggestions.filterNot { it.equals(cleanQuery, ignoreCase = true) }.take(5)
            )
        }

        if (finalPrimaryPage.items.isNotEmpty()) {
            return@withContext finalPrimaryPage.copy(items = rankSearch(finalPrimaryPage.items), hasMore = true)
        }

        val fallbackQuery = finalPrimaryPage.correctedQuery.ifBlank { effectiveQuery }

        // 3. Hardened YouTube Web initial-data parser (with consent cookie bypass + gl/hl region injection)
        val htmlItems = rankSearch(
            searchYouTubeHtml(
                query = fallbackQuery,
                sortOption = effectiveSort,
                region = effectiveRegion,
                hl = hl
            )
        )
        if (htmlItems.isNotEmpty()) {
            return@withContext FeedPageResult(
                items = htmlItems,
                hasMore = true,
                source = "youtube_html",
                correctedQuery = finalPrimaryPage.correctedQuery,
                originalQuery = cleanQuery,
                suggestions = finalPrimaryPage.suggestions
            )
        }

        val encoded = URLEncoder.encode(fallbackQuery, "UTF-8")

        // 4. Health-ranked Piped fallback
        for (base in rankHealthyMirrors(pipedInstances, "piped", limit = 4)) {
            val t0 = System.nanoTime()
            val (code, body) = getTextFastWithCode("$base/search?q=$encoded&filter=videos")
            val ms = (System.nanoTime() - t0) / 1_000_000L
            val parsed = if (code in 200..299 && !body.isNullOrBlank()) {
                runCatching {
                    val root = JSONObject(body)
                    parsePipedArray(root.optJSONArray("items") ?: JSONArray())
                }.getOrDefault(emptyList())
            } else emptyList()
            recordMirrorOutcome(base, "piped", parsed.isNotEmpty(), ms, code)
            if (parsed.isNotEmpty()) {
                return@withContext FeedPageResult(
                    items = rankSearch(parsed),
                    hasMore = true,
                    source = "piped_search",
                    correctedQuery = finalPrimaryPage.correctedQuery,
                    originalQuery = cleanQuery,
                    suggestions = finalPrimaryPage.suggestions
                )
            }
        }

        // 5. Health-ranked Invidious fallback
        val invSort = when (effectiveSort) {
            SearchSortOption.MOST_RELEVANT -> "relevance"
            SearchSortOption.LATEST_UPLOADS -> "upload_date"
            SearchSortOption.MOST_VIEWED -> "view_count"
        }
        for (base in rankHealthyMirrors(invidiousInstances, "invidious", limit = 4)) {
            val t0 = System.nanoTime()
            val (code, body) = getTextFastWithCode("$base/api/v1/search?q=$encoded&type=video&sort_by=$invSort&region=$effectiveRegion&page=${page + 1}")
            val ms = (System.nanoTime() - t0) / 1_000_000L
            val parsed = if (code in 200..299 && !body.isNullOrBlank()) {
                runCatching { parseInvidiousArray(JSONArray(body)) }.getOrDefault(emptyList())
            } else emptyList()
            recordMirrorOutcome(base, "invidious", parsed.isNotEmpty(), ms, code)
            if (parsed.isNotEmpty()) {
                return@withContext FeedPageResult(
                    items = rankSearch(parsed),
                    hasMore = true,
                    source = "invidious_search",
                    correctedQuery = finalPrimaryPage.correctedQuery,
                    originalQuery = cleanQuery,
                    suggestions = finalPrimaryPage.suggestions
                )
            }
        }

        // 6. Backup Layer 5: Cloudflare Edge / Cloud Origin API search relay
        val cloudSearch = fetchCloudFeedItems(
            action = "search",
            query = fallbackQuery,
            region = effectiveRegion,
            hl = hl,
            countryFilter = countryFilter
        )
        if (cloudSearch.isNotEmpty()) {
            return@withContext FeedPageResult(
                items = rankSearch(cloudSearch),
                hasMore = true,
                source = "cloud_edge_search",
                correctedQuery = finalPrimaryPage.correctedQuery,
                originalQuery = cleanQuery,
                suggestions = finalPrimaryPage.suggestions
            )
        }

        FeedPageResult(
            items = emptyList(),
            hasMore = false,
            source = "none",
            correctedQuery = finalPrimaryPage.correctedQuery,
            originalQuery = cleanQuery,
            suggestions = finalPrimaryPage.suggestions
        )
    }

    suspend fun fetchVideoById(videoId: String): MediaItem? = withContext(Dispatchers.IO) {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return@withContext null
        val playerJson = postInnerTubePlayer(
            videoId = videoId,
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            userAgent = DEFAULT_STREAM_UA,
            useFastClient = true
        )
        val details = playerJson?.optJSONObject("videoDetails")
        if (details != null) {
            val title = details.optString("title").trim()
            if (title.isNotBlank()) {
                val dur = details.optString("lengthSeconds").toLongOrNull() ?: 0L
                val views = details.optString("viewCount").toLongOrNull() ?: 0L
                return@withContext MediaItem(
                    id = videoId,
                    title = title,
                    channel = details.optString("author").ifBlank { "YouTube" },
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    durationSec = dur,
                    durationText = formatDuration(dur),
                    viewsText = if (views > 0L) formatViews(views) else "",
                    viewsCount = views,
                    uploadedTimestamp = System.currentTimeMillis(),
                    source = MediaSource.YOUTUBE
                )
            }
        }
        // Backup: YouTube oEmbed
        val oembed = getTextFast("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json")
        if (!oembed.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(oembed)
                val title = obj.optString("title").trim()
                if (title.isNotBlank()) {
                    return@withContext MediaItem(
                        id = videoId,
                        title = title,
                        channel = obj.optString("author_name").ifBlank { "YouTube" },
                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        source = MediaSource.YOUTUBE
                    )
                }
            }
        }
        null
    }

    suspend fun fetchRelatedVideos(
        videoId: String,
        continuationToken: String = "",
        region: String = "BD"
    ): FeedPageResult = withContext(Dispatchers.IO) {
        val rawCont = continuationToken.removePrefix("next:")
        fetchRelatedVideosInnerTube(videoId = videoId, continuation = rawCont, region = region)
    }

    fun extractDirectVideoId(raw: String): String? {
        val trimmed = raw.trim()
        if (UrlSecurity.isValidYouTubeId(trimmed)) return trimmed
        val patterns = listOf(
            Regex("""(?:youtube\.com/watch\?[^#\s]*v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/|youtube\.com/live/)([a-zA-Z0-9_-]{11})""")
        )
        for (p in patterns) {
            val hit = p.find(trimmed)?.groupValues?.getOrNull(1)
            if (hit != null && UrlSecurity.isValidYouTubeId(hit)) return hit
        }
        return null
    }

    private suspend fun OkHttpClient.executeCancellable(req: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = newCall(req)
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        runCatching { response.close() }
                    }
                }
            })
        }

    private suspend fun getTextFastWithCodeCancellable(
        url: String,
        client: OkHttpClient = fastMirrorClient
    ): Pair<Int, String?> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "application/json, text/plain, */*")
                .build()
            client.executeCancellable(req).use { res ->
                res.code to (if (res.isSuccessful) res.body?.string() else null)
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            0 to null
        }
    }

    private fun getTextFastWithCode(url: String, client: OkHttpClient = fastMirrorClient): Pair<Int, String?> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "application/json, text/plain, */*")
                .build()
            client.newCall(req).execute().use { res ->
                res.code to (if (res.isSuccessful) res.body?.string() else null)
            }
        } catch (_: Exception) {
            0 to null
        }
    }

    private fun inferShortUaKey(userAgent: String): String {
        val lower = userAgent.lowercase()
        return when {
            lower.contains("vr.oculus") -> "vr"
            lower.contains("ios.youtube") || lower.contains("iphone") -> "ios"
            lower.contains("youtube.kids") -> "kids"
            lower.contains("android.youtube") || lower.contains("youtube.creator") -> "android"
            else -> "browser"
        }
    }

    private fun getTextFast(url: String): String? = getTextFastWithCode(url).second

    private fun interleaveMultiPools(
        pools: List<List<MediaItem>>,
        shorts: List<MediaItem> = emptyList(),
        seed: Int
    ): List<MediaItem> {
        val rng = java.util.Random(seed.toLong() * 2654435761L + 31L)
        val nonEmptyPools = pools
            .map { pool ->
                val list = pool.distinctBy { it.id }.toMutableList()
                if (list.size > 1) Collections.shuffle(list, rng)
                list
            }
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (nonEmptyPools.size > 1) {
            Collections.shuffle(nonEmptyPools, rng)
        }
        val merged = LinkedHashMap<String, MediaItem>()
        val maxLen = nonEmptyPools.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (pool in nonEmptyPools) {
                val item = pool.getOrNull(i) ?: continue
                if (!merged.containsKey(item.id)) {
                    merged[item.id] = item
                }
            }
        }
        val shuffledShorts = shorts.distinctBy { it.id }.toMutableList()
        if (shuffledShorts.size > 1) Collections.shuffle(shuffledShorts, rng)
        for (s in shuffledShorts) {
            if (!merged.containsKey(s.id)) {
                merged[s.id] = s
            }
        }
        return merged.values.toList()
    }

    private fun normalizeSpellText(input: String): String =
        input.lowercase()
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun scoreQuerySimilarity(rawQuery: String, candidate: String): Double {
        val na = normalizeSpellText(rawQuery)
        val nb = normalizeSpellText(candidate)
        if (na.isBlank() || nb.isBlank()) return 0.0
        if (na == nb) return 1.0
        val maxLen = maxOf(na.length, nb.length).coerceAtLeast(1)
        val charSim = 1.0 - (levenshteinDistance(na, nb).toDouble() / maxLen.toDouble())
        val aTokens = na.split(" ").filter { it.isNotBlank() }
        val bTokens = nb.split(" ").filter { it.isNotBlank() }
        if (aTokens.isEmpty() || bTokens.isEmpty()) return charSim
        var matched = 0.0
        for (tok in aTokens) {
            var best = 0.0
            for (bt in bTokens) {
                if (bt == tok || bt.startsWith(tok) || tok.startsWith(bt)) {
                    best = 1.0
                    break
                }
                val d = levenshteinDistance(tok, bt)
                val maxT = maxOf(tok.length, bt.length).coerceAtLeast(1)
                val sim = 1.0 - (d.toDouble() / maxT.toDouble())
                if (sim > best) best = sim
            }
            matched += best
        }
        val tokenSim = matched / aTokens.size.toDouble()
        return (charSim * 0.45 + tokenSim * 0.55).coerceIn(0.0, 1.0)
    }

    suspend fun fetchLiveSuggestions(
        query: String,
        countryFilter: CountryFilter = CountryFilter.BD,
        safety: com.example.model.SafetySettings = com.example.model.SafetySettings(),
        hl: String = "en"
    ): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val regionDefaults = ZoneCatalog.countryTrendingSuggestions(countryFilter, safety)
        if (clean.length < 2) {
            return@withContext regionDefaults
        }
        val effectiveRegion = countryFilter.gl.ifBlank { "US" }
        val raw = fetchYouTubeSpellSuggestions(clean, effectiveRegion, hl)
        val filtered = raw.filterNot { suggestion ->
            ZoneCatalog.matchesCrossCountryBleed(suggestion, countryFilter, clean)
        }
        val lowerQ = clean.lowercase()
        val matchingDefaults = regionDefaults.filter { def ->
            def.lowercase().contains(lowerQ) &&
                filtered.none { it.equals(def, ignoreCase = true) }
        }
        val combined = (filtered + matchingDefaults).distinctBy { it.lowercase() }.take(8)
        combined.ifEmpty { regionDefaults.take(6) }
    }

    private fun fetchYouTubeSpellSuggestions(query: String, region: String = "BD", hl: String = "en"): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val safeGl = region.trim().uppercase().ifBlank { "US" }
        val safeHl = hl.trim().lowercase().ifBlank { "en" }
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=$safeHl&gl=$safeGl&q=$encoded"
            val (code, body) = getTextFastWithCode(url)
            if (code !in 200..299 || body.isNullOrBlank()) return emptyList()
            val arr = JSONArray(body)
            val listArr = arr.optJSONArray(1) ?: return emptyList()
            buildList {
                for (i in 0 until listArr.length()) {
                    val s = listArr.optString(i).trim()
                    if (s.isNotBlank()) add(s)
                }
            }.distinctBy { it.lowercase() }.take(8)
        }.getOrDefault(emptyList())
    }

    private fun extractYouTubeSpellCorrection(root: JSONObject): String {
        fun readRuns(obj: JSONObject?): String {
            if (obj == null) return ""
            val simple = obj.optString("simpleText").trim()
            if (simple.isNotBlank()) return simple
            val runs = obj.optJSONArray("runs") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString().trim()
        }

        var found = ""
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 14 || found.isNotBlank()) return
            when (node) {
                is JSONObject -> {
                    val showing = node.optJSONObject("showingResultsForRenderer")
                    if (showing != null) {
                        val c = readRuns(showing.optJSONObject("correctedQuery"))
                        if (c.isNotBlank()) {
                            found = c
                            return
                        }
                    }
                    val didYouMean = node.optJSONObject("didYouMeanRenderer")
                    if (didYouMean != null) {
                        val c = readRuns(didYouMean.optJSONObject("correctedQuery"))
                        if (c.isNotBlank()) {
                            found = c
                            return
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext() && found.isBlank()) {
                        walk(node.opt(keys.next()), depth + 1)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (found.isNotBlank()) break
                        walk(node.opt(i), depth + 1)
                    }
                }
            }
        }
        walk(root, 0)
        return found
    }

    private fun pickBestSpellCorrection(
        rawQuery: String,
        alternatives: List<String>,
        suggestions: List<String>,
        ytCorrected: String,
        isVoice: Boolean
    ): String {
        val cleanRaw = rawQuery.trim()
        if (cleanRaw.isBlank()) return ""
        if (ytCorrected.isNotBlank() && !ytCorrected.equals(cleanRaw, ignoreCase = true)) {
            return ytCorrected
        }
        val pool = (suggestions + alternatives)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        if (pool.isEmpty()) return ""
        // If user's exact spelling already appears in YouTube suggestions, keep it unless voice found a much cleaner canonical form
        if (!isVoice && pool.any { it.equals(cleanRaw, ignoreCase = true) }) {
            return ""
        }
        val threshold = if (isVoice) 0.56 else 0.66
        var bestCandidate = ""
        var bestScore = 0.0
        for (cand in pool) {
            if (cand.equals(cleanRaw, ignoreCase = true)) continue
            val rawSim = scoreQuerySimilarity(cleanRaw, cand)
            val altSim = alternatives.maxOfOrNull { scoreQuerySimilarity(it, cand) } ?: 0.0
            val combined = maxOf(rawSim, altSim)
            if (combined >= threshold && combined > bestScore) {
                bestScore = combined
                bestCandidate = cand
            }
        }
        return bestCandidate
    }

    suspend fun fetchSponsorSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return@withContext emptyList()
        val categories = URLEncoder.encode("""["sponsor","selfpromo","intro","outro","interaction"]""", "UTF-8")
        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$categories"
        val body = getText(url) ?: return@withContext emptyList()
        runCatching {
            val arr = JSONArray(body)
            val list = mutableListOf<SponsorSegment>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val seg = obj.optJSONArray("segment") ?: continue
                if (seg.length() >= 2) {
                    val start = seg.optDouble(0, -1.0)
                    val end = seg.optDouble(1, -1.0)
                    val cat = obj.optString("category", "sponsor")
                    if (start >= 0.0 && end > start + 1.0) {
                        list.add(SponsorSegment(startSec = start, endSec = end, category = cat))
                    }
                }
            }
            list.sortedBy { it.startSec }
        }.getOrDefault(emptyList())
    }

    private data class InnerTubeClientSpec(
        val clientName: String,
        val clientId: String,
        val clientVersion: String,
        val userAgent: String,
        val extraClientFields: Map<String, Any> = emptyMap()
    )

    suspend fun fetchDirectStreams(
        videoId: String,
        fastStartup: Boolean = false,
        preferAudioOnly: Boolean = false,
        forceFresh: Boolean = false,
        forDownload: Boolean = false,
        retryAttempt: Int = 0,
        maxPreferredHeightPx: Int = 1080,
        preferSmooth1080p: Boolean = true,
        onMirrorProbeStatus: ((MirrorProbeStatus) -> Unit)? = null
    ): StreamUrlsResult = withContext(Dispatchers.IO) {
        if (!UrlSecurity.isValidYouTubeId(videoId)) {
            return@withContext StreamUrlsResult(null, null)
        }
        val nowMs = System.currentTimeMillis()
        val inFlightKey = "${videoId}_${if (preferAudioOnly) "a" else "v"}"
        if (forceFresh) {
            streamCache.remove(videoId)
            com.example.service.PrewarmedVideoHeadCache.invalidate(videoId)
            resetDirectIpBotBlock()
        } else {
            getCachedStreamFor(videoId, preferAudioOnly)?.let { cachedRes ->
                return@withContext cachedRes
            }
        }
        val myInFlight: CompletableDeferred<StreamUrlsResult>? = if (!forceFresh) {
            val candidate = CompletableDeferred<StreamUrlsResult>()
            val existing = inFlightStreamFetches.putIfAbsent(inFlightKey, candidate)
            if (existing != null) {
                val joined = runCatching { withTimeoutOrNull(4500L) { existing.await() } }.getOrNull()
                if (joined != null && (joined.videoCandidates.isNotEmpty() || joined.audioCandidates.isNotEmpty())) {
                    return@withContext joined
                }
                null
            } else {
                candidate
            }
        } else null
        try {
        val videoCandidates = Collections.synchronizedList(mutableListOf<StreamCandidate>())
        val audioCandidates = Collections.synchronizedList(mutableListOf<StreamCandidate>())
        val seenUrls = Collections.synchronizedSet(HashSet<String>())
        val deviceLocalDirectUrls = Collections.synchronizedSet(HashSet<String>())
        val cloudServerDirectUrls = Collections.synchronizedSet(HashSet<String>())

        fun hasProgressiveVideo(): Boolean = synchronized(videoCandidates) {
            videoCandidates.any { !DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType) }
        }

        fun hasDeviceLocalProgressiveVideo(): Boolean = synchronized(videoCandidates) {
            videoCandidates.any {
                it.url in deviceLocalDirectUrls && !DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType)
            }
        }

        fun hasM4aAudio(): Boolean = synchronized(audioCandidates) {
            audioCandidates.any { DownloadFormatResolver.isM4aAacCandidate(it) }
        }

        fun hasDeviceLocalM4aAudio(): Boolean = synchronized(audioCandidates) {
            audioCandidates.any { it.url in deviceLocalDirectUrls && DownloadFormatResolver.isM4aAacCandidate(it) }
        }

        fun addCandidate(
            url: String,
            mime: String,
            isAudio: Boolean,
            heightPx: Int = 0,
            qualityLabel: String = "",
            userAgent: String = DEFAULT_STREAM_UA,
            bitrate: Int = 0,
            fps: Int = 30
        ) {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://") || !seenUrls.add(trimmed)) return
            val cleanMime = mime.substringBefore(";").trim().lowercase()
            if (isAudio && cleanMime.startsWith("video/")) return
            if (!isAudio && cleanMime.startsWith("audio/")) return
            if (isAudio) {
                audioCandidates.add(
                    StreamCandidate(
                        url = trimmed,
                        mimeType = cleanMime.ifBlank { DownloadFormatResolver.inferMimeFromUrl(trimmed).ifBlank { "audio/mp4" } },
                        isAudioOnly = true,
                        heightPx = 0,
                        qualityLabel = qualityLabel.ifBlank { "Audio" },
                        userAgent = userAgent,
                        bitrate = bitrate,
                        fps = fps
                    )
                )
            } else {
                videoCandidates.add(
                    StreamCandidate(
                        url = trimmed,
                        mimeType = cleanMime.ifBlank { DownloadFormatResolver.inferMimeFromUrl(trimmed).ifBlank { "video/mp4" } },
                        isAudioOnly = false,
                        heightPx = heightPx,
                        qualityLabel = qualityLabel.ifBlank { if (heightPx > 0) "${heightPx}p" else "MP4" },
                        userAgent = userAgent,
                        bitrate = bitrate,
                        fps = fps
                    )
                )
            }
        }

        val adaptiveVideoCandidates = Collections.synchronizedList(mutableListOf<StreamCandidate>())
        val adaptiveVideoSeen = Collections.synchronizedSet(mutableSetOf<String>())
        data class CipheredFormatEntry(
            val rawCipher: String,
            val mimeType: String,
            val heightPx: Int,
            val qualityLabel: String,
            val userAgent: String,
            val bitrate: Int,
            val fps: Int,
            val isAdaptive: Boolean,
            val isDeviceLocal: Boolean
        )
        val cipheredFormats = Collections.synchronizedList(mutableListOf<CipheredFormatEntry>())
        val requiresCipherCount = AtomicInteger(0)
        val cipherSolvedCount = AtomicInteger(0)
        val dashManifestRef = AtomicReference("")

        fun ingestStreamingData(streamingData: JSONObject?, userAgent: String, isDeviceLocal: Boolean = true) {
            if (streamingData == null) return
            val dashUrl = streamingData.optString("dashManifestUrl").trim()
            if (dashUrl.startsWith("https://")) {
                dashManifestRef.compareAndSet("", dashUrl)
            }
            val formats = streamingData.optJSONArray("formats") ?: JSONArray()
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val url = f.optString("url").trim()
                if (url.isBlank() && (f.has("signatureCipher") || f.has("cipher"))) {
                    requiresCipherCount.incrementAndGet()
                    val rawC = f.optString("signatureCipher").ifBlank { f.optString("cipher") }
                    if (rawC.isNotBlank()) {
                        val h = f.optInt("height", 0)
                        val qLabel = f.optString("qualityLabel", if (h > 0) "${h}p" else "MP4")
                        cipheredFormats.add(
                            CipheredFormatEntry(
                                rawCipher = rawC,
                                mimeType = f.optString("mimeType", "video/mp4"),
                                heightPx = h,
                                qualityLabel = qLabel,
                                userAgent = userAgent,
                                bitrate = f.optInt("bitrate", f.optInt("averageBitrate", 0)),
                                fps = f.optInt("fps", if (qLabel.contains("60")) 60 else 30),
                                isAdaptive = false,
                                isDeviceLocal = isDeviceLocal
                            )
                        )
                    }
                    continue
                }
                val mime = f.optString("mimeType", "video/mp4")
                val h = f.optInt("height", 0)
                val qLabel = f.optString("qualityLabel", if (h > 0) "${h}p" else "MP4")
                val br = f.optInt("bitrate", f.optInt("averageBitrate", 0))
                val parsedFps = f.optInt("fps", if (qLabel.contains("60")) 60 else 30)
                if (url.startsWith("https://") && mime.startsWith("video/")) {
                    if (isDeviceLocal) deviceLocalDirectUrls.add(url)
                    addCandidate(url, mime, isAudio = false, heightPx = h, qualityLabel = qLabel, userAgent = userAgent, bitrate = br, fps = parsedFps)
                }
            }

            val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                val url = f.optString("url").trim()
                if (url.isBlank() && (f.has("signatureCipher") || f.has("cipher"))) {
                    requiresCipherCount.incrementAndGet()
                    val rawC = f.optString("signatureCipher").ifBlank { f.optString("cipher") }
                    if (rawC.isNotBlank()) {
                        val h = f.optInt("height", 0)
                        val qLabel = f.optString("qualityLabel", f.optString("audioQuality", if (h > 0) "${h}p HD" else "M4A"))
                        cipheredFormats.add(
                            CipheredFormatEntry(
                                rawCipher = rawC,
                                mimeType = f.optString("mimeType", ""),
                                heightPx = h,
                                qualityLabel = qLabel,
                                userAgent = userAgent,
                                bitrate = f.optInt("bitrate", f.optInt("averageBitrate", 0)),
                                fps = f.optInt("fps", if (qLabel.contains("60")) 60 else 30),
                                isAdaptive = true,
                                isDeviceLocal = isDeviceLocal
                            )
                        )
                    }
                    continue
                }
                val mime = f.optString("mimeType")
                val h = f.optInt("height", 0)
                val br = f.optInt("bitrate", f.optInt("averageBitrate", 0))
                if (url.startsWith("https://") && mime.startsWith("video/") && h >= 360 && adaptiveVideoSeen.add(url)) {
                    val qLabel = f.optString("qualityLabel", "${h}p HD")
                    val parsedFps = f.optInt("fps", if (qLabel.contains("60")) 60 else 30)
                    adaptiveVideoCandidates.add(
                        StreamCandidate(
                            url = url,
                            mimeType = mime.substringBefore(';').trim().lowercase(),
                            isAudioOnly = false,
                            heightPx = h,
                            qualityLabel = qLabel,
                            userAgent = userAgent,
                            bitrate = br,
                            fps = parsedFps
                        )
                    )
                }
            }
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                val url = f.optString("url").trim()
                val mime = f.optString("mimeType")
                val br = f.optInt("bitrate", f.optInt("averageBitrate", 0))
                val aq = f.optString("audioQuality", "M4A")
                if (url.startsWith("https://") && mime.startsWith("audio/mp4")) {
                    if (isDeviceLocal) deviceLocalDirectUrls.add(url)
                    addCandidate(url, mime, isAudio = true, qualityLabel = aq, userAgent = userAgent, bitrate = br)
                }
            }
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                val url = f.optString("url").trim()
                val mime = f.optString("mimeType")
                val br = f.optInt("bitrate", f.optInt("averageBitrate", 0))
                val aq = f.optString("audioQuality", "Audio")
                if (url.startsWith("https://") && mime.startsWith("audio/")) {
                    if (isDeviceLocal) deviceLocalDirectUrls.add(url)
                    addCandidate(url, mime, isAudio = true, qualityLabel = aq, userAgent = userAgent, bitrate = br)
                }
            }
            val hls = streamingData.optString("hlsManifestUrl").trim()
            if (hls.startsWith("https://")) {
                if (isDeviceLocal) deviceLocalDirectUrls.add(hls)
                addCandidate(
                    hls,
                    "application/x-mpegurl",
                    isAudio = false,
                    heightPx = 720,
                    qualityLabel = "HLS",
                    userAgent = userAgent
                )
            }
        }

        // Only use WEB visitorData on web/embed clients — NEVER pass WEB visitorData to native mobile InnerTube clients
        val visitorData = if (fastStartup) {
            cachedVisitorData
        } else {
            val warm = cachedVisitorData
            if (!forceFresh && warm.isNotBlank() && nowMs - visitorDataFetchedAtMs < 10 * 60 * 1000L) {
                warm
            } else {
                withTimeoutOrNull(400L) { getVisitorDataFast() } ?: cachedVisitorData
            }
        }

        // Clean, verified Tier 1 native mobile & TV clients (zero dead/deprecated clients, zero WEB visitorData pollution)
        val tier1Clients = listOf(
            InnerTubeClientSpec(
                clientName = "ANDROID_VR",
                clientId = "28",
                clientVersion = "1.61.48",
                userAgent = DEFAULT_STREAM_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "androidSdkVersion" to 32
                )
            ),
            InnerTubeClientSpec(
                clientName = "ANDROID_VR",
                clientId = "28",
                clientVersion = "1.71.26",
                userAgent = ANDROID_VR_171_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "androidSdkVersion" to 32
                )
            ),
            InnerTubeClientSpec(
                clientName = "IOS",
                clientId = "5",
                clientVersion = "20.11.6",
                userAgent = IOS_2011_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2",
                    "osName" to "iPhone",
                    "osVersion" to "18.3.2.22D82"
                )
            ),
            InnerTubeClientSpec(
                clientName = "ANDROID",
                clientId = "3",
                clientVersion = "20.10.38",
                userAgent = ANDROID_2010_UA,
                extraClientFields = mapOf(
                    "osName" to "Android",
                    "osVersion" to "14",
                    "androidSdkVersion" to 34
                )
            ),
            InnerTubeClientSpec(
                clientName = "TVHTML5",
                clientId = "7",
                clientVersion = "7.20250923.13.00",
                userAgent = TVHTML5_COBALT_UA,
                extraClientFields = emptyMap()
            )
        )

        val mobileBrowserUa =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

        // Tier 2 backup unblock clients: TV/WEB embed players + ANDROID_TESTSUITE + legacy ANDROID_VR + Safari WEB HLS + MWEB + ANDROID_KIDS
        val tier2UnblockClients = listOf(
            InnerTubeClientSpec(
                clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                clientId = "85",
                clientVersion = "2.0",
                userAgent = TVHTML5_COBALT_UA,
                extraClientFields = mapOf("clientScreen" to "EMBED")
            ),
            InnerTubeClientSpec(
                clientName = "WEB_EMBEDDED_PLAYER",
                clientId = "56",
                clientVersion = "1.20260401.01.00",
                userAgent = WEB_SAFARI_UA,
                extraClientFields = mapOf("clientScreen" to "EMBED")
            ),
            InnerTubeClientSpec(
                clientName = "ANDROID_TESTSUITE",
                clientId = "30",
                clientVersion = "1.9",
                userAgent = ANDROID_2010_UA,
                extraClientFields = mapOf(
                    "osName" to "Android",
                    "osVersion" to "14",
                    "androidSdkVersion" to 34
                )
            ),
            InnerTubeClientSpec(
                clientName = "ANDROID_VR",
                clientId = "28",
                clientVersion = "1.60.19",
                userAgent = ANDROID_VR_LEGACY_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "androidSdkVersion" to 32
                )
            ),
            InnerTubeClientSpec(
                clientName = "WEB",
                clientId = "1",
                clientVersion = "2.20260401.01.00",
                userAgent = WEB_SAFARI_UA,
                extraClientFields = emptyMap()
            ),
            InnerTubeClientSpec(
                clientName = "MWEB",
                clientId = "2",
                clientVersion = "2.20260401.01.00",
                userAgent = mobileBrowserUa,
                extraClientFields = emptyMap()
            ),
            InnerTubeClientSpec(
                clientName = "ANDROID_KIDS",
                clientId = "29",
                clientVersion = "10.10.2",
                userAgent = ANDROID_KIDS_UA,
                extraClientFields = mapOf(
                    "osName" to "Android",
                    "osVersion" to "14",
                    "androidSdkVersion" to 34
                )
            )
        )
        val botBlockedHits = AtomicInteger(0)
        val cloudReportedBotBlocked = java.util.concurrent.atomic.AtomicBoolean(false)

        // Helper: Cloud/Edge unblocker (tries healthy Cloudflare Worker pool first, then Vercel origin)
        // Launched concurrently in the 5-layer parallel race below so videos open in ~0.5–1.5s!

        suspend fun fetchCloudUnblockerIntoCandidates() {
            val rawBases = buildList {
                if (cloudflareEnabled) {
                    val active = getActiveCloudflareWorkerUrl()
                    if (active.startsWith("https://")) add(active)
                    getCloudflareWorkerPool().forEach { w ->
                        if (w.startsWith("https://") && none { it.equals(w, ignoreCase = true) }) {
                            add(w)
                        }
                    }
                }
                if (
                    defaultCloudOriginCooldownUntilMs <= System.currentTimeMillis() &&
                    none { it.equals(DEFAULT_CLOUD_ORIGIN, ignoreCase = true) }
                ) {
                    add(DEFAULT_CLOUD_ORIGIN)
                }
            }
            val basesToTry = StreamRetryPolicy.rotatePool(rawBases, retryAttempt).take(3)
            if (basesToTry.isEmpty()) return

            // Race Cloudflare Worker(s) AND Vercel Origin IN PARALLEL so a slow/unreachable edge worker
            // NEVER delays fallback to Vercel origin!
            withTimeoutOrNull(if (fastStartup) 2800L else 4500L) {
                coroutineScope {
                    val cloudDone = CompletableDeferred<Unit>()
                    val remaining = AtomicInteger(basesToTry.size)
                    val jobs = basesToTry.map { cloudBase ->
                        launch(Dispatchers.IO) {
                            try {
                                val t0 = System.nanoTime()
                                val freshQuery = if (forceFresh) "&fresh=1" else ""
                                val (code, body) = getTextFastWithCodeCancellable(
                                    url = "$cloudBase/api/yt?action=streams&v=$videoId$freshQuery&mode=unblock",
                                    client = cloudUnblockerClient
                                )
                                val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                                val isCfBase = !cloudBase.equals(DEFAULT_CLOUD_ORIGIN, ignoreCase = true)
                                if (code in 200..299 && !body.isNullOrBlank()) {
                                    if (isCfBase) reportCloudflareWorkerOutcome(cloudBase, ok = true, httpCode = code, latencyMs = elapsedMs)
                                    var addedAny = false
                                    runCatching {
                                        val json = JSONObject(body)
                                        if (json.optBoolean("botBlocked", false)) {
                                            cloudReportedBotBlocked.set(true)
                                        }
                                        val vArr = json.optJSONArray("videoCandidates") ?: JSONArray()
                                        for (i in 0 until vArr.length()) {
                                            val c = vArr.optJSONObject(i) ?: continue
                                            val directUrl = c.optString("url").trim()
                                            val proxyPath = c.optString("proxyUrl").trim()
                                            val uaKey = c.optString("uaKey").trim().ifBlank { "vr" }
                                            val mime = c.optString("mimeType", "video/mp4")
                                            val height = c.optInt("heightPx", 360)
                                            val label = c.optString("qualityLabel", "Cloud MP4")
                                            val bitrate = c.optInt("bitrate", 0)
                                            // ALWAYS prefer the server-side proxy URL for progressive MP4/WebM because server-signed
                                            // googlevideo URLs are IP-bound to the cloud server IP and return HTTP 403 directly on the phone.
                                            // Skip proxy wrapping for HLS (.m3u8) manifests so relative segment URIs resolve natively.
                                            val isHlsCandidate = DownloadFormatResolver.isHlsCandidate(directUrl, mime)
                                            val effectiveProxyUrl = when {
                                                isHlsCandidate -> ""
                                                proxyPath.startsWith("/") -> "$cloudBase$proxyPath"
                                                directUrl.startsWith("https://") && !directUrl.contains("/api/yt?action=proxy") ->
                                                    "$cloudBase/api/yt?action=proxy&url=${URLEncoder.encode(directUrl, "UTF-8")}&ua=${URLEncoder.encode(uaKey, "UTF-8")}"
                                                else -> ""
                                            }
                                            if (effectiveProxyUrl.startsWith("https://")) {
                                                addCandidate(
                                                    url = effectiveProxyUrl,
                                                    mime = mime,
                                                    isAudio = false,
                                                    heightPx = height,
                                                    qualityLabel = if (isCfBase) "$label CF Edge" else "$label Cloud",
                                                    userAgent = mobileBrowserUa,
                                                    bitrate = bitrate
                                                )
                                                addedAny = true
                                            }
                                            if (directUrl.startsWith("https://")) {
                                                if (directUrl.contains("googlevideo.com", ignoreCase = true)) {
                                                    cloudServerDirectUrls.add(directUrl)
                                                }
                                                addCandidate(
                                                    url = directUrl,
                                                    mime = mime,
                                                    isAudio = false,
                                                    heightPx = height,
                                                    qualityLabel = label,
                                                    userAgent = mobileBrowserUa,
                                                    bitrate = bitrate
                                                )
                                                addedAny = true
                                            }
                                        }
                                        val aArr = json.optJSONArray("audioCandidates") ?: JSONArray()
                                        for (i in 0 until aArr.length()) {
                                            val c = aArr.optJSONObject(i) ?: continue
                                            val directUrl = c.optString("url").trim()
                                            val proxyPath = c.optString("proxyUrl").trim()
                                            val uaKey = c.optString("uaKey").trim().ifBlank { "vr" }
                                            val mime = c.optString("mimeType", "audio/mp4")
                                            val label = c.optString("qualityLabel", "Cloud M4A")
                                            val bitrate = c.optInt("bitrate", 128_000)
                                            val effectiveProxyUrl = when {
                                                proxyPath.startsWith("/") -> "$cloudBase$proxyPath"
                                                directUrl.startsWith("https://") && !directUrl.contains("/api/yt?action=proxy") ->
                                                    "$cloudBase/api/yt?action=proxy&url=${URLEncoder.encode(directUrl, "UTF-8")}&ua=${URLEncoder.encode(uaKey, "UTF-8")}"
                                                else -> ""
                                            }
                                            if (effectiveProxyUrl.startsWith("https://")) {
                                                addCandidate(
                                                    url = effectiveProxyUrl,
                                                    mime = mime,
                                                    isAudio = true,
                                                    qualityLabel = if (isCfBase) "$label CF Edge" else "$label Cloud",
                                                    userAgent = mobileBrowserUa,
                                                    bitrate = bitrate
                                                )
                                                addedAny = true
                                            }
                                            if (directUrl.startsWith("https://")) {
                                                if (directUrl.contains("googlevideo.com", ignoreCase = true)) {
                                                    cloudServerDirectUrls.add(directUrl)
                                                }
                                                addCandidate(
                                                    url = directUrl,
                                                    mime = mime,
                                                    isAudio = true,
                                                    qualityLabel = label,
                                                    userAgent = mobileBrowserUa,
                                                    bitrate = bitrate
                                                )
                                                addedAny = true
                                            }
                                        }
                                    }
                                    if (addedAny) cloudDone.complete(Unit)
                                } else if (isCfBase) {
                                    reportCloudflareWorkerOutcome(cloudBase, ok = false, httpCode = code, latencyMs = elapsedMs)
                                } else if (code == 451 || code == 404 || code == 410) {
                                    defaultCloudOriginCooldownUntilMs = System.currentTimeMillis() + 10 * 60 * 1000L
                                }
                            } finally {
                                if (remaining.decrementAndGet() <= 0) {
                                    cloudDone.complete(Unit)
                                }
                            }
                        }
                    }
                    cloudDone.await()
                    jobs.forEach { it.cancel() }
                }
            }
        }

        suspend fun runMirrorWave(
            pipedWave: List<String>,
            invWave: List<String>,
            includeWatchAndCobalt: Boolean,
            timeoutMs: Long = 2800L
        ): Boolean {
            val sawRateLimit = java.util.concurrent.atomic.AtomicBoolean(false)
            withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
                    if (includeWatchAndCobalt) {
                        jobs += async(Dispatchers.IO) {
                            val watchJson = fetchWatchPagePlayerResponse(videoId)
                            ingestStreamingData(watchJson?.optJSONObject("streamingData"), mobileBrowserUa)
                        }
                    }
                    pipedWave.forEach { base ->
                        jobs += async(Dispatchers.IO) {
                            val t0 = System.nanoTime()
                            val (code, body) = getTextFastWithCodeCancellable("$base/streams/$videoId")
                            val ms = (System.nanoTime() - t0) / 1_000_000L
                            if (code == 429) sawRateLimit.set(true)
                            if (code !in 200..299 || body.isNullOrBlank()) {
                                recordMirrorOutcome(base, "piped", false, ms, code, "streams_error")
                                return@async
                            }
                            val beforeTotal = videoCandidates.size + audioCandidates.size
                            val parsedOk = runCatching {
                                val json = JSONObject(body)
                                val videoStreams = json.optJSONArray("videoStreams") ?: JSONArray()
                                for (i in 0 until videoStreams.length()) {
                                    val s = videoStreams.optJSONObject(i) ?: continue
                                    val rawU = s.optString("url")
                                    val u = if (rawU.startsWith("/")) "${base.trimEnd('/')}$rawU" else rawU
                                    val mime = s.optString("mimeType", "video/mp4")
                                    val q = s.optString("quality", "")
                                    val h = Regex("(\\d+)p").find(q)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                                    val br = s.optInt("bitrate", 0)
                                    val fpsVal = s.optInt("fps", if (q.contains("60")) 60 else 30)
                                    if (!s.optBoolean("videoOnly", true)) {
                                        addCandidate(u, mime, isAudio = false, heightPx = h, qualityLabel = q, userAgent = mobileBrowserUa, bitrate = br, fps = fpsVal)
                                    }
                                }
                                val audioStreams = json.optJSONArray("audioStreams") ?: JSONArray()
                                for (i in 0 until audioStreams.length()) {
                                    val s = audioStreams.optJSONObject(i) ?: continue
                                    val rawU = s.optString("url")
                                    val u = if (rawU.startsWith("/")) "${base.trimEnd('/')}$rawU" else rawU
                                    val mime = s.optString("mimeType", "audio/mp4")
                                    val br = s.optInt("bitrate", 0)
                                    val label = if (mime.contains("mp4", true) || mime.contains("m4a", true)) "M4A" else "Audio"
                                    addCandidate(u, mime, isAudio = true, qualityLabel = label, userAgent = mobileBrowserUa, bitrate = br)
                                }
                                val hls = json.optString("hls")
                                if (hls.startsWith("https://")) {
                                    addCandidate(hls, "application/x-mpegurl", isAudio = false, heightPx = 720, qualityLabel = "HLS", userAgent = mobileBrowserUa)
                                }
                                (videoCandidates.size + audioCandidates.size) > beforeTotal
                            }.getOrDefault(false)
                            recordMirrorOutcome(base, "piped", parsedOk, ms, code, if (parsedOk) "" else "empty_streams")
                        }
                    }
                    invWave.forEach { base ->
                        jobs += async(Dispatchers.IO) {
                            val cleanBase = base.trimEnd('/')
                            val t0 = System.nanoTime()
                            val (code, body) = getTextFastWithCodeCancellable("$cleanBase/api/v1/videos/$videoId")
                            val ms = (System.nanoTime() - t0) / 1_000_000L
                            if (code == 429) sawRateLimit.set(true)
                            if (code !in 200..299 || body.isNullOrBlank()) {
                                recordMirrorOutcome(cleanBase, "invidious", false, ms, code, "videos_error")
                                return@async
                            }
                            val parsedOk = runCatching {
                                val beforeTotal = videoCandidates.size + audioCandidates.size
                                val json = JSONObject(body)
                                val formatStreams = json.optJSONArray("formatStreams") ?: JSONArray()
                                for (i in 0 until formatStreams.length()) {
                                    val s = formatStreams.optJSONObject(i) ?: continue
                                    val rawU = s.optString("url")
                                    val u = if (rawU.startsWith("/")) "$cleanBase$rawU" else rawU
                                    val q = s.optString("qualityLabel", "")
                                    val h = Regex("(\\d+)p").find(q)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                                    addCandidate(u, s.optString("type", "video/mp4"), isAudio = false, heightPx = h, qualityLabel = q, userAgent = mobileBrowserUa)
                                }
                                val adaptive = json.optJSONArray("adaptiveFormats") ?: JSONArray()
                                for (i in 0 until adaptive.length()) {
                                    val s = adaptive.optJSONObject(i) ?: continue
                                    val type = s.optString("type")
                                    val rawU = s.optString("url")
                                    val u = if (rawU.startsWith("/")) "$cleanBase$rawU" else rawU
                                    val br = s.optInt("bitrate", 0)
                                    if (type.startsWith("audio/")) {
                                        addCandidate(u, type, isAudio = true, qualityLabel = "Audio", userAgent = mobileBrowserUa, bitrate = br)
                                    }
                                }
                                (videoCandidates.size + audioCandidates.size) > beforeTotal
                            }.getOrDefault(false)
                            recordMirrorOutcome(cleanBase, "invidious", parsedOk, ms, code, if (parsedOk) "" else "empty_streams")
                            if (parsedOk) {
                                addCandidate(
                                    "$cleanBase/latest_version?id=$videoId&itag=18&local=true",
                                    "video/mp4",
                                    isAudio = false,
                                    heightPx = 360,
                                    qualityLabel = "360p Proxy",
                                    userAgent = mobileBrowserUa
                                )
                                addCandidate(
                                    "$cleanBase/latest_version?id=$videoId&itag=140&local=true",
                                    "audio/mp4",
                                    isAudio = true,
                                    qualityLabel = "M4A Proxy",
                                    userAgent = mobileBrowserUa,
                                    bitrate = 128_000
                                )
                            }
                        }
                    }
                    if (includeWatchAndCobalt) {
                        val cobaltMaxHeight = if (maxPreferredHeightPx >= 1080) 1080 else 720
                        jobs += async(Dispatchers.IO) {
                            if (!preferAudioOnly && !hasProgressiveVideo()) {
                                fetchCobaltDirectUrl(videoId, wantAudio = false, maxHeight = cobaltMaxHeight, useFastClient = true)?.let {
                                    addCandidate(it.url, it.mimeType, isAudio = false, heightPx = it.heightPx, qualityLabel = it.qualityLabel, userAgent = it.userAgent)
                                }
                            }
                        }
                        jobs += async(Dispatchers.IO) {
                            if (audioCandidates.isEmpty()) {
                                fetchCobaltDirectUrl(videoId, wantAudio = true, maxHeight = cobaltMaxHeight, useFastClient = true)?.let {
                                    addCandidate(it.url, it.mimeType, isAudio = true, qualityLabel = it.qualityLabel, userAgent = it.userAgent, bitrate = 128_000)
                                }
                            }
                        }
                    }
                    jobs.awaitAll()
                }
            }
            return sawRateLimit.get()
        }

        // 5-Layer Parallel Stream Race (t = 0ms):
        //   Layer 1: On-device InnerTube Tier 1 (ANDROID_VR, ANDROID, IOS) -> fastest direct CDN signed for device IP
        //   Layer 2: On-device InnerTube Tier 2 Unblockers (TVHTML5_SIMPLY_EMBEDDED_PLAYER, ANDROID_TESTSUITE, WEB_EMBEDDED_PLAYER, WEB_CREATOR)
        //   Layer 3: Cloudflare Edge Worker / Cloud Origin API Resolver (`/api/yt?action=streams`)
        //   Layer 4: Health-ranked Piped + Invidious Mirrors (Wave 1)
        //   Layer 5: Watch HTML + Cobalt Direct Extractor (+ Wave 2 Mirrors if all empty)
        val attemptNumber = retryAttempt + 1
        onMirrorProbeStatus?.invoke(
            MirrorProbeStatus(
                phase = if (retryAttempt > 0) MirrorProbePhase.FAILOVER else MirrorProbePhase.PROBING,
                label = if (retryAttempt > 0) {
                    "Rotating fallback mirrors (Attempt $attemptNumber/${StreamRetryPolicy.DEFAULT_MAX_AUTO_RETRIES})"
                } else if (cloudflareEnabled && cloudflareWorkerUrl.isNotBlank()) {
                    "CF Edge + 5-Layer Race"
                } else {
                    "5-Layer Fast Stream"
                },
                viaCloudflare = cloudflareEnabled && cloudflareWorkerUrl.isNotBlank(),
                attempt = attemptNumber,
                totalAttempts = StreamRetryPolicy.DEFAULT_MAX_AUTO_RETRIES,
                detail = if (retryAttempt > 0) {
                    "Rotated client & mirror pool for instant failover"
                } else {
                    "Racing direct CDN, Edge & backup mirrors"
                }
            )
        )
        val skipLocalInnerTube = !forceFresh && isDirectIpBotBlocked(nowMs)
        val effectiveInvPool = getEffectiveInvidiousPool()
        val rotatedTier1Clients = StreamRetryPolicy.rotatePool(tier1Clients, retryAttempt)
        val rotatedTier2Clients = StreamRetryPolicy.rotatePool(tier2UnblockClients, retryAttempt)
        val rankedPipedAll = rankHealthyMirrors(pipedInstances, "piped", limit = pipedInstances.size.coerceAtLeast(4))
        val rankedInvAll = rankHealthyMirrors(effectiveInvPool, "invidious", limit = effectiveInvPool.size.coerceAtLeast(4))
        val pipedWave1 = StreamRetryPolicy.rotatePool(rankedPipedAll, retryAttempt * 2).take(4)
        val invWave1 = StreamRetryPolicy.rotatePool(rankedInvAll, retryAttempt * 2).take(4)
        val raceTimeoutMs = if (fastStartup) 2600L else 4200L
        withTimeoutOrNull(raceTimeoutMs) {
            coroutineScope {
                val readySignal = CompletableDeferred<Unit>()
                val totalBranches =
                    (if (skipLocalInnerTube) 0 else rotatedTier1Clients.size + rotatedTier2Clients.size) + 2
                val finishedBranches = AtomicInteger(0)
                val softReadyTriggered = java.util.concurrent.atomic.AtomicBoolean(false)
                val hlsFallbackTriggered = java.util.concurrent.atomic.AtomicBoolean(false)

                fun checkReady(fromFastDirectLayer: Boolean) {
                    val hasDeviceBest = if (preferAudioOnly) hasDeviceLocalM4aAudio() else hasDeviceLocalProgressiveVideo()
                    val playableVideoCount = synchronized(videoCandidates) {
                        videoCandidates.count {
                            !DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType) &&
                                it.url !in cloudServerDirectUrls
                        }
                    }
                    val hasAnyGood = if (preferAudioOnly) {
                        hasM4aAudio() || audioCandidates.isNotEmpty()
                    } else {
                        playableVideoCount > 0
                    }
                    val hasAnyVideoAtAll = synchronized(videoCandidates) { videoCandidates.isNotEmpty() }
                    if (!fastStartup) {
                        // Even on deep retry, NEVER stall 5.5s for dead mirrors once we have >=2 strong playable candidates!
                        if ((hasDeviceBest || playableVideoCount >= 2) && softReadyTriggered.compareAndSet(false, true)) {
                            launch {
                                kotlinx.coroutines.delay(450L)
                                readySignal.complete(Unit)
                            }
                        }
                        return
                    }
                    // Device-local direct stream won (or device InnerTube skipped and Cloud/Mirror won) -> return INSTANTLY!
                    if ((hasDeviceBest && fromFastDirectLayer) || (skipLocalInnerTube && hasAnyGood)) {
                        readySignal.complete(Unit)
                        return
                    }
                    // Cloud Edge / Mirror won -> give device-local 90ms grace to finish, then return immediately!
                    if (hasAnyGood && softReadyTriggered.compareAndSet(false, true)) {
                        launch {
                            kotlinx.coroutines.delay(90L)
                            readySignal.complete(Unit)
                        }
                    } else if (!preferAudioOnly && hasAnyVideoAtAll && hlsFallbackTriggered.compareAndSet(false, true)) {
                        // HLS manifest arrived -> short 260ms grace so progressive MP4 Tier 2 unblockers can win first!
                        launch {
                            kotlinx.coroutines.delay(260L)
                            readySignal.complete(Unit)
                        }
                    }
                }

                val branchJobs = mutableListOf<kotlinx.coroutines.Job>()

                // Background non-blocking refresh of live Invidious registry if stale
                launch(Dispatchers.IO) { refreshDynamicInvidiousInstancesIfStale() }

                if (!skipLocalInnerTube) {
                    // Layer 1: Tier 1 Native InnerTube (rotated per retryAttempt for resilient failover)
                    rotatedTier1Clients.forEach { spec ->
                        branchJobs += launch(Dispatchers.IO) {
                            try {
                                val json = postInnerTubePlayerCancellable(
                                    videoId = videoId,
                                    clientName = spec.clientName,
                                    clientVersion = spec.clientVersion,
                                    userAgent = spec.userAgent,
                                    clientId = spec.clientId,
                                    extraClientFields = spec.extraClientFields,
                                    visitorData = "",
                                    useFastClient = true
                                )
                                val pStatus = json?.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                                if (pStatus.equals("LOGIN_REQUIRED", ignoreCase = true)) {
                                    botBlockedHits.incrementAndGet()
                                }
                                ingestStreamingData(json?.optJSONObject("streamingData"), spec.userAgent, isDeviceLocal = true)
                                checkReady(fromFastDirectLayer = true)
                            } finally {
                                if (finishedBranches.incrementAndGet() >= totalBranches) {
                                    readySignal.complete(Unit)
                                }
                            }
                        }
                    }

                    // Layer 2: Tier 2 Backup InnerTube clients (rotated per retryAttempt)
                    rotatedTier2Clients.forEach { spec ->
                        branchJobs += launch(Dispatchers.IO) {
                            try {
                                val json = postInnerTubePlayerCancellable(
                                    videoId = videoId,
                                    clientName = spec.clientName,
                                    clientVersion = spec.clientVersion,
                                    userAgent = spec.userAgent,
                                    clientId = spec.clientId,
                                    extraClientFields = spec.extraClientFields,
                                    visitorData = if (spec.clientName.startsWith("WEB") || spec.clientName == "MWEB") visitorData else "",
                                    useFastClient = true
                                )
                                val pStatus = json?.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                                if (pStatus.equals("LOGIN_REQUIRED", ignoreCase = true)) {
                                    botBlockedHits.incrementAndGet()
                                }
                                ingestStreamingData(json?.optJSONObject("streamingData"), spec.userAgent, isDeviceLocal = true)
                                checkReady(fromFastDirectLayer = true)
                            } finally {
                                if (finishedBranches.incrementAndGet() >= totalBranches) {
                                    readySignal.complete(Unit)
                                }
                            }
                        }
                    }
                }

                // Layer 3: Cloudflare Edge Worker / Cloud Origin Stream Resolver (always runs off-device!)
                branchJobs += launch(Dispatchers.IO) {
                    try {
                        fetchCloudUnblockerIntoCandidates()
                        checkReady(fromFastDirectLayer = false)
                    } finally {
                        if (finishedBranches.incrementAndGet() >= totalBranches) {
                            readySignal.complete(Unit)
                        }
                    }
                }

                // Layer 4 & Layer 5: Piped + Invidious + Watch HTML + Cobalt in parallel
                branchJobs += launch(Dispatchers.IO) {
                    try {
                        runMirrorWave(
                            pipedWave1,
                            invWave1,
                            includeWatchAndCobalt = !fastStartup || skipLocalInnerTube || retryAttempt > 0,
                            timeoutMs = if (skipLocalInnerTube) 3200L else if (fastStartup) 2200L else 3600L
                        )
                        checkReady(fromFastDirectLayer = false)
                    } finally {
                        if (finishedBranches.incrementAndGet() >= totalBranches) {
                            readySignal.complete(Unit)
                        }
                    }
                }

                readySignal.await()
                if (fastStartup) {
                    branchJobs.forEach { it.cancel() }
                }
            }
        }

        val detectedBotBlock = botBlockedHits.get() >= 5 || cloudReportedBotBlocked.get()

        // Emergency Backup Wave 2: always run if ALL parallel layers returned zero playable streams
        // (including when YouTube bot-blocked primary InnerTube clients!)
        val stillEmpty = if (preferAudioOnly) audioCandidates.isEmpty() else videoCandidates.isEmpty()
        if (stillEmpty) {
            onMirrorProbeStatus?.invoke(
                MirrorProbeStatus(
                    phase = MirrorProbePhase.FAILOVER,
                    label = "Checking backup Piped & Invidious mirrors…",
                    viaCloudflare = cloudflareEnabled && cloudflareWorkerUrl.isNotBlank(),
                    detail = "Running deep failover wave"
                )
            )
            refreshDynamicInvidiousInstancesIfStale()
            val tried = (pipedWave1 + invWave1).toSet()
            val pipedWave2 = rankHealthyMirrors(pipedInstances, "piped", limit = 4, exclude = tried)
            val invWave2 = rankHealthyMirrors(getEffectiveInvidiousPool(), "invidious", limit = 4, exclude = tried)
            if (pipedWave2.isNotEmpty() || invWave2.isNotEmpty() || (fastStartup && !skipLocalInnerTube && retryAttempt == 0)) {
                runMirrorWave(
                    pipedWave2,
                    invWave2,
                    includeWatchAndCobalt = true,
                    timeoutMs = 2200L
                )
            }
        }

        // Safe zero-eval signatureCipher recovery if progressive/audio formats are still missing
        val hasDirectProgressive = synchronized(videoCandidates) {
            videoCandidates.any { !DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType) }
        }
        val hasAnyVideoReady = synchronized(videoCandidates) { videoCandidates.isNotEmpty() }
        val needsAudioStill = synchronized(audioCandidates) { audioCandidates.isEmpty() }
        if (
            cipheredFormats.isNotEmpty() &&
            (!hasDirectProgressive || needsAudioStill) &&
            !(fastStartup && hasAnyVideoReady && !preferAudioOnly)
        ) {
            val ops = withTimeoutOrNull(if (fastStartup) 2400L else 4000L) {
                withContext(Dispatchers.IO) { YouTubeCipherSolver.fetchActiveSigOps(videoId) }
            }.orEmpty()
            if (ops.isNotEmpty()) {
                val entries = synchronized(cipheredFormats) { cipheredFormats.toList() }
                for (cf in entries) {
                    val solvedUrl = YouTubeCipherSolver.decipherFormatUrl(cf.rawCipher, ops) ?: continue
                    cipherSolvedCount.incrementAndGet()
                    val mLow = cf.mimeType.lowercase()
                    if (mLow.startsWith("video/")) {
                        if (!cf.isAdaptive) {
                            if (cf.isDeviceLocal) deviceLocalDirectUrls.add(solvedUrl)
                            addCandidate(
                                solvedUrl,
                                cf.mimeType,
                                isAudio = false,
                                heightPx = cf.heightPx,
                                qualityLabel = cf.qualityLabel,
                                userAgent = cf.userAgent,
                                bitrate = cf.bitrate,
                                fps = cf.fps
                            )
                        } else if (cf.heightPx >= 360 && adaptiveVideoSeen.add(solvedUrl)) {
                            adaptiveVideoCandidates.add(
                                StreamCandidate(
                                    url = solvedUrl,
                                    mimeType = cf.mimeType.substringBefore(';').trim().lowercase(),
                                    isAudioOnly = false,
                                    heightPx = cf.heightPx,
                                    qualityLabel = cf.qualityLabel,
                                    userAgent = cf.userAgent,
                                    bitrate = cf.bitrate,
                                    fps = cf.fps
                                )
                            )
                        }
                    } else if (mLow.startsWith("audio/")) {
                        if (cf.isDeviceLocal) deviceLocalDirectUrls.add(solvedUrl)
                        addCandidate(
                            solvedUrl,
                            cf.mimeType,
                            isAudio = true,
                            qualityLabel = cf.qualityLabel,
                            userAgent = cf.userAgent,
                            bitrate = cf.bitrate
                        )
                    }
                }
            }
        }

        val activeCfUrl = getActiveCloudflareWorkerUrl()

        val initialAudioRaw = DownloadFormatResolver.rankAudioCandidates(
            synchronized(audioCandidates) { audioCandidates.toList() }
        )
        // Always append a Cloudflare Edge / Cloud Proxy audio failover candidate behind direct googlevideo URLs
        val initialAudio = buildList {
            addAll(initialAudioRaw)
            val bestDirectAudio = initialAudioRaw.firstOrNull {
                it.url.contains("googlevideo.com", ignoreCase = true) && !it.url.contains("/api/yt?action=proxy")
            }
            val alreadyHasProxy = initialAudioRaw.any { it.url.contains("/api/yt?action=proxy") }
            if (bestDirectAudio != null && !alreadyHasProxy) {
                val proxyBase = getEffectiveCloudApiBase()
                val encodedUrl = URLEncoder.encode(bestDirectAudio.url, "UTF-8")
                val uaKey = inferShortUaKey(bestDirectAudio.userAgent)
                add(
                    StreamCandidate(
                        url = "$proxyBase/api/yt?action=proxy&ua=$uaKey&url=$encodedUrl",
                        mimeType = bestDirectAudio.mimeType.ifBlank { "audio/mp4" },
                        isAudioOnly = true,
                        heightPx = 0,
                        qualityLabel = if (activeCfUrl.isNotBlank()) "CF Edge M4A" else "Edge M4A Proxy",
                        userAgent = mobileBrowserUa,
                        bitrate = bestDirectAudio.bitrate
                    )
                )
            }
        }

        // Priority ranking for instant startup & zero 403 cascades:
        //   0: Device-local direct MP4 (signed for device IP -> 0-hop full CDN speed, no 4.5MB limit!)
        //   1: Cloudflare Worker Edge Proxy (fast Cloudflare CDN pipe, server-IP matched, unlimited!)
        //   2: Device-local non-HLS, Cloud Origin Proxy (server-IP matched), or Piped/Invidious non-googlevideo MP4
        //   3: Device-local HLS (.m3u8) / Invidious local proxy
        //   4: Remote HLS (.m3u8)
        //   5: Server-IP-bound raw googlevideo.com URLs (almost always HTTP 403 directly on client — last resort only!)
        val initialVideoRaw = synchronized(videoCandidates) { videoCandidates.toList() }.sortedWith(
            compareBy<StreamCandidate>(
                { cand ->
                    val m = cand.mimeType.lowercase()
                    val isHls = m.contains("mpegurl") || cand.url.contains(".m3u8", ignoreCase = true)
                    val isProxy = cand.url.contains("/api/yt?action=proxy", ignoreCase = true)
                    val isCfProxy = isProxy && (
                        (activeCfUrl.isNotBlank() && cand.url.startsWith(activeCfUrl, ignoreCase = true)) ||
                            cand.url.contains("workers.dev", ignoreCase = true)
                        )
                    val isDeviceLocal = cand.url in deviceLocalDirectUrls
                    val isServerIpBoundDirect = cand.url in cloudServerDirectUrls ||
                        (!isDeviceLocal && !isProxy && cand.url.contains("googlevideo.com", ignoreCase = true))
                    when {
                        isDeviceLocal && !isHls && m.contains("video/mp4") -> 0
                        isCfProxy && !isHls -> 1
                        isDeviceLocal && !isHls -> 1
                        isProxy && !isHls -> 2
                        !isHls && !isServerIpBoundDirect && !cand.url.contains("local=true") -> 2
                        isDeviceLocal && isHls -> 3
                        !isHls && !isServerIpBoundDirect -> 3
                        isHls && !isServerIpBoundDirect -> 4
                        else -> 5
                    }
                },
                { cand -> if (cand.url.contains("local=true")) 1 else 0 },
                { cand ->
                    scoreVideoCandidateForSmoothing(
                        cand = cand,
                        maxPreferredHeightPx = maxPreferredHeightPx,
                        preferSmooth1080p = preferSmooth1080p
                    )
                }
            ).thenByDescending { it.fps }.thenByDescending { it.heightPx }
        )
        // Always keep Cloudflare Edge / Cloud Origin proxy video failover behind direct googlevideo URLs
        val initialVideo = buildList {
            addAll(initialVideoRaw)
            val bestDirectVideo = initialVideoRaw.firstOrNull {
                it.url.contains("googlevideo.com", ignoreCase = true) && !it.url.contains("/api/yt?action=proxy")
            }
            val alreadyHasVideoProxy = initialVideoRaw.any { it.url.contains("/api/yt?action=proxy") }
            if (bestDirectVideo != null && !alreadyHasVideoProxy) {
                val proxyBase = getEffectiveCloudApiBase()
                val encodedUrl = URLEncoder.encode(bestDirectVideo.url, "UTF-8")
                val uaKey = inferShortUaKey(bestDirectVideo.userAgent)
                add(
                    StreamCandidate(
                        url = "$proxyBase/api/yt?action=proxy&ua=$uaKey&url=$encodedUrl",
                        mimeType = bestDirectVideo.mimeType.ifBlank { "video/mp4" },
                        isAudioOnly = false,
                        heightPx = bestDirectVideo.heightPx,
                        qualityLabel = if (activeCfUrl.isNotBlank()) "${bestDirectVideo.qualityLabel} CF Edge" else "${bestDirectVideo.qualityLabel} Proxy",
                        userAgent = mobileBrowserUa,
                        bitrate = bestDirectVideo.bitrate
                    )
                )
            }
        }

        // Phase 4: Skip slow Range probes during interactive fastStartup; cap deep-retry probe at 2.4s max!
        val (sortedVideo, sortedAudio) = if (fastStartup) {
            initialVideo to initialAudio
        } else {
            withTimeoutOrNull(2400L) {
                coroutineScope {
                    val probedVideoDeferred = async(Dispatchers.IO) {
                        if (preferAudioOnly) initialVideo else rankByPlayabilityProbe(initialVideo, maxToProbe = 3)
                    }
                    val probedAudioDeferred = async(Dispatchers.IO) {
                        rankByPlayabilityProbe(initialAudio, maxToProbe = 3)
                    }
                    probedVideoDeferred.await() to probedAudioDeferred.await()
                }
            } ?: (initialVideo to initialAudio)
        }

        val hadDeviceLocalStream = deviceLocalDirectUrls.isNotEmpty()
        val isBotBlockedResult = (detectedBotBlock || skipLocalInnerTube) && sortedVideo.isEmpty() && sortedAudio.isEmpty()
        if (detectedBotBlock && !hadDeviceLocalStream && sortedVideo.isEmpty() && sortedAudio.isEmpty()) {
            markDirectIpBotBlocked(30_000L)
        } else if (hadDeviceLocalStream) {
            resetDirectIpBotBlock()
        }
        val sortedAdaptiveVideo = synchronized(adaptiveVideoCandidates) {
            adaptiveVideoCandidates.sortedWith(
                compareBy<StreamCandidate> { if (it.mimeType.contains("mp4")) 0 else 1 }
                    .thenByDescending { it.heightPx }
                    .thenByDescending { it.bitrate }
            ).take(8)
        }
        val dashUrlOut = dashManifestRef.get().takeIf { it.startsWith("https://") }
        val isLiveResult = sortedVideo.any { DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType) } &&
            sortedVideo.none { !DownloadFormatResolver.isHlsCandidate(it.url, it.mimeType) }
        val result = StreamUrlsResult(
            streamUrl = sortedVideo.firstOrNull()?.url,
            audioUrl = sortedAudio.firstOrNull()?.url,
            videoCandidates = sortedVideo,
            audioCandidates = sortedAudio,
            adaptiveVideoCandidates = sortedAdaptiveVideo,
            dashManifestUrl = dashUrlOut,
            requiresCipherCount = requiresCipherCount.get(),
            cipherSolvedCount = cipherSolvedCount.get(),
            isLive = isLiveResult,
            botBlocked = isBotBlockedResult
        )
        if (sortedAudio.isNotEmpty() || sortedVideo.isNotEmpty()) {
            streamCache[videoId] = CachedStreamEntry(System.currentTimeMillis(), result)
        }
        myInFlight?.complete(result)
        result
        } finally {
            if (myInFlight != null) {
                if (!myInFlight.isCompleted) {
                    myInFlight.complete(StreamUrlsResult(null, null))
                }
                inFlightStreamFetches.remove(inFlightKey, myInFlight)
            }
        }
    }

    private suspend fun rankByPlayabilityProbe(
        candidates: List<StreamCandidate>,
        maxToProbe: Int
    ): List<StreamCandidate> {
        if (candidates.size <= 1) return candidates
        val head = candidates.take(maxToProbe)
        val tail = candidates.drop(maxToProbe)
        val probeResults = coroutineScope {
            head.map { cand ->
                async(Dispatchers.IO) {
                    cand to probeStreamPlayable(cand)
                }
            }.awaitAll()
        }
        val playable = probeResults.filter { it.second }.map { it.first }
        val rejected = probeResults.filterNot { it.second }.map { it.first }
        // Only put verified playable first; keep rejected at the very end as last-resort fallback
        return playable + tail + rejected
    }

    private fun probeStreamPlayable(candidate: StreamCandidate): Boolean {
        if (candidate.mimeType.contains("mpegurl", ignoreCase = true)) {
            return runCatching {
                val req = Request.Builder()
                    .url(candidate.url)
                    .header("User-Agent", candidate.userAgent)
                    .header("Accept", "*/*")
                    .build()
                fastMirrorClient.newCall(req).execute().use { it.code in 200..399 }
            }.getOrDefault(false)
        }
        return runCatching {
            val req = Request.Builder()
                .url(candidate.url)
                .header("User-Agent", candidate.userAgent)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-1")
                .build()
            fastMirrorClient.newCall(req).execute().use { res ->
                if (res.code !in 200..399) return@use false
                val ct = res.header("Content-Type")?.lowercase().orEmpty()
                !ct.startsWith("text/html") && !ct.startsWith("application/json")
            }
        }.getOrDefault(false)
    }

    private fun getVisitorDataFast(): String {
        val now = System.currentTimeMillis()
        val existing = cachedVisitorData
        if (existing.isNotBlank() && now - visitorDataFetchedAtMs < 10 * 60 * 1000L) {
            return existing
        }
        val fetched = runCatching {
            val payload = JSONObject().put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20250601.00.00")
                        put("hl", "en")
                        put("gl", "US")
                    }
                )
            )
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
                .header("Accept", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
                .build()
            fastMirrorClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use ""
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) "" else JSONObject(body).optJSONObject("responseContext")?.optString("visitorData").orEmpty()
            }
        }.getOrDefault("")
        if (fetched.isNotBlank()) {
            cachedVisitorData = fetched
            visitorDataFetchedAtMs = now
        }
        return cachedVisitorData
    }

    private fun fetchWatchPagePlayerResponse(videoId: String): JSONObject? {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId&hl=en&bpctr=9999999999&has_verified=1")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
                .build()
            val html = fastMirrorClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            } ?: return@runCatching null
            val markers = listOf("ytInitialPlayerResponse = ", "var ytInitialPlayerResponse = ")
            for (marker in markers) {
                val startIdx = html.indexOf(marker)
                if (startIdx < 0) continue
                val jsonStart = html.indexOf('{', startIdx + marker.length)
                if (jsonStart < 0) continue
                var depth = 0
                var inStr = false
                var esc = false
                for (i in jsonStart until html.length) {
                    val ch = html[i]
                    if (inStr) {
                        if (esc) esc = false
                        else if (ch == '\\') esc = true
                        else if (ch == '"') inStr = false
                    } else {
                        when (ch) {
                            '"' -> inStr = true
                            '{' -> depth++
                            '}' -> {
                                depth--
                                if (depth == 0) {
                                    return@runCatching JSONObject(html.substring(jsonStart, i + 1))
                                }
                            }
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private suspend fun fetchCobaltDirectUrl(
        videoId: String,
        wantAudio: Boolean,
        maxHeight: Int,
        useFastClient: Boolean = false
    ): StreamCandidate? = coroutineScope {
        val cobaltEndpoints = listOf(
            "https://cobalt-api.kwiatekmiki.com/",
            "https://cobalt.canine.tools/",
            "https://api.cobalt.tools/",
            "https://co.wuk.sh/"
        )
        val browserUa = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        val client = if (useFastClient) fastMirrorClient else httpClient
        val jobs = cobaltEndpoints.map { endpoint ->
            async(Dispatchers.IO) {
                runCatching {
                    val payload = JSONObject().apply {
                        put("url", "https://www.youtube.com/watch?v=$videoId")
                        put("downloadMode", if (wantAudio) "audio" else "auto")
                        put("audioFormat", "mp3")
                        put("videoQuality", maxHeight.toString())
                        put("filenameStyle", "basic")
                    }
                    val req = Request.Builder()
                        .url(endpoint)
                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("Accept", "application/json")
                        .header("User-Agent", browserUa)
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use null
                        val body = res.body?.string().orEmpty()
                        if (body.isBlank()) return@use null
                        val json = JSONObject(body)
                        val directUrl = json.optString("url")
                        if (directUrl.startsWith("https://")) {
                            StreamCandidate(
                                url = directUrl,
                                mimeType = if (wantAudio) "audio/mpeg" else "video/mp4",
                                isAudioOnly = wantAudio,
                                heightPx = if (wantAudio) 0 else maxHeight,
                                qualityLabel = if (wantAudio) "MP3" else "${maxHeight}p",
                                userAgent = browserUa
                            )
                        } else null
                    }
                }.getOrNull()
            }
        }
        jobs.awaitAll().firstOrNull { it != null }
    }

    suspend fun fetchVideoCaptions(videoId: String): List<TimedCaptionCue> = withContext(Dispatchers.IO) {
        if (!UrlSecurity.isValidYouTubeId(videoId)) return@withContext emptyList()

        // 1. Try YouTube InnerTube captionTracks (returns manual + auto-generated json3 timed captions)
        val playerJson = postInnerTubePlayer(
            videoId = videoId,
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            userAgent = DEFAULT_STREAM_UA
        ) ?: postInnerTubePlayer(
            videoId = videoId,
            clientName = "IOS",
            clientVersion = "20.11.6",
            userAgent = IOS_2011_UA
        )

        val tracks = playerJson
            ?.optJSONObject("captions")
            ?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks")

        if (tracks != null && tracks.length() > 0) {
            val chosenTrack = selectBestCaptionTrack(tracks)
            val baseUrl = chosenTrack?.optString("baseUrl").orEmpty()
            if (baseUrl.startsWith("https://")) {
                val json3Url = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=json3"
                val json3Body = getText(json3Url)
                if (!json3Body.isNullOrBlank()) {
                    val cues = parseYouTubeJson3Captions(json3Body)
                    if (cues.isNotEmpty()) return@withContext mergeCaptionCues(cues)
                }
                val xmlBody = getText(baseUrl)
                if (!xmlBody.isNullOrBlank()) {
                    val cues = parseYouTubeXmlCaptions(xmlBody)
                    if (cues.isNotEmpty()) return@withContext mergeCaptionCues(cues)
                }
            }
        }

        // 2. Fallback to Piped subtitles (WebVTT)
        for (base in pipedInstances.take(3)) {
            val body = getText("$base/streams/$videoId") ?: continue
            val vttUrl = runCatching {
                val subs = JSONObject(body).optJSONArray("subtitles") ?: return@runCatching null
                var preferred: String? = null
                var firstUrl: String? = null
                for (i in 0 until subs.length()) {
                    val sub = subs.optJSONObject(i) ?: continue
                    val u = sub.optString("url").takeIf { it.startsWith("https://") } ?: continue
                    if (firstUrl == null) firstUrl = u
                    val code = sub.optString("code").lowercase()
                    if (code.startsWith("en") || code.startsWith("hi") || code.startsWith("bn")) {
                        preferred = u
                        break
                    }
                }
                preferred ?: firstUrl
            }.getOrNull() ?: continue

            val vttBody = getText(vttUrl)
            if (!vttBody.isNullOrBlank()) {
                val cues = parseWebVttCaptions(vttBody)
                if (cues.isNotEmpty()) return@withContext mergeCaptionCues(cues)
            }
        }

        emptyList()
    }

    suspend fun downloadMedia(
        context: Context,
        item: MediaItem,
        format: String,
        destination: DownloadDestination,
        quality: DownloadQuality = DownloadQuality.HD_720,
        preResolvedCandidates: List<StreamCandidate> = emptyList(),
        onProgress: (Int) -> Unit = {},
        onMirrorProbeStatus: ((MirrorProbeStatus) -> Unit)? = null,
        control: DownloadControlSignal? = null,
        resumeFromFilePath: String = "",
        resumeUrl: String = "",
        resumeUserAgent: String = "",
        resumeContentType: String = "",
        resumeTotalBytes: Long = 0L,
        onByteProgress: ((Long, Long, Int) -> Unit)? = null,
        onPartialFileReady: ((String) -> Unit)? = null
    ): DownloadResult = withContext(Dispatchers.IO) {
        val wantAudio = format.equals("mp3", ignoreCase = true)
        var lastError = "Could not download ${format.uppercase()} stream."
        val offlineDir = File(context.filesDir, "offline_media").apply { mkdirs() }
        val existingPart = resumeFromFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
        val canReusePart = existingPart != null && existingPart.exists() && existingPart.length() > 0L
        val tempFile = if (canReusePart) {
            existingPart!!
        } else {
            File(offlineDir, ".part_${item.id}_${format.lowercase()}_${System.currentTimeMillis()}.part")
        }
        onPartialFileReady?.invoke(tempFile.absolutePath)

        fun makePausedResult(
            attempt: ChunkDownloadOutcome,
            url: String,
            ua: String
        ): DownloadResult {
            val bytes = tempFile.length().coerceAtLeast(attempt.bytesWritten)
            val total = attempt.totalBytes.coerceAtLeast(resumeTotalBytes)
            val pct = if (total > 0L) ((bytes * 100L) / total).toInt().coerceIn(0, 99) else 0
            return DownloadResult(
                ok = false,
                message = "Paused at $pct% (${formatSize(bytes)}${if (total > 0L) " / ${formatSize(total)}" else ""})",
                paused = true,
                partialFilePath = tempFile.absolutePath,
                downloadedBytes = bytes,
                totalBytes = total,
                resumableUrl = url,
                resumableUserAgent = ua,
                resumableContentType = attempt.contentType.ifBlank { resumeContentType }
            )
        }

        if (control?.isCancelled() == true) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
        }

        // 0. True HTTP Range Resume directly from existing .part file when resuming a paused task
        if (canReusePart && resumeUrl.startsWith("https://")) {
            val urlCheck = UrlSecurity.validateStrictHttpsUrl(resumeUrl)
            val validResumeUrl = urlCheck.normalizedUrl
            if (urlCheck.valid && validResumeUrl != null) {
                val resumeUa = resumeUserAgent.ifBlank { DEFAULT_STREAM_UA }
                val resumeAttempt = downloadProgressiveSequentialRange(
                    url = validResumeUrl,
                    userAgent = resumeUa,
                    outFile = tempFile,
                    onProgress = onProgress,
                    onByteProgress = onByteProgress,
                    control = control,
                    existingOffset = tempFile.length(),
                    knownTotalBytes = resumeTotalBytes,
                    knownContentType = resumeContentType,
                    wantAudio = wantAudio,
                    candidateMime = resumeContentType,
                    mediaId = item.id,
                    context = context
                )
                if (resumeAttempt.cancelled) {
                    if (tempFile.exists()) tempFile.delete()
                    return@withContext DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
                }
                if (resumeAttempt.paused) {
                    return@withContext makePausedResult(resumeAttempt, validResumeUrl, resumeUa)
                }
                if (resumeAttempt.ok && resumeAttempt.bytesWritten >= 2048L) {
                    val resolved = DownloadFormatResolver.resolveFinalFormat(
                        wantAudio = wantAudio,
                        candidateMime = resumeContentType,
                        responseContentType = resumeAttempt.contentType.ifBlank { resumeContentType },
                        headerBytes = resumeAttempt.headerSample,
                        headerLength = resumeAttempt.headerSampleLen,
                        fallbackQualityLabel = if (wantAudio) "Audio" else quality.label
                    )
                    return@withContext finalizeDownloadedMedia(
                        context = context,
                        item = item,
                        tempFile = tempFile,
                        offlineDir = offlineDir,
                        totalBytes = resumeAttempt.bytesWritten,
                        wantAudio = resolved.isAudio,
                        resolvedMime = resolved.mimeType,
                        resolvedExt = resolved.extension,
                        qualityTag = resolved.qualityLabel,
                        destination = destination
                    )
                }
                // Resume URL expired (e.g., 403/410) — fall through to fresh stream resolution cleanly
                if (tempFile.exists()) tempFile.delete()
            }
        }

        // Pre-probe mirror reliability BEFORE attempting download
        probeMirrorsIfStale(force = false)

        suspend fun buildDownloadPlan(forceFresh: Boolean): Triple<StreamUrlsResult, MutableList<StreamCandidate>, MutableList<StreamCandidate>> {
            val streams = fetchDirectStreams(
                videoId = item.id,
                fastStartup = false,
                preferAudioOnly = wantAudio,
                forceFresh = forceFresh,
                forDownload = true,
                onMirrorProbeStatus = onMirrorProbeStatus
            )
            val plan = DownloadFormatResolver.selectCandidatesForFormat(
                wantAudio = wantAudio,
                preResolved = if (forceFresh) emptyList() else preResolvedCandidates,
                audioPool = streams.audioCandidates,
                videoPool = streams.videoCandidates,
                maxHeight = quality.maxHeight,
                allowMuxedFallback = false
            )
            val progressive = plan.progressive.toMutableList()
            val hls = plan.hls.toMutableList()
            val seenUrls = progressive.mapTo(LinkedHashSet()) { it.url }.apply {
                hls.forEach { add(it.url) }
            }
            if (progressive.size < 3) {
                fetchCobaltDirectUrl(item.id, wantAudio, quality.maxHeight)?.let { cobaltCand ->
                    val matchesFormat = if (wantAudio) {
                        DownloadFormatResolver.isAudioCandidate(cobaltCand)
                    } else {
                        DownloadFormatResolver.isVideoCandidate(cobaltCand)
                    }
                    if (matchesFormat && cobaltCand.url.startsWith("https://") && seenUrls.add(cobaltCand.url)) {
                        progressive.add(cobaltCand)
                    }
                }
            }
            return Triple(streams, progressive, hls)
        }

        suspend fun tryProgressiveCandidates(
            candidates: List<StreamCandidate>,
            allowMuxedAudioFallback: Boolean
        ): DownloadResult? {
            if (candidates.isEmpty()) return null
            if (control?.isCancelled() == true) {
                if (tempFile.exists()) tempFile.delete()
                return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
            }
            if (control?.isPaused() == true) {
                return DownloadResult(ok = false, message = "Download paused.", paused = true)
            }
            // Fast HEAD pre-probe before transferring bytes; prioritize verified healthy mirrors and skip 429 hosts
            val prioritized = mutableListOf<StreamCandidate>()
            val fallbackUnprobed = mutableListOf<StreamCandidate>()
            val probePool = candidates.take(4)
            for ((idx, cand) in probePool.withIndex()) {
                if (control?.isStopped() == true) break
                val targetCand = if (getActiveCloudflareWorkerUrl().isNotBlank()) {
                    wrapWithCloudflareProxyIfEnabled(cand)
                } else {
                    cand
                }
                val (healthy, code) = probeCandidateWithHead(
                    candidate = targetCand,
                    attempt = idx + 1,
                    totalAttempts = probePool.size,
                    onStatus = onMirrorProbeStatus
                )
                if (healthy) {
                    prioritized.add(targetCand)
                    if (targetCand.url != cand.url) prioritized.add(cand)
                    break
                } else if (code != 429) {
                    fallbackUnprobed.add(cand)
                }
            }
            if (control?.isCancelled() == true) {
                if (tempFile.exists()) tempFile.delete()
                return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
            }
            if (control?.isPaused() == true) {
                return DownloadResult(ok = false, message = "Download paused.", paused = true)
            }
            val ordered = (prioritized + fallbackUnprobed + candidates.drop(probePool.size))
                .distinctBy { it.url }

            for (candidate in ordered) {
                if (control?.isCancelled() == true) {
                    if (tempFile.exists()) tempFile.delete()
                    return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
                }
                if (control?.isPaused() == true) {
                    return DownloadResult(ok = false, message = "Download paused.", paused = true)
                }
                val urlCheck = UrlSecurity.validateStrictHttpsUrl(candidate.url)
                if (!urlCheck.valid) continue
                val normalizedUrl = urlCheck.normalizedUrl ?: continue

                val uaAttempts = listOf(
                    candidate.userAgent,
                    DEFAULT_STREAM_UA,
                    ANDROID_2010_UA,
                    IOS_2011_UA
                ).distinct()

                for (ua in uaAttempts) {
                    if (control?.isCancelled() == true) {
                        if (tempFile.exists()) tempFile.delete()
                        return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
                    }
                    if (control?.isPaused() == true) {
                        return DownloadResult(ok = false, message = "Download paused.", paused = true)
                    }
                    if (tempFile.exists()) tempFile.delete()
                    val t0 = System.nanoTime()
                    var attempt = if (control != null) {
                        downloadProgressiveSequentialRange(
                            url = normalizedUrl,
                            userAgent = ua,
                            outFile = tempFile,
                            onProgress = onProgress,
                            onByteProgress = onByteProgress,
                            control = control,
                            existingOffset = 0L,
                            knownTotalBytes = 0L,
                            knownContentType = candidate.mimeType,
                            wantAudio = wantAudio,
                            candidateMime = candidate.mimeType,
                            mediaId = item.id,
                            context = context
                        )
                    } else {
                        downloadProgressiveWithRangeChunking(
                            url = normalizedUrl,
                            userAgent = ua,
                            outFile = tempFile,
                            onProgress = onProgress,
                            wantAudio = wantAudio,
                            candidateMime = candidate.mimeType,
                            mediaId = item.id,
                            context = context
                        )
                    }
                    if (attempt.cancelled) {
                        if (tempFile.exists()) tempFile.delete()
                        return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
                    }
                    if (attempt.paused) {
                        return makePausedResult(attempt, normalizedUrl, ua)
                    }
                    // If Range chunking returned HTTP 403, try clean single-GET without Range header before switching UA
                    if (!attempt.ok && attempt.httpCode == 403) {
                        if (tempFile.exists()) tempFile.delete()
                        val singleGetAttempt = downloadSingleGetFallback(
                            url = normalizedUrl,
                            userAgent = ua,
                            outFile = tempFile,
                            onProgress = onProgress,
                            wantAudio = wantAudio,
                            candidateMime = candidate.mimeType,
                            mediaId = item.id,
                            control = control,
                            onByteProgress = onByteProgress
                        )
                        if (singleGetAttempt.cancelled) {
                            if (tempFile.exists()) tempFile.delete()
                            return DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
                        }
                        if (singleGetAttempt.paused) {
                            return makePausedResult(singleGetAttempt, normalizedUrl, ua)
                        }
                        if (singleGetAttempt.ok) {
                            attempt = singleGetAttempt
                        }
                    }
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                    if (attempt.ok && attempt.bytesWritten >= 2048L) {
                        recordStreamUrlOutcome(normalizedUrl, ok = true, httpCode = 200, latencyMs = elapsedMs)
                        val resolved = DownloadFormatResolver.resolveFinalFormat(
                            wantAudio = wantAudio,
                            candidateMime = candidate.mimeType,
                            responseContentType = attempt.contentType,
                            headerBytes = attempt.headerSample,
                            headerLength = attempt.headerSampleLen,
                            fallbackQualityLabel = candidate.qualityLabel
                        )
                        if (wantAudio) {
                            val sniffed = DownloadFormatResolver.sniffContainer(attempt.headerSample, attempt.headerSampleLen)
                            val ftypBrands = DownloadFormatResolver.parseMp4FtypBrands(attempt.headerSample, attempt.headerSampleLen)
                            AndroidAudioBufferLogger.recordMp3FormatResolution(
                                mediaId = item.id,
                                sniffedContainer = sniffed,
                                ftypMajorBrand = ftypBrands.firstOrNull().orEmpty(),
                                ftypCompatibleBrands = ftypBrands.drop(1),
                                candidateMime = candidate.mimeType,
                                responseContentType = attempt.contentType,
                                resolvedMime = resolved.mimeType,
                                resolvedExtension = resolved.extension,
                                isAudio = resolved.isAudio
                            )
                        }
                        if (wantAudio && !resolved.isAudio && !allowMuxedAudioFallback) {
                            if (tempFile.exists()) tempFile.delete()
                            lastError = "Skipped mismatched video stream (${resolved.mimeType}) for MP3 download"
                            break
                        }
                        if (!wantAudio && resolved.isAudio) {
                            if (tempFile.exists()) tempFile.delete()
                            lastError = "Skipped audio-only stream (${resolved.mimeType}) for MP4 download"
                            break
                        }
                        return finalizeDownloadedMedia(
                            context = context,
                            item = item,
                            tempFile = tempFile,
                            offlineDir = offlineDir,
                            totalBytes = attempt.bytesWritten,
                            wantAudio = resolved.isAudio,
                            resolvedMime = resolved.mimeType,
                            resolvedExt = resolved.extension,
                            qualityTag = resolved.qualityLabel,
                            destination = destination
                        )
                    }
                    if (tempFile.exists()) tempFile.delete()
                    lastError = attempt.error.ifBlank { lastError }
                    recordStreamUrlOutcome(
                        url = normalizedUrl,
                        ok = false,
                        httpCode = attempt.httpCode,
                        latencyMs = elapsedMs,
                        error = attempt.error
                    )
                    // Immediately fall back to next healthy mirror candidate on HTTP 429 rate-limit, 5xx, or non-403 client errors; allow one UA retry on 403 or transient httpCode == 0
                    if (attempt.httpCode == 429 || attempt.httpCode >= 500 || (attempt.httpCode != 403 && attempt.httpCode != 0)) break
                }
            }
            return null
        }

        // 1. Initial resolve & download attempt
        var (latestStreams, progressiveCandidates, hlsCandidates) = buildDownloadPlan(forceFresh = false)
        if (progressiveCandidates.isNotEmpty()) {
            tryProgressiveCandidates(progressiveCandidates, allowMuxedAudioFallback = false)?.let {
                return@withContext it
            }
        }
        if (control?.isCancelled() == true) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
        }
        if (control?.isPaused() == true) {
            return@withContext DownloadResult(ok = false, message = "Download paused.", paused = true)
        }

        // 2. If cached/initial URLs were empty or failed (e.g. HTTP 403), force one fresh stream resolution
        val (freshStreams, freshProgressive, freshHls) = buildDownloadPlan(forceFresh = true)
        latestStreams = freshStreams
        if (freshProgressive.isNotEmpty()) {
            tryProgressiveCandidates(freshProgressive, allowMuxedAudioFallback = false)?.let {
                return@withContext it
            }
        }
        if (control?.isCancelled() == true) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
        }
        if (control?.isPaused() == true) {
            return@withContext DownloadResult(ok = false, message = "Download paused.", paused = true)
        }
        val effectiveHls = if (freshHls.isNotEmpty()) freshHls else hlsCandidates

        // 3. Fallback (video MP4): download & stitch HLS segments when progressive MP4 is unavailable
        if (!wantAudio) {
            for (hlsCandidate in effectiveHls.take(2)) {
                if (control?.isStopped() == true) break
                val urlCheck = UrlSecurity.validateStrictHttpsUrl(hlsCandidate.url)
                if (!urlCheck.valid) continue
                val normalizedUrl = urlCheck.normalizedUrl ?: continue
                if (tempFile.exists()) tempFile.delete()
                val hlsAttempt = downloadHlsSegmentsToFile(
                    manifestUrl = normalizedUrl,
                    userAgent = hlsCandidate.userAgent,
                    maxHeight = quality.maxHeight,
                    outFile = tempFile,
                    onProgress = onProgress
                )
                if (hlsAttempt.ok && hlsAttempt.bytesWritten >= 4096L) {
                    val resolved = DownloadFormatResolver.resolveFinalFormat(
                        wantAudio = false,
                        candidateMime = "video/mp2t",
                        responseContentType = hlsAttempt.contentType,
                        headerBytes = hlsAttempt.headerSample,
                        headerLength = hlsAttempt.headerSampleLen,
                        fallbackQualityLabel = quality.label
                    )
                    return@withContext finalizeDownloadedMedia(
                        context = context,
                        item = item,
                        tempFile = tempFile,
                        offlineDir = offlineDir,
                        totalBytes = hlsAttempt.bytesWritten,
                        wantAudio = false,
                        resolvedMime = resolved.mimeType,
                        resolvedExt = resolved.extension,
                        qualityTag = resolved.qualityLabel,
                        destination = destination
                    )
                }
                if (tempFile.exists()) tempFile.delete()
                lastError = hlsAttempt.error.ifBlank { lastError }
            }
        }

        // 4. Last-resort fallback (MP3 audio): if all adaptive audio URLs returned 403, try lowest-res muxed MP4
        if (wantAudio && latestStreams.videoCandidates.isNotEmpty() && control?.isStopped() != true) {
            val muxedFallbackPlan = DownloadFormatResolver.selectCandidatesForFormat(
                wantAudio = true,
                preResolved = emptyList(),
                audioPool = emptyList(),
                videoPool = latestStreams.videoCandidates,
                maxHeight = 360,
                allowMuxedFallback = true
            )
            if (muxedFallbackPlan.progressive.isNotEmpty()) {
                tryProgressiveCandidates(muxedFallbackPlan.progressive, allowMuxedAudioFallback = true)?.let {
                    return@withContext it
                }
            }
        }

        if (control?.isCancelled() == true) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext DownloadResult(ok = false, message = "Download cancelled.", cancelled = true)
        }
        if (control?.isPaused() == true) {
            return@withContext DownloadResult(ok = false, message = "Download paused.", paused = true)
        }

        if (tempFile.exists()) tempFile.delete()
        if (progressiveCandidates.isEmpty() && freshProgressive.isEmpty() && effectiveHls.isEmpty() && latestStreams.videoCandidates.isEmpty() && latestStreams.audioCandidates.isEmpty()) {
            return@withContext DownloadResult(
                ok = false,
                message = "Direct ${format.uppercase()} stream unavailable for this video right now. Try another video or check your connection."
            )
        }
        DownloadResult(false, "Download failed: $lastError")
    }

    private data class ChunkDownloadOutcome(
        val ok: Boolean,
        val bytesWritten: Long = 0L,
        val totalBytes: Long = 0L,
        val contentType: String = "",
        val httpCode: Int = 0,
        val error: String = "",
        val headerSample: ByteArray = ByteArray(0),
        val headerSampleLen: Int = 0,
        val paused: Boolean = false,
        val cancelled: Boolean = false
    )

    private fun isRejectedMediaContentType(contentType: String): Boolean {
        if (contentType.isBlank()) return false
        return contentType.startsWith("text/") ||
            contentType.startsWith("application/json") ||
            contentType.startsWith("application/xml") ||
            contentType.contains("mpegurl") ||
            contentType.contains("html")
    }

    private fun looksLikeTextOrPlaylist(buf: ByteArray, len: Int): Boolean {
        if (len <= 0) return true
        val sample = String(buf, 0, minOf(len, 64), Charsets.US_ASCII).trimStart()
        return sample.startsWith("#EXTM3U", ignoreCase = true) ||
            sample.startsWith("<!DOCTYPE", ignoreCase = true) ||
            sample.startsWith("<html", ignoreCase = true) ||
            sample.startsWith("<?xml", ignoreCase = true) ||
            (sample.startsWith("{") && sample.contains("\"error\""))
    }

    private fun isBrowserUserAgent(userAgent: String): Boolean =
        userAgent.contains("Mozilla/", ignoreCase = true) &&
            !userAgent.contains("com.google.android", ignoreCase = true) &&
            !userAgent.contains("com.google.ios", ignoreCase = true)

    private fun buildMediaRequest(url: String, userAgent: String, rangeHeader: String?): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        // NEVER inject Web Origin/Referer headers on native mobile (ANDROID_VR/ANDROID/IOS/ANDROID_KIDS)
        // googlevideo.com requests — YouTube rejects adaptive audio (itag=140/251) with HTTP 403 when present!
        if (isBrowserUserAgent(userAgent) && url.contains(".googlevideo.com", ignoreCase = true)) {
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

    /**
     * Detects whether the device is currently on unmetered Wi-Fi so Turbo Downloader
     * and Wi-Fi Smart Playback Backup can tune concurrency and chunk size safely.
     */
    fun isUnmeteredWifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    /**
     * Silent background CDN & thumbnail pre-warmer used by the 5-worker startup bootstrap
     * so DNS/TLS pools and top thumbnails are hot before the user taps play.
     */
    suspend fun prewarmCdnAndThumbnails(thumbnailUrls: List<String>) = withContext(Dispatchers.IO) {
        val targets = buildList {
            add("https://www.youtube.com/generate_204")
            add("https://i.ytimg.com/generate_204")
            thumbnailUrls
                .filter { it.startsWith("https://") }
                .distinct()
                .take(6)
                .forEach { add(it) }
        }
        coroutineScope {
            targets.map { targetUrl ->
                async {
                    runCatching {
                        val req = Request.Builder()
                            .url(targetUrl)
                            .head()
                            .header("User-Agent", DEFAULT_STREAM_UA)
                            .build()
                        httpClient.newCall(req).execute().use { /* keep-alive pool warmed */ }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Adaptive Turbo Multi-Connection Parallel Range Downloader:
     * - Probes first slice for Content-Type, magic header bytes, and 206 total length.
     * - Automatically scales 4 parallel threads (512 KB chunks) on slow/mobile connections
     *   or 6 parallel threads (1.5 MB chunks) on Wi-Fi, writing concurrently via RandomAccessFile
     *   with 4x retry + exponential backoff per chunk so slow networks never stall.
     */
    private suspend fun downloadProgressiveWithRangeChunking(
        url: String,
        userAgent: String,
        outFile: File,
        onProgress: (Int) -> Unit,
        wantAudio: Boolean = false,
        candidateMime: String = "",
        mediaId: String = "",
        context: Context? = null
    ): ChunkDownloadOutcome {
        val fastWifi = context != null && isUnmeteredWifi(context)
        val firstProbeSize = if (fastWifi) 1024L * 1024L else 512L * 1024L
        val turboChunkSize = if (fastWifi) 1536L * 1024L else 512L * 1024L
        val workerCount = if (fastWifi) 6 else 4

        val writtenAtomic = AtomicLong(0L)
        var totalExpected = -1L
        var detectedRawContentType = ""
        val lastReportedPct = AtomicInteger(-1)
        val headerSample = ByteArray(200)
        var headerSampleLen = 0

        fun reportPct(written: Long, total: Long) {
            if (total > 0L) {
                val pct = ((written * 100L) / total).toInt().coerceIn(0, 99)
                val prev = lastReportedPct.get()
                if ((pct >= prev + 2 || pct == 99) && lastReportedPct.compareAndSet(prev, pct)) {
                    onProgress(pct)
                }
            }
        }

        var shouldFallbackSingleGet = false
        try {
            var isPartial = false
            FileOutputStream(outFile).use { out ->
                // First request: probe range support, real Content-Type, header magic bytes, and total size
                val firstRange = "bytes=0-${firstProbeSize - 1}"
                val firstReq = buildMediaRequest(url, userAgent, firstRange)
                downloadHttpClient.newCall(firstReq).execute().use { res ->
                    val rawContentType = res.header("Content-Type").orEmpty().trim()
                    val cleanMime = rawContentType.substringBefore(";").trim().lowercase()
                    val rejectedCt = isRejectedMediaContentType(cleanMime)
                    if (wantAudio) {
                        AndroidAudioBufferLogger.recordMp3ChunkHeader(
                            mediaId = mediaId,
                            sliceIndex = 1,
                            rangeHeader = firstRange,
                            httpCode = res.code,
                            rawContentType = rawContentType,
                            candidateMime = candidateMime,
                            contentRange = res.header("Content-Range").orEmpty(),
                            contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L,
                            accepted = res.isSuccessful && !rejectedCt,
                            reason = when {
                                !res.isSuccessful -> "HTTP ${res.code}"
                                rejectedCt -> "Invalid media type ($cleanMime)"
                                else -> ""
                            }
                        )
                    }
                    if (res.code == 416) {
                        shouldFallbackSingleGet = true
                        return@use
                    }
                    if (!res.isSuccessful) {
                        return ChunkDownloadOutcome(false, httpCode = res.code, error = "Stream returned HTTP ${res.code}")
                    }
                    detectedRawContentType = rawContentType
                    if (rejectedCt) {
                        return ChunkDownloadOutcome(false, httpCode = res.code, error = "Invalid media type ($cleanMime)")
                    }
                    val body = res.body ?: return ChunkDownloadOutcome(false, error = "Empty response body")
                    isPartial = res.code == 206
                    totalExpected = if (isPartial) {
                        parseContentRangeTotal(res.header("Content-Range"))
                    } else {
                        res.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
                    }

                    body.byteStream().use { input ->
                        val buf = ByteArray(32 * 1024)
                        var checkedHeader = false
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            if (headerSampleLen < headerSample.size) {
                                val toCopy = minOf(read, headerSample.size - headerSampleLen)
                                System.arraycopy(buf, 0, headerSample, headerSampleLen, toCopy)
                                headerSampleLen += toCopy
                            }
                            if (!checkedHeader) {
                                checkedHeader = true
                                if (looksLikeTextOrPlaylist(buf, read)) {
                                    return ChunkDownloadOutcome(false, error = "Received playlist/HTML instead of media")
                                }
                            }
                            out.write(buf, 0, read)
                            val nowWritten = writtenAtomic.addAndGet(read.toLong())
                            reportPct(nowWritten, totalExpected)
                        }
                    }

                    // If server returned full 200 OK or full file already fit inside first probe chunk, we are done!
                    val initialBytes = writtenAtomic.get()
                    if (!isPartial || (totalExpected > 0L && initialBytes >= totalExpected)) {
                        onProgress(100)
                        return ChunkDownloadOutcome(
                            ok = true,
                            bytesWritten = initialBytes,
                            contentType = detectedRawContentType,
                            httpCode = res.code,
                            headerSample = headerSample,
                            headerSampleLen = headerSampleLen
                        )
                    }
                    if (totalExpected <= 0L) {
                        val tailReq = buildMediaRequest(url, userAgent, "bytes=$initialBytes-")
                        downloadHttpClient.newCall(tailReq).execute().use { tailRes ->
                            if (!tailRes.isSuccessful) {
                                return ChunkDownloadOutcome(false, httpCode = tailRes.code, error = "Tail returned HTTP ${tailRes.code}")
                            }
                            tailRes.body?.byteStream()?.use { input ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    writtenAtomic.addAndGet(read.toLong())
                                }
                            }
                        }
                        onProgress(100)
                        return ChunkDownloadOutcome(
                            ok = true,
                            bytesWritten = writtenAtomic.get(),
                            contentType = detectedRawContentType,
                            httpCode = 206,
                            headerSample = headerSample,
                            headerSampleLen = headerSampleLen
                        )
                    }
                }
            }

            if (shouldFallbackSingleGet) {
                return downloadSingleGetFallback(url, userAgent, outFile, onProgress, wantAudio, candidateMime, mediaId)
            }

            // Build remaining chunk queue for parallel Turbo Range workers
            val queue = ConcurrentLinkedQueue<Triple<Int, Long, Long>>()
            var cursor = writtenAtomic.get()
            var sliceIdx = 1
            while (cursor < totalExpected) {
                sliceIdx += 1
                val end = minOf(totalExpected - 1L, cursor + turboChunkSize - 1L)
                queue.add(Triple(sliceIdx, cursor, end))
                cursor = end + 1L
            }

            val failed = AtomicBoolean(false)
            val failureCode = AtomicInteger(0)
            val failureMsg = AtomicReference("Turbo chunk transfer interrupted")
            val rafLock = Any()

            RandomAccessFile(outFile, "rw").use { raf ->
                raf.setLength(totalExpected)
                val activeWorkers = minOf(workerCount, queue.size.coerceAtLeast(1))
                coroutineScope {
                    (0 until activeWorkers).map {
                        async(Dispatchers.IO) {
                            while (!failed.get()) {
                                val job = queue.poll() ?: break
                                val (sIdx, rangeStart, rangeEnd) = job
                                val expectedLen = (rangeEnd - rangeStart + 1L).toInt()
                                var chunkOk = false
                                var lastErr = "Chunk transfer interrupted"
                                var lastCode = 0

                                for (retry in 0..3) {
                                    if (failed.get()) break
                                    try {
                                        val chunkRange = "bytes=$rangeStart-$rangeEnd"
                                        val chunkReq = buildMediaRequest(url, userAgent, chunkRange)
                                        downloadHttpClient.newCall(chunkReq).execute().use { chunkRes ->
                                            lastCode = chunkRes.code
                                            if (wantAudio && retry == 0 && sIdx <= 4) {
                                                AndroidAudioBufferLogger.recordMp3ChunkHeader(
                                                    mediaId = mediaId,
                                                    sliceIndex = sIdx,
                                                    rangeHeader = chunkRange,
                                                    httpCode = chunkRes.code,
                                                    rawContentType = chunkRes.header("Content-Type").orEmpty().trim(),
                                                    candidateMime = candidateMime,
                                                    contentRange = chunkRes.header("Content-Range").orEmpty(),
                                                    contentLength = chunkRes.header("Content-Length")?.toLongOrNull() ?: -1L,
                                                    accepted = chunkRes.isSuccessful,
                                                    reason = if (chunkRes.isSuccessful) "" else "Chunk HTTP ${chunkRes.code}"
                                                )
                                            }
                                            if (!chunkRes.isSuccessful) {
                                                lastErr = "Chunk HTTP ${chunkRes.code}"
                                                return@use
                                            }
                                            val bytes = chunkRes.body?.bytes()
                                            if (bytes != null && bytes.isNotEmpty()) {
                                                val writeLen = minOf(bytes.size, expectedLen)
                                                synchronized(rafLock) {
                                                    raf.seek(rangeStart)
                                                    raf.write(bytes, 0, writeLen)
                                                }
                                                val totalNow = writtenAtomic.addAndGet(writeLen.toLong())
                                                reportPct(totalNow, totalExpected)
                                                if (writeLen == expectedLen || rangeEnd == totalExpected - 1L) {
                                                    chunkOk = true
                                                }
                                            }
                                        }
                                        if (chunkOk) break
                                    } catch (e: Exception) {
                                        lastErr = e.message ?: "Network timeout"
                                    }
                                    if (!chunkOk && retry < 3 && !failed.get()) {
                                        delay(220L * (retry + 1))
                                    }
                                }

                                if (!chunkOk) {
                                    failureCode.set(lastCode)
                                    failureMsg.set(lastErr)
                                    failed.set(true)
                                    break
                                }
                            }
                        }
                    }.awaitAll()
                }
            }

            if (failed.get()) {
                return ChunkDownloadOutcome(
                    ok = false,
                    bytesWritten = writtenAtomic.get(),
                    totalBytes = totalExpected,
                    contentType = detectedRawContentType,
                    httpCode = failureCode.get(),
                    error = failureMsg.get() ?: "Chunk download failed"
                )
            }

            onProgress(100)
            return ChunkDownloadOutcome(
                ok = true,
                bytesWritten = outFile.length().coerceAtLeast(writtenAtomic.get()),
                totalBytes = totalExpected,
                contentType = detectedRawContentType,
                httpCode = 206,
                headerSample = headerSample,
                headerSampleLen = headerSampleLen
            )
        } catch (e: Exception) {
            return ChunkDownloadOutcome(
                ok = false,
                bytesWritten = writtenAtomic.get(),
                contentType = detectedRawContentType,
                httpCode = 0,
                error = e.message ?: "Network error"
            )
        }
    }

    /**
     * Pause/Resume-safe contiguous HTTP Range downloader.
     * Writes strictly sequential chunks (1 MB on Wi-Fi / 512 KB on mobile) appended to `outFile`
     * so pausing at any point leaves a byte-exact contiguous `.part` file that resumes with
     * `Range: bytes=<offset>-` without re-downloading prior bytes.
     */
    private suspend fun downloadProgressiveSequentialRange(
        url: String,
        userAgent: String,
        outFile: File,
        onProgress: (Int) -> Unit,
        onByteProgress: ((Long, Long, Int) -> Unit)? = null,
        control: DownloadControlSignal? = null,
        existingOffset: Long = 0L,
        knownTotalBytes: Long = 0L,
        knownContentType: String = "",
        wantAudio: Boolean = false,
        candidateMime: String = "",
        mediaId: String = "",
        context: Context? = null
    ): ChunkDownloadOutcome {
        val fastWifi = context != null && isUnmeteredWifi(context)
        val chunkSize = if (fastWifi) 1024L * 1024L else 512L * 1024L
        var written = if (existingOffset > 0L && outFile.exists()) outFile.length() else 0L
        var totalExpected = if (knownTotalBytes > 0L) knownTotalBytes else -1L
        var detectedRawContentType = knownContentType
        val headerSample = ByteArray(200)
        var headerSampleLen = 0
        var lastPct = -1

        // Hydrate header magic bytes from existing partial file when resuming
        if (written > 0L && outFile.exists()) {
            runCatching {
                FileInputStream(outFile).use { fis ->
                    val n = fis.read(headerSample)
                    if (n > 0) headerSampleLen = n
                }
            }
        }

        fun emitProgress(force: Boolean = false) {
            val pct = if (totalExpected > 0L) {
                ((written * 100L) / totalExpected).toInt().coerceIn(0, 99)
            } else {
                0
            }
            if (force || pct >= lastPct + 1 || lastPct < 0) {
                lastPct = pct
                onProgress(pct)
                onByteProgress?.invoke(written, totalExpected.coerceAtLeast(0L), pct)
            }
        }

        if (written > 0L && totalExpected > 0L) {
            emitProgress(force = true)
            if (written >= totalExpected) {
                onProgress(100)
                onByteProgress?.invoke(written, totalExpected, 100)
                return ChunkDownloadOutcome(
                    ok = true,
                    bytesWritten = written,
                    totalBytes = totalExpected,
                    contentType = detectedRawContentType,
                    httpCode = 206,
                    headerSample = headerSample,
                    headerSampleLen = headerSampleLen
                )
            }
        }

        var sliceIdx = 0
        try {
            FileOutputStream(outFile, written > 0L).use { out ->
                while (true) {
                    if (control?.isCancelled() == true) {
                        return ChunkDownloadOutcome(
                            ok = false,
                            bytesWritten = written,
                            totalBytes = totalExpected.coerceAtLeast(0L),
                            contentType = detectedRawContentType,
                            cancelled = true,
                            error = "Cancelled"
                        )
                    }
                    if (control?.isPaused() == true) {
                        out.flush()
                        return ChunkDownloadOutcome(
                            ok = false,
                            bytesWritten = written,
                            totalBytes = totalExpected.coerceAtLeast(0L),
                            contentType = detectedRawContentType,
                            paused = true,
                            error = "Paused"
                        )
                    }
                    if (totalExpected > 0L && written >= totalExpected) break

                    sliceIdx += 1
                    val rangeEnd = if (totalExpected > 0L) {
                        minOf(totalExpected - 1L, written + chunkSize - 1L)
                    } else {
                        written + chunkSize - 1L
                    }
                    val rangeHeader = "bytes=$written-$rangeEnd"

                    var sliceDone = false
                    var lastErr = "Chunk transfer interrupted"
                    var lastCode = 0
                    var serverReturnedFull200 = false

                    for (retry in 0..3) {
                        if (control?.isCancelled() == true) {
                            return ChunkDownloadOutcome(
                                ok = false,
                                bytesWritten = written,
                                totalBytes = totalExpected.coerceAtLeast(0L),
                                contentType = detectedRawContentType,
                                cancelled = true,
                                error = "Cancelled"
                            )
                        }
                        if (control?.isPaused() == true) {
                            out.flush()
                            return ChunkDownloadOutcome(
                                ok = false,
                                bytesWritten = written,
                                totalBytes = totalExpected.coerceAtLeast(0L),
                                contentType = detectedRawContentType,
                                paused = true,
                                error = "Paused"
                            )
                        }

                        val req = buildMediaRequest(url, userAgent, rangeHeader)
                        val call = downloadHttpClient.newCall(req)
                        control?.registerCall(call)
                        try {
                            call.execute().use { res ->
                                lastCode = res.code
                                val rawCt = res.header("Content-Type").orEmpty().trim()
                                val cleanMime = rawCt.substringBefore(";").trim().lowercase()
                                val rejectedCt = isRejectedMediaContentType(cleanMime)
                                if (wantAudio && retry == 0 && sliceIdx <= 4) {
                                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                                        mediaId = mediaId,
                                        sliceIndex = sliceIdx,
                                        rangeHeader = rangeHeader,
                                        httpCode = res.code,
                                        rawContentType = rawCt,
                                        candidateMime = candidateMime,
                                        contentRange = res.header("Content-Range").orEmpty(),
                                        contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L,
                                        accepted = res.isSuccessful && !rejectedCt,
                                        reason = when {
                                            !res.isSuccessful -> "HTTP ${res.code}"
                                            rejectedCt -> "Invalid media type ($cleanMime)"
                                            else -> ""
                                        }
                                    )
                                }

                                if (res.code == 416) {
                                    // Range not satisfiable — if we already have bytes matching total, treat complete
                                    val rangeTotal = parseContentRangeTotal(res.header("Content-Range"))
                                    if (rangeTotal > 0L && written >= rangeTotal) {
                                        totalExpected = rangeTotal
                                        sliceDone = true
                                        return@use
                                    }
                                    if (written == 0L) {
                                        return downloadSingleGetFallback(
                                            url = url,
                                            userAgent = userAgent,
                                            outFile = outFile,
                                            onProgress = onProgress,
                                            wantAudio = wantAudio,
                                            candidateMime = candidateMime,
                                            mediaId = mediaId,
                                            control = control,
                                            onByteProgress = onByteProgress
                                        )
                                    }
                                    return ChunkDownloadOutcome(
                                        ok = false,
                                        bytesWritten = written,
                                        totalBytes = totalExpected.coerceAtLeast(0L),
                                        contentType = detectedRawContentType,
                                        httpCode = 416,
                                        error = "Range 416"
                                    )
                                }

                                if (!res.isSuccessful) {
                                    lastErr = "Stream returned HTTP ${res.code}"
                                    if (res.code == 403 || res.code == 404 || res.code == 410 || res.code == 429) {
                                        return ChunkDownloadOutcome(
                                            ok = false,
                                            bytesWritten = written,
                                            totalBytes = totalExpected.coerceAtLeast(0L),
                                            contentType = detectedRawContentType,
                                            httpCode = res.code,
                                            error = lastErr
                                        )
                                    }
                                    return@use
                                }

                                if (rejectedCt) {
                                    return ChunkDownloadOutcome(
                                        ok = false,
                                        bytesWritten = written,
                                        totalBytes = totalExpected.coerceAtLeast(0L),
                                        httpCode = res.code,
                                        error = "Invalid media type ($cleanMime)"
                                    )
                                }

                                if (rawCt.isNotBlank()) detectedRawContentType = rawCt
                                val body = res.body ?: return@use

                                if (res.code == 200 && written > 0L) {
                                    // Server ignored Range header during resume; caller should restart cleanly
                                    return ChunkDownloadOutcome(
                                        ok = false,
                                        bytesWritten = written,
                                        totalBytes = totalExpected.coerceAtLeast(0L),
                                        contentType = detectedRawContentType,
                                        httpCode = 200,
                                        error = "Server does not support Range resume"
                                    )
                                }

                                if (res.code == 206) {
                                    val parsedTotal = parseContentRangeTotal(res.header("Content-Range"))
                                    if (parsedTotal > 0L) totalExpected = parsedTotal
                                } else if (res.code == 200) {
                                    serverReturnedFull200 = true
                                    val cl = res.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
                                    if (cl > 0L) totalExpected = cl
                                }

                                body.byteStream().use { input ->
                                    val buf = ByteArray(32 * 1024)
                                    var checkedHeader = written > 0L
                                    var bytesThisSlice = 0L
                                    while (true) {
                                        if (control?.isCancelled() == true) {
                                            return ChunkDownloadOutcome(
                                                ok = false,
                                                bytesWritten = written,
                                                totalBytes = totalExpected.coerceAtLeast(0L),
                                                contentType = detectedRawContentType,
                                                cancelled = true,
                                                error = "Cancelled"
                                            )
                                        }
                                        if (control?.isPaused() == true) {
                                            out.flush()
                                            return ChunkDownloadOutcome(
                                                ok = false,
                                                bytesWritten = written,
                                                totalBytes = totalExpected.coerceAtLeast(0L),
                                                contentType = detectedRawContentType,
                                                paused = true,
                                                error = "Paused"
                                            )
                                        }
                                        val read = input.read(buf)
                                        if (read <= 0) break
                                        if (headerSampleLen < headerSample.size) {
                                            val toCopy = minOf(read, headerSample.size - headerSampleLen)
                                            System.arraycopy(buf, 0, headerSample, headerSampleLen, toCopy)
                                            headerSampleLen += toCopy
                                        }
                                        if (!checkedHeader) {
                                            checkedHeader = true
                                            if (looksLikeTextOrPlaylist(buf, read)) {
                                                return ChunkDownloadOutcome(
                                                    ok = false,
                                                    bytesWritten = written,
                                                    error = "Received playlist/HTML instead of media"
                                                )
                                            }
                                        }
                                        out.write(buf, 0, read)
                                        written += read
                                        bytesThisSlice += read
                                        emitProgress()
                                    }
                                    out.flush()
                                    if (bytesThisSlice > 0L || (totalExpected > 0L && written >= totalExpected)) {
                                        sliceDone = true
                                    }
                                }
                            }
                            if (sliceDone) break
                        } catch (e: Exception) {
                            if (control?.isCancelled() == true) {
                                return ChunkDownloadOutcome(
                                    ok = false,
                                    bytesWritten = written,
                                    totalBytes = totalExpected.coerceAtLeast(0L),
                                    contentType = detectedRawContentType,
                                    cancelled = true,
                                    error = "Cancelled"
                                )
                            }
                            if (control?.isPaused() == true) {
                                runCatching { out.flush() }
                                return ChunkDownloadOutcome(
                                    ok = false,
                                    bytesWritten = written,
                                    totalBytes = totalExpected.coerceAtLeast(0L),
                                    contentType = detectedRawContentType,
                                    paused = true,
                                    error = "Paused"
                                )
                            }
                            lastErr = e.message ?: "Network error"
                        } finally {
                            control?.unregisterCall(call)
                        }

                        if (!sliceDone && retry < 3 && control?.isStopped() != true) {
                            delay(250L * (retry + 1))
                        }
                    }

                    if (!sliceDone) {
                        return ChunkDownloadOutcome(
                            ok = false,
                            bytesWritten = written,
                            totalBytes = totalExpected.coerceAtLeast(0L),
                            contentType = detectedRawContentType,
                            httpCode = lastCode,
                            error = lastErr
                        )
                    }

                    if (serverReturnedFull200) break
                    if (totalExpected <= 0L) break
                }
            }

            onProgress(100)
            onByteProgress?.invoke(written, totalExpected.coerceAtLeast(written), 100)
            return ChunkDownloadOutcome(
                ok = true,
                bytesWritten = outFile.length().coerceAtLeast(written),
                totalBytes = totalExpected.coerceAtLeast(written),
                contentType = detectedRawContentType,
                httpCode = 206,
                headerSample = headerSample,
                headerSampleLen = headerSampleLen
            )
        } catch (e: Exception) {
            if (control?.isCancelled() == true) {
                return ChunkDownloadOutcome(
                    ok = false,
                    bytesWritten = written,
                    totalBytes = totalExpected.coerceAtLeast(0L),
                    contentType = detectedRawContentType,
                    cancelled = true,
                    error = "Cancelled"
                )
            }
            if (control?.isPaused() == true) {
                return ChunkDownloadOutcome(
                    ok = false,
                    bytesWritten = written,
                    totalBytes = totalExpected.coerceAtLeast(0L),
                    contentType = detectedRawContentType,
                    paused = true,
                    error = "Paused"
                )
            }
            return ChunkDownloadOutcome(
                ok = false,
                bytesWritten = written,
                totalBytes = totalExpected.coerceAtLeast(0L),
                contentType = detectedRawContentType,
                error = e.message ?: "Network error"
            )
        }
    }

    private fun downloadSingleGetFallback(
        url: String,
        userAgent: String,
        outFile: File,
        onProgress: (Int) -> Unit,
        wantAudio: Boolean = false,
        candidateMime: String = "",
        mediaId: String = "",
        control: DownloadControlSignal? = null,
        onByteProgress: ((Long, Long, Int) -> Unit)? = null
    ): ChunkDownloadOutcome {
        val req = buildMediaRequest(url, userAgent, null)
        val call = downloadHttpClient.newCall(req)
        control?.registerCall(call)
        var written = 0L
        var total = -1L
        var rawCt = ""
        return try {
            call.execute().use { res ->
                rawCt = res.header("Content-Type").orEmpty().trim()
                val cleanMime = rawCt.substringBefore(";").trim().lowercase()
                val rejectedCt = isRejectedMediaContentType(cleanMime)
                if (wantAudio) {
                    AndroidAudioBufferLogger.recordMp3ChunkHeader(
                        mediaId = mediaId,
                        sliceIndex = 1,
                        rangeHeader = "single-get",
                        httpCode = res.code,
                        rawContentType = rawCt,
                        candidateMime = candidateMime,
                        contentRange = res.header("Content-Range").orEmpty(),
                        contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L,
                        accepted = res.isSuccessful && !rejectedCt,
                        reason = when {
                            !res.isSuccessful -> "HTTP ${res.code}"
                            rejectedCt -> "Invalid media type ($cleanMime)"
                            else -> ""
                        }
                    )
                }
                if (!res.isSuccessful) {
                    return ChunkDownloadOutcome(false, httpCode = res.code, error = "Stream returned HTTP ${res.code}")
                }
                if (rejectedCt) {
                    return ChunkDownloadOutcome(false, httpCode = res.code, error = "Invalid media type ($cleanMime)")
                }
                val body = res.body ?: return ChunkDownloadOutcome(false, error = "Empty body")
                total = body.contentLength()
                val headerSample = ByteArray(200)
                var headerSampleLen = 0
                FileOutputStream(outFile).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(32 * 1024)
                        var checkedHeader = false
                        while (true) {
                            if (control?.isCancelled() == true) {
                                return ChunkDownloadOutcome(false, bytesWritten = written, totalBytes = total.coerceAtLeast(0L), contentType = rawCt, cancelled = true, error = "Cancelled")
                            }
                            if (control?.isPaused() == true) {
                                out.flush()
                                return ChunkDownloadOutcome(false, bytesWritten = written, totalBytes = total.coerceAtLeast(0L), contentType = rawCt, paused = true, error = "Paused")
                            }
                            val read = input.read(buf)
                            if (read <= 0) break
                            if (headerSampleLen < headerSample.size) {
                                val toCopy = minOf(read, headerSample.size - headerSampleLen)
                                System.arraycopy(buf, 0, headerSample, headerSampleLen, toCopy)
                                headerSampleLen += toCopy
                            }
                            if (!checkedHeader) {
                                checkedHeader = true
                                if (looksLikeTextOrPlaylist(buf, read)) {
                                    return ChunkDownloadOutcome(false, error = "Invalid text/playlist payload")
                                }
                            }
                            out.write(buf, 0, read)
                            written += read
                            if (total > 0L) {
                                val pct = ((written * 100L) / total).toInt().coerceIn(0, 99)
                                onProgress(pct)
                                onByteProgress?.invoke(written, total, pct)
                            }
                        }
                    }
                }
                onProgress(100)
                onByteProgress?.invoke(written, total.coerceAtLeast(written), 100)
                ChunkDownloadOutcome(
                    ok = true,
                    bytesWritten = written,
                    totalBytes = total.coerceAtLeast(written),
                    contentType = rawCt,
                    httpCode = res.code,
                    headerSample = headerSample,
                    headerSampleLen = headerSampleLen
                )
            }
        } catch (e: Exception) {
            if (control?.isCancelled() == true) {
                ChunkDownloadOutcome(false, bytesWritten = written, totalBytes = total.coerceAtLeast(0L), contentType = rawCt, cancelled = true, error = "Cancelled")
            } else if (control?.isPaused() == true) {
                ChunkDownloadOutcome(false, bytesWritten = written, totalBytes = total.coerceAtLeast(0L), contentType = rawCt, paused = true, error = "Paused")
            } else {
                ChunkDownloadOutcome(false, error = e.message ?: "Download error")
            }
        } finally {
            control?.unregisterCall(call)
        }
    }

    /**
     * Fallback HLS (.m3u8) segment downloader: resolves master playlist to best matching variant
     * and concatenates media segments into a single playable local file.
     */
    private fun downloadHlsSegmentsToFile(
        manifestUrl: String,
        userAgent: String,
        maxHeight: Int,
        outFile: File,
        onProgress: (Int) -> Unit
    ): ChunkDownloadOutcome {
        return try {
            fun fetchPlaylist(url: String): String? {
                val req = buildMediaRequest(url, userAgent, null)
                return downloadHttpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) res.body?.string() else null
                }
            }

            fun resolveRelative(baseUrl: String, ref: String): String {
                return try {
                    java.net.URI(baseUrl).resolve(ref).toString()
                } catch (_: Exception) {
                    ref
                }
            }

            var playlistUrl = manifestUrl
            var playlistText = fetchPlaylist(playlistUrl)
                ?: return ChunkDownloadOutcome(false, error = "HLS playlist unavailable")

            // If master playlist, pick best variant <= maxHeight
            if (playlistText.contains("#EXT-X-STREAM-INF")) {
                val lines = playlistText.lines()
                var bestUrl: String? = null
                var bestHeight = -1
                var fallbackUrl: String? = null
                for (i in lines.indices) {
                    val line = lines[i].trim()
                    if (line.startsWith("#EXT-X-STREAM-INF")) {
                        val nextUrl = lines.getOrNull(i + 1)?.trim().orEmpty()
                        if (nextUrl.isBlank() || nextUrl.startsWith("#")) continue
                        val resolved = resolveRelative(playlistUrl, nextUrl)
                        if (fallbackUrl == null) fallbackUrl = resolved
                        val resMatch = Regex("RESOLUTION=\\d+x(\\d+)").find(line)
                        val h = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 360
                        if (h <= maxHeight && h >= bestHeight) {
                            bestHeight = h
                            bestUrl = resolved
                        }
                    }
                }
                playlistUrl = bestUrl ?: fallbackUrl ?: return ChunkDownloadOutcome(false, error = "No HLS variants")
                playlistText = fetchPlaylist(playlistUrl)
                    ?: return ChunkDownloadOutcome(false, error = "HLS variant unreachable")
            }

            val segments = playlistText.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { resolveRelative(playlistUrl, it) }
            if (segments.isEmpty()) {
                return ChunkDownloadOutcome(false, error = "HLS playlist has no segments")
            }

            var written = 0L
            var detectedSegMime = "video/mp2t"
            val headerSample = ByteArray(200)
            var headerSampleLen = 0
            FileOutputStream(outFile).use { out ->
                val buf = ByteArray(32 * 1024)
                segments.forEachIndexed { idx, segUrl ->
                    val segCheck = UrlSecurity.validateStrictHttpsUrl(segUrl)
                    if (!segCheck.valid) return@forEachIndexed
                    val segReq = buildMediaRequest(segCheck.normalizedUrl!!, userAgent, null)
                    downloadHttpClient.newCall(segReq).execute().use { segRes ->
                        if (!segRes.isSuccessful) {
                            throw java.io.IOException("HLS segment HTTP ${segRes.code}")
                        }
                        if (idx == 0) {
                            val ct = segRes.header("Content-Type")?.substringBefore(";")?.trim()?.lowercase().orEmpty()
                            if (ct.startsWith("video/")) detectedSegMime = ct
                        }
                        segRes.body?.byteStream()?.use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                if (headerSampleLen < headerSample.size) {
                                    val toCopy = minOf(read, headerSample.size - headerSampleLen)
                                    System.arraycopy(buf, 0, headerSample, headerSampleLen, toCopy)
                                    headerSampleLen += toCopy
                                }
                                out.write(buf, 0, read)
                                written += read
                            }
                        }
                    }
                    onProgress((((idx + 1) * 100) / segments.size).coerceIn(1, 99))
                }
            }
            onProgress(100)
            ChunkDownloadOutcome(
                ok = true,
                bytesWritten = written,
                contentType = detectedSegMime,
                httpCode = 200,
                headerSample = headerSample,
                headerSampleLen = headerSampleLen
            )
        } catch (e: Exception) {
            ChunkDownloadOutcome(false, error = e.message ?: "HLS download failed")
        }
    }

    private fun finalizeDownloadedMedia(
        context: Context,
        item: MediaItem,
        tempFile: File,
        offlineDir: File,
        totalBytes: Long,
        wantAudio: Boolean,
        resolvedMime: String,
        resolvedExt: String,
        qualityTag: String,
        destination: DownloadDestination
    ): DownloadResult {
        val safeFilename = UrlSecurity.sanitizeFilename(item.title, resolvedExt)
        val outFile = File(offlineDir, "${item.id}_$safeFilename")
        if (!outFile.canonicalPath.startsWith(offlineDir.canonicalPath + File.separator)) {
            tempFile.delete()
            return DownloadResult(false, "Invalid output path.")
        }
        if (outFile.exists()) outFile.delete()
        if (!tempFile.renameTo(outFile)) {
            tempFile.copyTo(outFile, overwrite = true)
            tempFile.delete()
        }

        var exportedToGallery = false
        if (destination == DownloadDestination.GALLERY_FILES && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportedToGallery = runCatching {
                val targetUri = if (wantAudio) {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val relativeFolder = if (wantAudio) {
                    "${Environment.DIRECTORY_MUSIC}/TRICK_A4IF"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/TRICK_A4IF"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeFilename)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(targetUri, values)
                    ?: context.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, safeFilename)
                            put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/TrickA4ifTube")
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    )
                    ?: return@runCatching false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(outFile).use { input ->
                        input.copyTo(out, 32 * 1024)
                    }
                }
                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, publishValues, null, null)
                true
            }.getOrDefault(false)
        }

        val formatTag = if (wantAudio) "mp3" else "mp4"
        val entity = OfflineMediaEntity(
            id = "${item.id}_$formatTag",
            title = item.title,
            channel = item.channel,
            mimeType = resolvedMime,
            sizeBytes = totalBytes,
            filePath = outFile.absolutePath,
            thumbnailUrl = item.thumbnailUrl,
            createdAt = System.currentTimeMillis()
        )
        val locationNote = if (exportedToGallery) {
            if (wantAudio) "Offline Library & Music/TRICK_A4IF" else "Offline Library & Gallery (Movies/TRICK_A4IF)"
        } else {
            "Offline Library"
        }
        return DownloadResult(
            ok = true,
            message = "Downloaded $qualityTag (${formatSize(totalBytes)}) to $locationNote — ready to play!",
            offlineEntity = entity
        )
    }

    private fun buildInnerTubePlayerRequest(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        clientId: String = "28",
        extraClientFields: Map<String, Any> = emptyMap(),
        visitorData: String = ""
    ): Request {
        val isNativeMobile = clientName in setOf(
            "ANDROID_VR", "ANDROID", "IOS", "ANDROID_KIDS", "IOS_KIDS",
            "ANDROID_MUSIC", "ANDROID_TESTSUITE", "ANDROID_CREATOR"
        )
        val deviceCountry = java.util.Locale.getDefault().country
            .uppercase(java.util.Locale.US)
            .takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } }
            ?: "BD"
        val effectiveVisitorData = if (isNativeMobile) "" else visitorData
        val clientObj = JSONObject().apply {
            put("clientName", clientName)
            put("clientVersion", clientVersion)
            put("hl", "en")
            put("gl", deviceCountry)
            if (clientName == "TVHTML5_SIMPLY_EMBEDDED_PLAYER" || clientName == "WEB_EMBEDDED_PLAYER") {
                put("clientScreen", "EMBED")
            }
            if (effectiveVisitorData.isNotBlank()) {
                put("visitorData", effectiveVisitorData)
            }
            extraClientFields.forEach { (k, v) -> put(k, v) }
        }
        val contextObj = JSONObject().put("client", clientObj)
        if (clientName == "TVHTML5_SIMPLY_EMBEDDED_PLAYER" || clientName == "WEB_EMBEDDED_PLAYER") {
            contextObj.put("thirdParty", JSONObject().put("embedUrl", "https://www.youtube.com/"))
        }
        val cpnChars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val cpn = buildString(16) {
            val rnd = java.security.SecureRandom()
            repeat(16) { append(cpnChars[rnd.nextInt(cpnChars.length)]) }
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("cpn", cpn)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            if (!isNativeMobile) {
                put(
                    "playbackContext",
                    JSONObject().put(
                        "contentPlaybackContext",
                        JSONObject().put("html5Preference", "HTML5_PREF_WANTS")
                    )
                )
            }
            put("context", contextObj)
        }
        val reqBuilder = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .header("X-YouTube-Client-Name", clientId)
            .header("X-YouTube-Client-Version", clientVersion)
        if (!isNativeMobile) {
            reqBuilder.header("Origin", "https://www.youtube.com")
            reqBuilder.header("Referer", "https://www.youtube.com/")
            reqBuilder.header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
        }
        if (effectiveVisitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", effectiveVisitorData)
        }
        return reqBuilder.build()
    }

    private suspend fun postInnerTubePlayerCancellable(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        clientId: String = "28",
        extraClientFields: Map<String, Any> = emptyMap(),
        visitorData: String = "",
        useFastClient: Boolean = false
    ): JSONObject? {
        return try {
            val req = buildInnerTubePlayerRequest(
                videoId = videoId,
                clientName = clientName,
                clientVersion = clientVersion,
                userAgent = userAgent,
                clientId = clientId,
                extraClientFields = extraClientFields,
                visitorData = visitorData
            )
            val client = if (useFastClient) fastMirrorClient else httpClient
            client.executeCancellable(req).use { res ->
                if (res.isSuccessful) {
                    val body = res.body?.string()
                    val json = if (!body.isNullOrBlank()) JSONObject(body) else null
                    if (json?.optJSONObject("playabilityStatus")?.optString("status")
                            .equals("LOGIN_REQUIRED", ignoreCase = true)
                    ) {
                        cachedVisitorData = ""
                        visitorDataFetchedAtMs = 0L
                    }
                    json
                } else {
                    null
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    private fun postInnerTubePlayer(
        videoId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        clientId: String = "28",
        extraClientFields: Map<String, Any> = emptyMap(),
        visitorData: String = "",
        useFastClient: Boolean = false
    ): JSONObject? {
        return try {
            val req = buildInnerTubePlayerRequest(
                videoId = videoId,
                clientName = clientName,
                clientVersion = clientVersion,
                userAgent = userAgent,
                clientId = clientId,
                extraClientFields = extraClientFields,
                visitorData = visitorData
            )
            val client = if (useFastClient) fastMirrorClient else httpClient
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val body = res.body?.string()
                    val json = if (!body.isNullOrBlank()) JSONObject(body) else null
                    if (json?.optJSONObject("playabilityStatus")?.optString("status")
                            .equals("LOGIN_REQUIRED", ignoreCase = true)
                    ) {
                        cachedVisitorData = ""
                        visitorDataFetchedAtMs = 0L
                    }
                    json
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun selectBestCaptionTrack(tracks: JSONArray): JSONObject? {
        var manualEnglish: JSONObject? = null
        var anyManual: JSONObject? = null
        var autoEnglish: JSONObject? = null
        var first: JSONObject? = null
        for (i in 0 until tracks.length()) {
            val track = tracks.optJSONObject(i) ?: continue
            if (first == null) first = track
            val lang = track.optString("languageCode").lowercase()
            val isAuto = track.optString("kind").equals("asr", ignoreCase = true)
            if (!isAuto && lang.startsWith("en") && manualEnglish == null) manualEnglish = track
            if (!isAuto && anyManual == null) anyManual = track
            if (isAuto && lang.startsWith("en") && autoEnglish == null) autoEnglish = track
        }
        return manualEnglish ?: anyManual ?: autoEnglish ?: first
    }

    private fun parseYouTubeJson3Captions(rawJson: String): List<TimedCaptionCue> {
        return runCatching {
            val events = JSONObject(rawJson).optJSONArray("events") ?: return emptyList()
            val result = mutableListOf<TimedCaptionCue>()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val startMs = ev.optLong("tStartMs", -1L)
                if (startMs < 0L) continue
                val durMs = ev.optLong("dDurationMs", 3000L).coerceAtLeast(1000L)
                val segs = ev.optJSONArray("segs") ?: continue
                val sb = StringBuilder()
                for (j in 0 until segs.length()) {
                    val txt = segs.optJSONObject(j)?.optString("utf8").orEmpty()
                    if (txt.isNotBlank() && txt != "\n") {
                        sb.append(txt.replace("\n", " "))
                    }
                }
                val clean = sb.toString().replace(Regex("\\s+"), " ").trim()
                if (clean.isNotEmpty() && !clean.startsWith("[")) {
                    val startSec = (startMs / 1000L).toInt()
                    val endSec = ((startMs + durMs) / 1000L).toInt().coerceAtLeast(startSec + 1)
                    result.add(TimedCaptionCue(startSec, endSec, clean))
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun parseYouTubeXmlCaptions(xml: String): List<TimedCaptionCue> {
        val regex = Regex("""<text\s+start="([0-9.]+)"(?:\s+dur="([0-9.]+)")?[^>]*>(.*?)</text>""", RegexOption.DOT_MATCHES_ALL)
        val result = mutableListOf<TimedCaptionCue>()
        for (match in regex.findAll(xml)) {
            val start = match.groupValues[1].toDoubleOrNull()?.toInt() ?: continue
            val dur = match.groupValues[2].toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 3
            val decoded = decodeHtmlEntities(match.groupValues[3])
                .replace(Regex("<[^>]+>"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (decoded.isNotEmpty()) {
                result.add(TimedCaptionCue(start, start + dur, decoded))
            }
        }
        return result
    }

    private fun parseWebVttCaptions(vtt: String): List<TimedCaptionCue> {
        val lines = vtt.lines()
        val result = mutableListOf<TimedCaptionCue>()
        val tsRegex = Regex("""(?:(\d+):)?(\d{2}):(\d{2})[.,]\d+\s*-->\s*(?:(\d+):)?(\d{2}):(\d{2})[.,]\d+""")
        var i = 0
        while (i < lines.size) {
            val match = tsRegex.find(lines[i])
            if (match != null) {
                val startSec = (match.groupValues[1].toIntOrNull() ?: 0) * 3600 +
                    (match.groupValues[2].toIntOrNull() ?: 0) * 60 +
                    (match.groupValues[3].toIntOrNull() ?: 0)
                val endSec = (match.groupValues[4].toIntOrNull() ?: 0) * 3600 +
                    (match.groupValues[5].toIntOrNull() ?: 0) * 60 +
                    (match.groupValues[6].toIntOrNull() ?: 0)
                val textBuilder = StringBuilder()
                i++
                while (i < lines.size && lines[i].isNotBlank()) {
                    val cleaned = lines[i].replace(Regex("<[^>]+>"), "").trim()
                    if (cleaned.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append(" ")
                        textBuilder.append(cleaned)
                    }
                    i++
                }
                val finalText = decodeHtmlEntities(textBuilder.toString()).trim()
                if (finalText.isNotEmpty()) {
                    result.add(TimedCaptionCue(startSec, endSec.coerceAtLeast(startSec + 1), finalText))
                }
            }
            i++
        }
        return result
    }

    private fun mergeCaptionCues(raw: List<TimedCaptionCue>): List<TimedCaptionCue> {
        if (raw.isEmpty()) return emptyList()
        val merged = mutableListOf<TimedCaptionCue>()
        var curStart = raw.first().startSec
        var curEnd = raw.first().endSec
        val buffer = StringBuilder(raw.first().text)

        for (idx in 1 until raw.size) {
            val next = raw[idx]
            val gap = next.startSec - curEnd
            val span = next.endSec - curStart
            if (gap <= 2 && span <= 9 && buffer.length + next.text.length <= 135) {
                buffer.append(" ").append(next.text)
                curEnd = maxOf(curEnd, next.endSec)
            } else {
                merged.add(TimedCaptionCue(curStart, maxOf(curEnd, curStart + 2), buffer.toString().trim()))
                curStart = next.startSec
                curEnd = next.endSec
                buffer.clear()
                buffer.append(next.text)
            }
        }
        if (buffer.isNotEmpty()) {
            merged.add(TimedCaptionCue(curStart, maxOf(curEnd, curStart + 2), buffer.toString().trim()))
        }
        return merged
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#10;", " ")
    }

    private fun getText(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) TrickA4ifTube/1.0")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePipedArray(arr: JSONArray): List<MediaItem> {
        val list = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("url")
            val id = extractVideoId(obj.optString("id").ifBlank { rawUrl }) ?: continue
            val duration = obj.optLong("duration", 0L).coerceAtLeast(0L)
            val views = obj.optLong("views", 0L).coerceAtLeast(0L)
            val uploaded = obj.optLong("uploaded", 0L).takeIf { it > 0L }
                ?: parseRelativeTimeToEpoch(obj.optString("uploadedDate"))
            list.add(
                MediaItem(
                    id = id,
                    title = obj.optString("title").ifBlank { "Untitled Video" },
                    channel = obj.optString("uploaderName").ifBlank { "Unknown Channel" },
                    thumbnailUrl = obj.optString("thumbnail")
                        .takeIf { it.startsWith("https://") }
                        ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    durationSec = duration,
                    durationText = formatDuration(duration),
                    viewsText = if (views > 0) formatViews(views) else "",
                    viewsCount = views,
                    uploadedTimestamp = uploaded,
                    source = MediaSource.YOUTUBE
                )
            )
        }
        return list
    }

    private fun parseInvidiousArray(arr: JSONArray): List<MediaItem> {
        val list = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("videoId").takeIf { UrlSecurity.isValidYouTubeId(it) } ?: continue
            val duration = obj.optLong("lengthSeconds", 0L).coerceAtLeast(0L)
            val views = obj.optLong("viewCount", 0L).coerceAtLeast(0L)
            val publishedSec = obj.optLong("published", 0L)
            list.add(
                MediaItem(
                    id = id,
                    title = obj.optString("title").ifBlank { "Untitled Video" },
                    channel = obj.optString("author").ifBlank { "Unknown Channel" },
                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    durationSec = duration,
                    durationText = formatDuration(duration),
                    viewsText = if (views > 0) formatViews(views) else "",
                    viewsCount = views,
                    uploadedTimestamp = if (publishedSec > 0L) publishedSec * 1000L else 0L,
                    source = MediaSource.YOUTUBE
                )
            )
        }
        return list
    }

    private fun searchYouTubeHtml(
        query: String,
        sortOption: SearchSortOption,
        region: String = "BD",
        hl: String = "en"
    ): List<MediaItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val safeGl = region.trim().uppercase().ifBlank { "US" }
        val safeHl = hl.trim().lowercase().ifBlank { "en" }
        // Video-only YouTube search sp parameters: EgIQAQ%3D%3D (Videos relevance), CAISAhAB (Videos upload date), CAMSAhAB (Videos view count)
        val spParam = when (sortOption) {
            SearchSortOption.MOST_RELEVANT -> "&sp=EgIQAQ%3D%3D"
            SearchSortOption.LATEST_UPLOADS -> "&sp=CAISAhAB"
            SearchSortOption.MOST_VIEWED -> "&sp=CAMSAhAB"
        }
        val html = try {
            val req = Request.Builder()
                .url("https://www.youtube.com/results?search_query=$encoded$spParam&gl=$safeGl&hl=$safeHl")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
                )
                .header("Accept-Language", if (safeHl == "en") "en-US,en;q=0.9" else "$safeHl,en;q=0.8")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb; PREF=gl=$safeGl&hl=$safeHl")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        return runCatching {
            val jsonString = extractInitialDataJson(html) ?: return emptyList()
            val root = JSONObject(jsonString)
            extractYouTubeVideosFromJson(root, maxItems = 30)
        }.getOrDefault(emptyList())
    }

    private fun extractContinuationToken(root: JSONObject): String {
        var found = ""
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 22 || found.isNotEmpty()) return
            when (node) {
                is JSONObject -> {
                    val token = node.optJSONObject("continuationCommand")?.optString("token").orEmpty().trim()
                    if (token.length >= 16) {
                        found = token
                        return
                    }
                    val nextCont = node.optJSONObject("nextContinuationData")?.optString("continuation").orEmpty().trim()
                    if (nextCont.length >= 16) {
                        found = nextCont
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext() && found.isEmpty()) {
                        val k = keys.next()
                        if (k == "adSlotRenderer" || k == "secondaryResults") continue
                        walk(node.opt(k), depth + 1)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (found.isNotEmpty()) break
                        walk(node.opt(i), depth + 1)
                    }
                }
            }
        }
        walk(root, 0)
        return found
    }

    private fun fetchYouTubeBrowseInnerTube(
        browseId: String = "FEwhat_to_watch",
        continuation: String = "",
        region: String = "BD",
        hl: String = "en"
    ): FeedPageResult {
        val startedAt = System.nanoTime()
        val label = if (browseId == "FEwhat_to_watch") "youtube_innertube_home" else "youtube_innertube_trending"
        val cleanHl = hl.ifBlank { "en" }
        return runCatching {
            val payload = JSONObject().apply {
                if (continuation.isNotBlank()) {
                    put("continuation", continuation)
                } else {
                    put("browseId", browseId)
                }
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB")
                                put("clientVersion", "2.20260201.00.00")
                                put("hl", cleanHl)
                                put("gl", region)
                            }
                        )
                    }
                )
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                )
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("Accept-Language", "$cleanHl,en;q=0.9")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                if (!res.isSuccessful) {
                    recordMirrorHealth(label, "YouTube Feed", false, elapsedMs, "HTTP ${res.code}")
                    return FeedPageResult(emptyList(), hasMore = false, source = label)
                }
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) {
                    recordMirrorHealth(label, "YouTube Feed", false, elapsedMs, "empty")
                    return FeedPageResult(emptyList(), hasMore = false, source = label)
                }
                val root = JSONObject(body)
                val items = extractYouTubeVideosFromJson(root, maxItems = 35)
                val token = extractContinuationToken(root)
                recordMirrorHealth(label, "YouTube Feed", items.isNotEmpty(), elapsedMs, if (items.isNotEmpty()) "${items.size} items" else "empty")
                FeedPageResult(
                    items = items,
                    continuationToken = if (token.isNotBlank()) "browse:$token" else "",
                    hasMore = token.isNotBlank() || items.isNotEmpty(),
                    source = label
                )
            }
        }.getOrElse {
            recordMirrorHealth(label, "YouTube Feed", false, (System.nanoTime() - startedAt) / 1_000_000L, it.message ?: "err")
            FeedPageResult(emptyList(), hasMore = false, source = label)
        }
    }

    private fun searchYouTubeInnerTubePage(
        query: String,
        sortOption: SearchSortOption,
        continuation: String = "",
        region: String = "BD",
        hl: String = "en",
        freshWeekFilter: Boolean = false
    ): FeedPageResult {
        val startedAt = System.nanoTime()
        val cleanHl = hl.ifBlank { "en" }
        return runCatching {
            val payload = JSONObject().apply {
                if (continuation.isNotBlank()) {
                    put("continuation", continuation)
                } else {
                    put("query", query)
                    when {
                        sortOption == SearchSortOption.LATEST_UPLOADS -> put("params", "CAISAhAB")
                        sortOption == SearchSortOption.MOST_VIEWED -> put("params", "CAMSAhAB")
                        freshWeekFilter -> put("params", "EgIIAw%3D%3D")
                        else -> put("params", "EgIQAQ%3D%3D")
                    }
                }
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB")
                                put("clientVersion", "2.20260201.00.00")
                                put("hl", cleanHl)
                                put("gl", region)
                            }
                        )
                    }
                )
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                )
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("Accept-Language", "$cleanHl,en;q=0.9")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                if (!res.isSuccessful) {
                    recordMirrorHealth("youtube_innertube_search", "YouTube Search", false, elapsedMs, "HTTP ${res.code}")
                    return FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_search")
                }
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) {
                    recordMirrorHealth("youtube_innertube_search", "YouTube Search", false, elapsedMs, "empty")
                    return FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_search")
                }
                val root = JSONObject(body)
                val items = extractYouTubeVideosFromJson(root, maxItems = 35)
                val token = extractContinuationToken(root)
                val ytCorrected = extractYouTubeSpellCorrection(root)
                recordMirrorHealth("youtube_innertube_search", "YouTube Search", items.isNotEmpty(), elapsedMs, "${items.size} items")
                FeedPageResult(
                    items = items,
                    continuationToken = if (token.isNotBlank()) "search:$token" else "",
                    hasMore = true,
                    source = "youtube_innertube_search",
                    correctedQuery = ytCorrected
                )
            }
        }.getOrElse {
            recordMirrorHealth("youtube_innertube_search", "YouTube Search", false, (System.nanoTime() - startedAt) / 1_000_000L, it.message ?: "err")
            FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_search")
        }
    }

    private fun fetchRelatedVideosInnerTube(
        videoId: String,
        continuation: String = "",
        region: String = "BD"
    ): FeedPageResult {
        val startedAt = System.nanoTime()
        return runCatching {
            val payload = JSONObject().apply {
                if (continuation.isNotBlank()) {
                    put("continuation", continuation)
                } else {
                    put("videoId", videoId)
                }
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB")
                                put("clientVersion", "2.20260201.00.00")
                                put("hl", "en")
                                put("gl", region)
                            }
                        )
                    }
                )
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                )
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAI; CONSENT=YES+cb")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                if (!res.isSuccessful) {
                    recordMirrorHealth("youtube_innertube_next", "Related Videos", false, elapsedMs, "HTTP ${res.code}")
                    return FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_next")
                }
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) return FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_next")
                val root = JSONObject(body)
                val secondary = root.optJSONObject("contents")
                    ?.optJSONObject("twoColumnWatchNextResults")
                    ?.optJSONObject("secondaryResults")
                    ?.optJSONObject("secondaryResults")
                    ?: root
                val items = extractYouTubeVideosFromJson(secondary, maxItems = 25)
                val token = extractContinuationToken(secondary)
                recordMirrorHealth("youtube_innertube_next", "Related Videos", items.isNotEmpty(), elapsedMs, "${items.size} items")
                FeedPageResult(
                    items = items,
                    continuationToken = if (token.isNotBlank()) "next:$token" else "",
                    hasMore = token.isNotBlank() || items.isNotEmpty(),
                    source = "youtube_innertube_next"
                )
            }
        }.getOrElse {
            FeedPageResult(emptyList(), hasMore = false, source = "youtube_innertube_next")
        }
    }

    private fun extractInitialDataJson(html: String): String? {
        val markers = listOf(
            "var ytInitialData = ",
            "window[\"ytInitialData\"] = ",
            "ytInitialData = "
        )
        for (marker in markers) {
            val start = html.indexOf(marker)
            if (start < 0) continue
            val jsonStart = html.indexOf('{', start + marker.length)
            if (jsonStart < 0) continue
            val endScript = html.indexOf(";</script>", jsonStart)
            if (endScript > jsonStart) {
                return html.substring(jsonStart, endScript)
            }
            // Fallback balanced-brace scan
            var depth = 0
            var inString = false
            var escape = false
            for (i in jsonStart until html.length) {
                val c = html[i]
                if (inString) {
                    if (escape) {
                        escape = false
                    } else if (c == '\\') {
                        escape = true
                    } else if (c == '"') {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) return html.substring(jsonStart, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun extractTextFromYouTubeObj(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val content = obj.optString("content")
        if (content.isNotBlank()) return content
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun extractYouTubeVideosFromJson(root: JSONObject, maxItems: Int = 30): List<MediaItem> {
        val results = mutableListOf<MediaItem>()
        val seen = HashSet<String>()

        fun parseStandardVideoRenderer(vr: JSONObject) {
            if (results.size >= maxItems) return
            val id = vr.optString("videoId")
            if (!UrlSecurity.isValidYouTubeId(id) || !seen.add(id)) return
            val title = extractTextFromYouTubeObj(vr.optJSONObject("title"))
            if (title.isBlank()) return
            val channel = extractTextFromYouTubeObj(vr.optJSONObject("ownerText"))
                .ifBlank { extractTextFromYouTubeObj(vr.optJSONObject("longBylineText")) }
                .ifBlank { extractTextFromYouTubeObj(vr.optJSONObject("shortBylineText")) }
                .ifBlank { "YouTube" }
            val durationText = extractTextFromYouTubeObj(vr.optJSONObject("lengthText"))
            val durationSec = parseDurationTextToSec(durationText)
            val viewsText = extractTextFromYouTubeObj(vr.optJSONObject("shortViewCountText"))
                .ifBlank { extractTextFromYouTubeObj(vr.optJSONObject("viewCountText")) }
            val viewsCount = parseViewsTextToLong(
                extractTextFromYouTubeObj(vr.optJSONObject("viewCountText")).ifBlank { viewsText }
            )
            val publishedText = extractTextFromYouTubeObj(vr.optJSONObject("publishedTimeText"))
            val uploadedTs = parseRelativeTimeToEpoch(publishedText)
            val hasReelEndpoint = vr.optJSONObject("navigationEndpoint")?.has("reelWatchEndpoint") == true
            val isShortVideo = hasReelEndpoint ||
                (durationSec in 1L..60L && (title.contains("#short", ignoreCase = true) || durationText.equals("SHORTS", ignoreCase = true)))
            val ownerBadges = vr.optJSONArray("ownerBadges")
            var isVerifiedBadge = false
            if (ownerBadges != null) {
                for (bIdx in 0 until ownerBadges.length()) {
                    val badge = ownerBadges.optJSONObject(bIdx)?.optJSONObject("metadataBadgeRenderer") ?: continue
                    val style = badge.optString("style")
                    val tooltip = badge.optString("tooltip")
                    val iconType = badge.optJSONObject("icon")?.optString("iconType").orEmpty()
                    if (style.contains("VERIFIED", ignoreCase = true) ||
                        tooltip.contains("Verified", ignoreCase = true) ||
                        tooltip.contains("Official Artist", ignoreCase = true) ||
                        iconType.contains("CHECK_CIRCLE", ignoreCase = true)
                    ) {
                        isVerifiedBadge = true
                        break
                    }
                }
            }
            results.add(
                ZoneCatalog.annotateAuthenticity(
                    MediaItem(
                        id = id,
                        title = title,
                        channel = channel,
                        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        durationSec = durationSec,
                        durationText = if (isShortVideo && durationText.isBlank()) "SHORTS" else durationText,
                        viewsText = viewsText,
                        viewsCount = viewsCount,
                        uploadedTimestamp = uploadedTs,
                        source = MediaSource.YOUTUBE,
                        isShort = isShortVideo,
                        isVerifiedChannel = isVerifiedBadge
                    )
                )
            )
        }

        fun parseShortsLockupViewModel(sv: JSONObject) {
            if (results.size >= maxItems) return
            val id = sv.optJSONObject("onTap")
                ?.optJSONObject("innertubeCommand")
                ?.optJSONObject("reelWatchEndpoint")
                ?.optString("videoId")
                .orEmpty()
                .ifBlank {
                    sv.optString("entityId").substringAfter("shorts-shelf-item-", "").take(11)
                }
            if (!UrlSecurity.isValidYouTubeId(id) || !seen.add(id)) return
            val overlay = sv.optJSONObject("overlayMetadata")
            val title = extractTextFromYouTubeObj(overlay?.optJSONObject("primaryText"))
                .ifBlank { sv.optString("accessibilityText").substringBefore(",").trim() }
            if (title.isBlank()) return
            val viewsText = extractTextFromYouTubeObj(overlay?.optJSONObject("secondaryText"))
            val thumbUrl = sv.optJSONObject("thumbnail")
                ?.optJSONArray("sources")
                ?.optJSONObject(0)
                ?.optString("url")
                .orEmpty()
                .ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }
            results.add(
                MediaItem(
                    id = id,
                    title = title,
                    channel = "Shorts",
                    thumbnailUrl = thumbUrl,
                    durationSec = 30L,
                    durationText = "SHORTS",
                    viewsText = viewsText,
                    viewsCount = parseViewsTextToLong(viewsText),
                    uploadedTimestamp = System.currentTimeMillis(),
                    source = MediaSource.YOUTUBE,
                    isShort = true
                )
            )
        }

        fun parseReelItemRenderer(rr: JSONObject) {
            if (results.size >= maxItems) return
            val id = rr.optString("videoId")
            if (!UrlSecurity.isValidYouTubeId(id) || !seen.add(id)) return
            val title = extractTextFromYouTubeObj(rr.optJSONObject("headline"))
            if (title.isBlank()) return
            val viewsText = extractTextFromYouTubeObj(rr.optJSONObject("viewCountText"))
            results.add(
                MediaItem(
                    id = id,
                    title = title,
                    channel = "Shorts",
                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    durationSec = 30L,
                    durationText = "SHORTS",
                    viewsText = viewsText,
                    viewsCount = parseViewsTextToLong(viewsText),
                    uploadedTimestamp = System.currentTimeMillis(),
                    source = MediaSource.YOUTUBE,
                    isShort = true
                )
            )
        }

        fun parseLockupViewModel(lockup: JSONObject) {
            if (results.size >= maxItems) return
            val id = lockup.optString("contentId")
            if (!UrlSecurity.isValidYouTubeId(id) || !seen.add(id)) return
            val meta = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return
            val title = extractTextFromYouTubeObj(meta.optJSONObject("title"))
            if (title.isBlank()) return
            val rows = meta.optJSONObject("metadata")
                ?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")
            val channel = rows?.optJSONObject(0)
                ?.optJSONArray("metadataParts")
                ?.optJSONObject(0)
                ?.optJSONObject("text")
                ?.optString("content")
                .orEmpty()
                .ifBlank { "YouTube" }
            val secondRowParts = rows?.optJSONObject(1)?.optJSONArray("metadataParts")
            val viewsText = secondRowParts?.optJSONObject(0)?.optJSONObject("text")?.optString("content").orEmpty()
            val publishedText = secondRowParts?.optJSONObject(1)?.optJSONObject("text")?.optString("content").orEmpty()
            results.add(
                MediaItem(
                    id = id,
                    title = title,
                    channel = channel,
                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    durationSec = 0L,
                    durationText = "",
                    viewsText = viewsText,
                    viewsCount = parseViewsTextToLong(viewsText),
                    uploadedTimestamp = parseRelativeTimeToEpoch(publishedText),
                    source = MediaSource.YOUTUBE
                )
            )
        }

        val skipNoiseKeys = setOf(
            "shelfRenderer",
            "horizontalCardListRenderer",
            "adSlotRenderer",
            "promotedSparklesWebRenderer",
            "promotedSparklesTextSearchRenderer",
            "searchPyvRenderer",
            "secondaryResults",
            "merchandiseShelfRenderer",
            "clarificationRenderer",
            "showingResultsForRenderer",
            "didYouMeanRenderer",
            "channelRenderer",
            "playlistRenderer",
            "radioRenderer"
        )

        fun walk(node: Any?, depth: Int, skipShelves: Boolean) {
            if (node == null || depth > 24 || results.size >= maxItems) return
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("videoRenderer")?.let { parseStandardVideoRenderer(it) }
                    node.optJSONObject("compactVideoRenderer")?.let { parseStandardVideoRenderer(it) }
                    node.optJSONObject("gridVideoRenderer")?.let { parseStandardVideoRenderer(it) }
                    node.optJSONObject("lockupViewModel")?.let { parseLockupViewModel(it) }
                    node.optJSONObject("shortsLockupViewModel")?.let { parseShortsLockupViewModel(it) }
                    node.optJSONObject("reelItemRenderer")?.let { parseReelItemRenderer(it) }
                    val keys = node.keys()
                    while (keys.hasNext() && results.size < maxItems) {
                        val k = keys.next()
                        if (k == "videoRenderer" || k == "compactVideoRenderer" || k == "gridVideoRenderer" || k == "lockupViewModel" || k == "shortsLockupViewModel" || k == "reelItemRenderer") {
                            continue
                        }
                        if (skipShelves && k in skipNoiseKeys) {
                            continue
                        }
                        walk(node.opt(k), depth + 1, skipShelves)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (results.size >= maxItems) break
                        walk(node.opt(i), depth + 1, skipShelves)
                    }
                }
            }
        }

        // For search responses, start strictly inside primaryContents so sidebar & "People also watched" shelves never pollute results
        val primaryContents = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnSearchResultsRenderer")
            ?.optJSONObject("primaryContents")
        if (primaryContents != null) {
            walk(primaryContents, 0, skipShelves = true)
            if (results.isEmpty()) {
                walk(primaryContents, 0, skipShelves = false)
            }
        } else {
            walk(root, 0, skipShelves = true)
            if (results.isEmpty()) {
                walk(root, 0, skipShelves = false)
            }
        }
        return results
    }

    private fun extractVideoId(input: String): String? {
        if (UrlSecurity.isValidYouTubeId(input)) return input
        val vIdx = input.indexOf("v=")
        if (vIdx >= 0) {
            val candidate = input.substring(vIdx + 2).substringBefore("&")
            if (UrlSecurity.isValidYouTubeId(candidate)) return candidate
        }
        return null
    }

    companion object {
        const val DEFAULT_CLOUD_ORIGIN = "https://trick-a4if.vercel.app"
        const val STREAM_CACHE_TTL_MS = 20 * 60 * 1000L

        fun sanitizeCloudflareWorkerUrl(raw: String): String {
            val trimmed = raw.trim().take(256)
            if (trimmed.isEmpty()) return ""
            val normalizedInput = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            return runCatching {
                val uri = java.net.URI(normalizedInput)
                if (!uri.scheme.equals("https", ignoreCase = true)) return ""
                val host = uri.host?.lowercase().orEmpty()
                if (host.isBlank() || !host.contains('.')) return ""
                if (
                    host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "0.0.0.0" ||
                    host == "::1" ||
                    host.endsWith(".local") ||
                    host.endsWith(".internal") ||
                    Regex("^10\\.").containsMatchIn(host) ||
                    Regex("^192\\.168\\.").containsMatchIn(host) ||
                    Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host) ||
                    Regex("^169\\.254\\.").containsMatchIn(host)
                ) {
                    return ""
                }
                val portPart = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
                "https://$host$portPart"
            }.getOrDefault("")
        }

        fun parseDurationTextToSec(text: String): Long {
            val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                1 -> parts[0]
                else -> 0L
            }
        }

        fun parseViewsTextToLong(text: String): Long {
            val cleaned = text.lowercase().replace(",", "").replace("views", "").trim()
            if (cleaned.isBlank()) return 0L
            val num = Regex("[0-9]+(?:\\.[0-9]+)?").find(cleaned)?.value?.toDoubleOrNull() ?: return 0L
            return when {
                cleaned.contains("b") -> (num * 1_000_000_000).toLong()
                cleaned.contains("m") -> (num * 1_000_000).toLong()
                cleaned.contains("k") -> (num * 1_000).toLong()
                else -> num.toLong()
            }
        }

        fun parseRelativeTimeToEpoch(text: String): Long {
            val lower = text.lowercase()
            val num = Regex("\\d+").find(lower)?.value?.toLongOrNull() ?: return 0L
            val now = System.currentTimeMillis()
            val unitMs = when {
                lower.contains("second") -> 1_000L
                lower.contains("minute") -> 60_000L
                lower.contains("hour") -> 3_600_000L
                lower.contains("day") -> 86_400_000L
                lower.contains("week") -> 604_800_000L
                lower.contains("month") -> 2_592_000_000L
                lower.contains("year") -> 31_536_000_000L
                else -> return 0L
            }
            return (now - num * unitMs).coerceAtLeast(1L)
        }

        fun formatDuration(sec: Long): String {
            if (sec <= 0L) return ""
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            return if (h > 0) {
                "%d:%02d:%02d".format(h, m, s)
            } else {
                "%d:%02d".format(m, s)
            }
        }

        fun formatViews(views: Long): String {
            return when {
                views >= 1_000_000 -> "%.1fM views".format(views / 1_000_000.0)
                views >= 1_000 -> "%.1fK views".format(views / 1_000.0)
                else -> "$views views"
            }
        }

        fun scoreVideoCandidateForSmoothing(
            cand: StreamCandidate,
            maxPreferredHeightPx: Int = 1080,
            preferSmooth1080p: Boolean = true
        ): Int {
            val cap = maxPreferredHeightPx.coerceIn(360, 1080)
            val h = cand.heightPx.coerceAtLeast(144)
            val heightPenalty = if (h > cap) {
                5000 + (h - cap)
            } else {
                cap - h
            }
            val cleanMime = cand.mimeType.lowercase()
            val isHls = cleanMime.contains("mpegurl") || cand.url.contains(".m3u8", ignoreCase = true)
            val mp4Bonus = if (preferSmooth1080p && !isHls && cleanMime.contains("video/mp4")) -120 else 0
            val fpsBonus = if (preferSmooth1080p && h in 720..cap && cand.fps >= 48) -180 else 0
            val bitrateBonus = if (preferSmooth1080p && cand.bitrate in 500_000..8_500_000) -40 else 0
            return heightPenalty + mp4Bonus + fpsBonus + bitrateBonus
        }

        fun formatSize(bytes: Long): String {
            return when {
                bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
                bytes >= 1_024 -> "%.1f KB".format(bytes / 1_024.0)
                else -> "$bytes B"
            }
        }
    }
}
