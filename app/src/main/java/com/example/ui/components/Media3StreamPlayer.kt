package com.example.ui.components

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.service.PrewarmedVideoHeadCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.MediaItem
import com.example.model.VideoQualityMode
import com.example.util.Batch1AspectMode
import com.example.util.Batch1PlayerStore
import com.example.util.StereoBalanceMonoAudioProcessor
import com.example.util.FaceGenderBlurEngine
import com.example.util.FaceScanResult
import com.example.util.PlayerLayoutUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.util.concurrent.TimeUnit

private val sharedMedia3OkHttpClient: OkHttpClient by lazy {
    val dispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 8
    }
    OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@OptIn(UnstableApi::class)
private class PrewarmedHeadDataSource(
    private val videoId: String,
    private val upstreamFactory: DataSource.Factory
) : DataSource {
    private val upstream: DataSource = upstreamFactory.createDataSource()
    private var openedUri: Uri? = null
    private var headBytes: ByteArray? = null
    private var headPos: Int = 0
    private var remainingRequested: Long = C.LENGTH_UNSET.toLong()
    private var currentDataSpec: DataSpec? = null
    private var upstreamOpened: Boolean = false
    private var totalKnownLength: Long = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        openedUri = dataSpec.uri
        upstreamOpened = false
        headBytes = null
        headPos = 0
        totalKnownLength = C.LENGTH_UNSET.toLong()
        remainingRequested = dataSpec.length

        val reqUrl = dataSpec.uri.toString()
        val cached = PrewarmedVideoHeadCache.get(videoId)
        val preload = cached?.preload
        if (
            cached != null &&
            !cached.isHls &&
            cached.url == reqUrl &&
            preload != null &&
            preload.headBytes.isNotEmpty() &&
            dataSpec.position in 0L until preload.headBytes.size.toLong()
        ) {
            headBytes = preload.headBytes
            headPos = dataSpec.position.toInt()
            totalKnownLength = preload.totalSize
            return if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else if (totalKnownLength > 0L) {
                (totalKnownLength - dataSpec.position).coerceAtLeast(0L)
            } else {
                C.LENGTH_UNSET.toLong()
            }
        }

        upstreamOpened = true
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remainingRequested == 0L) return C.RESULT_END_OF_INPUT
        val cachedHead = headBytes
        if (cachedHead != null && headPos < cachedHead.size) {
            val avail = cachedHead.size - headPos
            val maxByReq = if (remainingRequested != C.LENGTH_UNSET.toLong()) {
                minOf(length.toLong(), remainingRequested).toInt()
            } else {
                length
            }
            val toCopy = minOf(avail, maxByReq)
            System.arraycopy(cachedHead, headPos, buffer, offset, toCopy)
            headPos += toCopy
            if (remainingRequested != C.LENGTH_UNSET.toLong()) {
                remainingRequested = (remainingRequested - toCopy).coerceAtLeast(0L)
            }
            return toCopy
        }
        if (!upstreamOpened) {
            val nextPos = headPos.toLong()
            if (totalKnownLength > 0L && nextPos >= totalKnownLength) {
                return C.RESULT_END_OF_INPUT
            }
            val spec = currentDataSpec ?: return C.RESULT_END_OF_INPUT
            val chainSpec = spec.buildUpon()
                .setPosition(nextPos)
                .setLength(remainingRequested)
                .build()
            upstreamOpened = true
            upstream.open(chainSpec)
        }
        val readCount = upstream.read(buffer, offset, length)
        if (readCount > 0 && remainingRequested != C.LENGTH_UNSET.toLong()) {
            remainingRequested = (remainingRequested - readCount).coerceAtLeast(0L)
        }
        return readCount
    }

    override fun getUri(): Uri? = if (upstreamOpened) upstream.uri ?: openedUri else openedUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        if (upstreamOpened) upstream.responseHeaders else emptyMap()

    override fun close() {
        headBytes = null
        currentDataSpec = null
        openedUri = null
        if (upstreamOpened) {
            upstreamOpened = false
            upstream.close()
        }
    }
}

internal enum class AdaptiveNetworkTier(val label: String) {
    FAST_WIFI("WIFI"),
    GOOD_4G("4G"),
    CONSTRAINED("3G"),
    SLOW_DATA("2G")
}

internal data class AdaptiveNetworkProfile(
    val tier: AdaptiveNetworkTier,
    val displayLabel: String,
    val initialBitrateBps: Long,
    val maxWidth: Int,
    val maxHeight: Int,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferMs: Int,
    val minDurationForQualityIncreaseMs: Int,
    val maxDurationForQualityDecreaseMs: Int,
    val bandwidthFraction: Float
)

internal fun resolveAdaptiveNetworkProfile(context: Context): AdaptiveNetworkProfile {
    val cm = runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
    val net = cm?.activeNetwork
    val caps = net?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
    val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
    val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    val isUnmetered = caps == null ||
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

    val tier = when {
        isUnmetered && (downKbps <= 0 || downKbps >= 6_000) -> AdaptiveNetworkTier.FAST_WIFI
        downKbps >= 10_000 -> AdaptiveNetworkTier.FAST_WIFI
        downKbps >= 3_000 || (isCellular && downKbps <= 0) -> AdaptiveNetworkTier.GOOD_4G
        downKbps >= 1_000 -> AdaptiveNetworkTier.CONSTRAINED
        downKbps > 0 -> AdaptiveNetworkTier.SLOW_DATA
        else -> AdaptiveNetworkTier.FAST_WIFI
    }
    val displayLabel = when {
        tier == AdaptiveNetworkTier.FAST_WIFI && isCellular && downKbps >= 15_000 -> "5G"
        else -> tier.label
    }

    return when (tier) {
        AdaptiveNetworkTier.FAST_WIFI -> AdaptiveNetworkProfile(
            tier = tier,
            displayLabel = displayLabel,
            initialBitrateBps = 2_800_000L,
            maxWidth = 1920,
            maxHeight = 1080,
            minBufferMs = 8_000,
            maxBufferMs = 40_000,
            bufferForPlaybackMs = 120,
            bufferForPlaybackAfterRebufferMs = 500,
            backBufferMs = 6_000,
            minDurationForQualityIncreaseMs = 4_000,
            maxDurationForQualityDecreaseMs = 12_000,
            bandwidthFraction = 0.78f
        )
        AdaptiveNetworkTier.GOOD_4G -> AdaptiveNetworkProfile(
            tier = tier,
            displayLabel = displayLabel,
            initialBitrateBps = 1_200_000L,
            maxWidth = 1280,
            maxHeight = 720,
            minBufferMs = 7_000,
            maxBufferMs = 30_000,
            bufferForPlaybackMs = 220,
            bufferForPlaybackAfterRebufferMs = 900,
            backBufferMs = 6_000,
            minDurationForQualityIncreaseMs = 6_000,
            maxDurationForQualityDecreaseMs = 10_000,
            bandwidthFraction = 0.72f
        )
        AdaptiveNetworkTier.CONSTRAINED -> AdaptiveNetworkProfile(
            tier = tier,
            displayLabel = displayLabel,
            initialBitrateBps = 550_000L,
            maxWidth = 854,
            maxHeight = 480,
            minBufferMs = 6_000,
            maxBufferMs = 24_000,
            bufferForPlaybackMs = 350,
            bufferForPlaybackAfterRebufferMs = 1_400,
            backBufferMs = 5_000,
            minDurationForQualityIncreaseMs = 9_000,
            maxDurationForQualityDecreaseMs = 8_000,
            bandwidthFraction = 0.65f
        )
        AdaptiveNetworkTier.SLOW_DATA -> AdaptiveNetworkProfile(
            tier = tier,
            displayLabel = displayLabel,
            initialBitrateBps = 280_000L,
            maxWidth = 640,
            maxHeight = 360,
            minBufferMs = 5_000,
            maxBufferMs = 18_000,
            bufferForPlaybackMs = 600,
            bufferForPlaybackAfterRebufferMs = 2_000,
            backBufferMs = 4_000,
            minDurationForQualityIncreaseMs = 12_000,
            maxDurationForQualityDecreaseMs = 6_000,
            bandwidthFraction = 0.58f
        )
    }
}

internal fun isMedia3PreferredStream(url: String, mimeType: String?): Boolean {
    val low = url.lowercase()
    val mime = mimeType.orEmpty().lowercase()
    return low.contains(".m3u8") ||
        low.contains("mpegurl") ||
        low.contains("/hls/") ||
        low.contains(".mpd") ||
        low.contains("dash+xml") ||
        mime.contains("mpegurl") ||
        mime.contains("dash") ||
        mime.contains("webm") ||
        mime.contains("vp9") ||
        mime.contains("vp09") ||
        mime.contains("av01") ||
        low.contains("mime=video%2fwebm") ||
        low.contains("itag=248") ||
        low.contains("itag=247") ||
        low.contains("itag=244") ||
        low.contains("itag=243")
}

private fun mapMedia3ErrorMessage(error: PlaybackException): String {
    val causeMsg = error.cause?.message.orEmpty().lowercase()
    return when {
        causeMsg.contains("403") || causeMsg.contains("410") || error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "Stream link expired or restricted (HTTP 403/410) — retrying fresh stream…"
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
            "Network timeout while loading video stream. Check connection or tap Retry."
        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ->
            "Device decoder does not support this video codec (VP9/AV1) — switching source…"
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "Manifest or container parse error — trying next mirror…"
        error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ->
            "Live stream window drifted — reconnecting live edge…"
        else -> "Playback error (${error.errorCodeName}) — tap Retry Stream."
    }
}

/**
 * Modern AndroidX Media3 / ExoPlayer engine for HLS (.m3u8), DASH (.mpd),
 * fMP4 / WebM / VP9 / AV1 streams, and synchronized Adaptive HD Video+Audio merging.
 */
@OptIn(UnstableApi::class)
@Composable
fun Media3StreamPlayer(
    media: MediaItem,
    streamUrl: String,
    fallbackStreamUrls: List<String> = emptyList(),
    adaptiveAudioUrl: String? = null,
    userAgent: String = "",
    playbackSpeed: Float = 1f,
    volumeFraction: Float = 1f,
    vocalFilterEnabled: Boolean = false,
    loudnessNormalize: Boolean = false,
    slowedReverb: Boolean = false,
    manualBassStrength: Int = 0,
    manualVocalBoostMb: Int = 0,
    smoothFade: Boolean = false,
    stereoBalance: Float = 0f,
    monoOutput: Boolean = false,
    pitchLockEnabled: Boolean = true,
    rumbleCutHz: Int = 0,
    hideHud: Boolean = false,
    fillCrop: Boolean = false,
    aspectMode: Batch1AspectMode = Batch1AspectMode.FIT,
    skipSilenceEnabled: Boolean = false,
    videoBrightness: Float = 1f,
    videoContrast: Float = 1f,
    videoSaturation: Float = 1f,
    startPositionMs: Long = media.startPositionMs,
    seekCommand: Pair<Long, Int>? = null,
    seekMsCommand: Pair<Long, Long>? = null,
    externalPlayPauseToggleTick: Long = 0L,
    enableFaceBlurScan: Boolean = false,
    blurWomenEnabled: Boolean = false,
    blurMenEnabled: Boolean = false,
    faceScanIntervalMs: Long = 220L,
    videoQualityMode: VideoQualityMode = VideoQualityMode.AUTO_SMART,
    autoRecoverResolution: Boolean = true,
    isResolutionLocked: Boolean = false,
    forcePausedByShield: Boolean = false,
    onActiveVideoHeightChanged: (Int) -> Unit = {},
    onQualityUpgraded: (String) -> Unit = {},
    onCaptureAiFrame: ((Bitmap) -> Unit)? = null,
    onFaceScanResult: (FaceScanResult) -> Unit = {},
    onSurfaceHostViewChanged: (View?) -> Unit = {},
    onTimeUpdate: (Int) -> Unit = {},
    onPlayStateChanged: (Boolean) -> Unit = {},
    onPreparedChanged: (Boolean) -> Unit = {},
    onVideoSizeChanged: (Int, Int) -> Unit = { _, _ -> },
    onEnded: () -> Unit = {},
    onError: (String, Long) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val latestOnTimeUpdate by rememberUpdatedState(onTimeUpdate)
    val latestOnPlayStateChanged by rememberUpdatedState(onPlayStateChanged)
    val latestOnPreparedChanged by rememberUpdatedState(onPreparedChanged)
    val latestOnVideoSizeChanged by rememberUpdatedState(onVideoSizeChanged)
    val latestOnActiveVideoHeightChanged by rememberUpdatedState(onActiveVideoHeightChanged)
    val latestOnQualityUpgraded by rememberUpdatedState(onQualityUpgraded)
    val latestOnCaptureAiFrame by rememberUpdatedState(onCaptureAiFrame)
    val latestOnFaceScanResult by rememberUpdatedState(onFaceScanResult)
    val latestOnSurfaceHostViewChanged by rememberUpdatedState(onSurfaceHostViewChanged)
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnError by rememberUpdatedState(onError)
    val latestFaceScanIntervalMs by rememberUpdatedState(faceScanIntervalMs)

    val candidateUrls = remember(media.id, streamUrl, fallbackStreamUrls) {
        buildList {
            if (streamUrl.isNotBlank()) add(streamUrl)
            fallbackStreamUrls.forEach { url ->
                if (url.startsWith("https://") && url != streamUrl && !contains(url)) add(url)
            }
        }.take(5)
    }
    var activeCandidateIdx by remember(media.id, streamUrl) { mutableIntStateOf(0) }
    val activeStreamUrl = candidateUrls.getOrElse(activeCandidateIdx) { streamUrl }
    var candidateResumeMs by remember(media.id, streamUrl) { mutableStateOf(startPositionMs) }

    var isBuffering by remember(media.id, activeStreamUrl) { mutableStateOf(true) }
    var isPrepared by remember(media.id, activeStreamUrl) { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember(media.id) { mutableStateOf(false) }
    var activeBadge by remember(media.id, activeStreamUrl) { mutableStateOf("EXO") }
    var lastReportedPosMs by remember(media.id, streamUrl) { mutableStateOf(startPositionMs) }
    var liveRecoveredOnce by remember(media.id, activeStreamUrl) { mutableStateOf(false) }
    var videoWidthPx by remember(media.id, streamUrl) { mutableIntStateOf(0) }
    var videoHeightPx by remember(media.id, streamUrl) { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val faceBlurEngine = remember(appContext, enableFaceBlurScan) {
        if (enableFaceBlurScan) FaceGenderBlurEngine(appContext) else null
    }
    DisposableEffect(faceBlurEngine) {
        onDispose { faceBlurEngine?.close() }
    }

    val pcmBalanceMonoProcessor = remember(media.id, activeStreamUrl, adaptiveAudioUrl) {
        StereoBalanceMonoAudioProcessor()
    }

    val networkProfile = remember(context, media.id, activeStreamUrl) {
        resolveAdaptiveNetworkProfile(context)
    }

    val playerBundle = remember(context, media.id, activeStreamUrl, adaptiveAudioUrl) {
        val net = networkProfile
        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(net.initialBitrateBps)
            .build()
        val trackSelectionFactory = AdaptiveTrackSelection.Factory(
            net.minDurationForQualityIncreaseMs,
            net.maxDurationForQualityDecreaseMs,
            AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
            net.bandwidthFraction
        )
        val trackSelector = DefaultTrackSelector(context, trackSelectionFactory).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(net.maxWidth, net.maxHeight)
                    .setForceHighestSupportedBitrate(false)
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowVideoNonSeamlessAdaptiveness(true)
            )
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                net.minBufferMs,
                net.maxBufferMs,
                net.bufferForPlaybackMs,
                net.bufferForPlaybackAfterRebufferMs
            )
            .setBackBuffer(net.backBufferMs, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val effectiveUa = userAgent.ifBlank {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        }
        val okHttpFactory = OkHttpDataSource.Factory(sharedMedia3OkHttpClient)
            .setUserAgent(effectiveUa)
            .apply {
                if (effectiveUa.contains("Mozilla/", ignoreCase = true)) {
                    setDefaultRequestProperties(
                        mapOf(
                            "Origin" to "https://www.youtube.com",
                            "Referer" to "https://www.youtube.com/"
                        )
                    )
                }
            }
        val dataSourceFactory = DataSource.Factory {
            PrewarmedHeadDataSource(media.id, okHttpFactory)
        }

        val lowUrl = activeStreamUrl.lowercase()
        val mimeHint = media.mimeType.orEmpty().lowercase()
        val isHls = lowUrl.contains(".m3u8") || lowUrl.contains("mpegurl") || mimeHint.contains("mpegurl")
        val isDash = lowUrl.contains(".mpd") || lowUrl.contains("dash+xml") || mimeHint.contains("dash")
        val hasMergedAudio = !isHls && !isDash && !adaptiveAudioUrl.isNullOrBlank() && adaptiveAudioUrl != activeStreamUrl

        activeBadge = when {
            isHls -> "HLS ABR"
            isDash -> "DASH HD"
            hasMergedAudio -> "HD MERGE"
            else -> "EXO"
        }

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(pcmBalanceMonoProcessor))
                    .build()
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            setEnableDecoderFallback(true)
        }

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setBandwidthMeter(bandwidthMeter)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        val uri = Uri.parse(activeStreamUrl)
        val mediaSource = when {
            isHls -> HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(
                    Media3Item.Builder()
                        .setUri(uri)
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build()
                )
            isDash -> DashMediaSource.Factory(dataSourceFactory)
                .createMediaSource(
                    Media3Item.Builder()
                        .setUri(uri)
                        .setMimeType(MimeTypes.APPLICATION_MPD)
                        .build()
                )
            hasMergedAudio -> {
                val videoSrc = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(Media3Item.fromUri(uri))
                val audioSrc = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(Media3Item.fromUri(Uri.parse(adaptiveAudioUrl)))
                MergingMediaSource(true, true, videoSrc, audioSrc)
            }
            else -> ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(Media3Item.fromUri(uri))
        }

        player.setMediaSource(mediaSource)
        val initialSeek = candidateResumeMs.coerceAtLeast(startPositionMs)
        if (initialSeek > 1_500L) {
            player.seekTo(initialSeek)
        }
        player.playWhenReady = !forcePausedByShield
        player.prepare()
        Triple(player, trackSelector, bandwidthMeter)
    }
    val exoPlayer = playerBundle.first
    val activeTrackSelector = playerBundle.second
    val activeBandwidthMeter = playerBundle.third

    LaunchedEffect(exoPlayer, playbackSpeed, pitchLockEnabled) {
        val spd = playbackSpeed.coerceIn(0.25f, 3.0f)
        val pitch = if (pitchLockEnabled) 1.0f else spd.coerceIn(0.5f, 2.0f)
        exoPlayer.playbackParameters = androidx.media3.common.PlaybackParameters(spd, pitch)
    }

    LaunchedEffect(exoPlayer, volumeFraction, smoothFade, isPrepared) {
        val target = volumeFraction.coerceIn(0f, 1f)
        if (smoothFade && isPrepared && target > 0.05f) {
            val steps = 10
            for (i in 1..steps) {
                exoPlayer.volume = target * (i.toFloat() / steps.toFloat())
                delay(50L)
            }
        } else {
            exoPlayer.volume = target
        }
    }

    LaunchedEffect(pcmBalanceMonoProcessor, stereoBalance, monoOutput, rumbleCutHz) {
        pcmBalanceMonoProcessor.setStereoBalance(stereoBalance)
        pcmBalanceMonoProcessor.setMonoEnabled(monoOutput)
        pcmBalanceMonoProcessor.setRumbleCutHz(rumbleCutHz)
    }

    LaunchedEffect(exoPlayer, skipSilenceEnabled) {
        exoPlayer.skipSilenceEnabled = skipSilenceEnabled
    }

    // Real Android DynamicsProcessing (API 28+) or LoudnessEnhancer fallback for Auto Loudness Normalization
    DisposableEffect(exoPlayer, loudnessNormalize) {
        var dp: DynamicsProcessing? = null
        var le: LoudnessEnhancer? = null
        if (loudnessNormalize && exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            val sid = exoPlayer.audioSessionId
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val cfg = DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2,
                        false,
                        0,
                        true,
                        1,
                        false,
                        0,
                        true
                    ).build()
                    dp = DynamicsProcessing(0, sid, cfg).apply {
                        val mbc = DynamicsProcessing.MbcBand(true, 20000f, 2f, 20f, 6.0f, -24f, 6f, 0f, -80f, 1f, 3.5f)
                        setMbcBandAllChannelsTo(0, mbc)
                        setLimiterAllChannelsTo(
                            DynamicsProcessing.Limiter(true, true, 0, 5f, 120f, 10f, -1.5f, 0f)
                        )
                        enabled = true
                    }
                }
            } else {
                runCatching {
                    le = LoudnessEnhancer(sid).apply {
                        setTargetGain(320)
                        enabled = true
                    }
                }
            }
        }
        onDispose {
            runCatching { dp?.release() }
            runCatching { le?.release() }
        }
    }

    // Real Android BassBoost & PresetReverb (Slowed + Reverb mode)
    DisposableEffect(exoPlayer, manualBassStrength, slowedReverb) {
        var bass: BassBoost? = null
        var reverb: PresetReverb? = null
        val sid = exoPlayer.audioSessionId
        if (sid != C.AUDIO_SESSION_ID_UNSET) {
            if (manualBassStrength > 0) {
                runCatching {
                    bass = BassBoost(0, sid).apply {
                        setStrength(manualBassStrength.coerceIn(0, 1000).toShort())
                        enabled = true
                    }
                }
            }
            if (slowedReverb) {
                runCatching {
                    reverb = PresetReverb(0, sid).apply {
                        preset = PresetReverb.PRESET_LARGEHALL
                        enabled = true
                    }
                }
            }
        }
        onDispose {
            runCatching { bass?.release() }
            runCatching { reverb?.release() }
        }
    }

    // Real Android Equalizer vocal-clarity / instrumental-attenuation filter (Islamic Mode + Manual Vocal Clarity)
    DisposableEffect(exoPlayer, vocalFilterEnabled, manualVocalBoostMb) {
        var eq: Equalizer? = null
        if ((vocalFilterEnabled || manualVocalBoostMb != 0) && exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            runCatching {
                eq = Equalizer(0, exoPlayer.audioSessionId).apply {
                    val bands = numberOfBands.toInt()
                    val minMb = bandLevelRange[0].toInt()
                    val maxMb = bandLevelRange[1].toInt()
                    for (b in 0 until bands) {
                        val freqHz = getCenterFreq(b.toShort()) / 1000
                        var targetMb = 0
                        if (vocalFilterEnabled) {
                            targetMb += when {
                                freqHz < 220 -> (minMb * 0.65f).toInt()
                                freqHz in 800..2800 -> (maxMb * 0.35f).toInt()
                                freqHz > 5000 -> (minMb * 0.55f).toInt()
                                else -> 0
                            }
                        }
                        if (manualVocalBoostMb != 0 && freqHz in 1000..3600) {
                            targetMb += manualVocalBoostMb
                        }
                        setBandLevel(b.toShort(), targetMb.coerceIn(minMb, maxMb).toShort())
                    }
                    enabled = true
                }
            }
        }
        onDispose {
            runCatching { eq?.release() }
        }
    }

    LaunchedEffect(exoPlayer, seekCommand) {
        val targetSec = seekCommand?.second ?: return@LaunchedEffect
        exoPlayer.seekTo((targetSec.coerceAtLeast(0)) * 1000L)
    }

    LaunchedEffect(exoPlayer, seekMsCommand) {
        val targetMs = seekMsCommand?.second ?: return@LaunchedEffect
        exoPlayer.seekTo(targetMs.coerceAtLeast(0L))
    }

    LaunchedEffect(exoPlayer, externalPlayPauseToggleTick) {
        if (externalPlayPauseToggleTick <= 0L) return@LaunchedEffect
        if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
            exoPlayer.pause()
        } else if (!forcePausedByShield) {
            exoPlayer.play()
        }
    }

    LaunchedEffect(exoPlayer, forcePausedByShield, volumeFraction) {
        if (forcePausedByShield) {
            exoPlayer.volume = 0f
            exoPlayer.pause()
        } else {
            exoPlayer.volume = volumeFraction.coerceIn(0f, 1f)
        }
    }

    // Smart Resolution Picker & 8s Auto-Upgrade Recovery Loop
    LaunchedEffect(
        exoPlayer,
        activeTrackSelector,
        activeBandwidthMeter,
        videoQualityMode,
        autoRecoverResolution,
        isResolutionLocked,
        isPrepared
    ) {
        val maxH = when (videoQualityMode) {
            VideoQualityMode.AUTO_SMART -> 1080
            else -> videoQualityMode.maxHeightPx
        }
        val maxW = when (maxH) {
            1080 -> 1920
            720 -> 1280
            480 -> 854
            else -> 640
        }
        val minH = if (isResolutionLocked && videoQualityMode != VideoQualityMode.AUTO_SMART) {
            (maxH * 0.85f).toInt()
        } else {
            0
        }
        val minW = if (minH > 0) (maxW * 0.85f).toInt() else 0

        runCatching {
            activeTrackSelector.setParameters(
                activeTrackSelector.buildUponParameters()
                    .setMaxVideoSize(maxW, maxH)
                    .setMinVideoSize(minW, minH)
                    .setForceHighestSupportedBitrate(isResolutionLocked && videoQualityMode == VideoQualityMode.P1080)
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowVideoNonSeamlessAdaptiveness(true)
            )
        }

        if (videoQualityMode != VideoQualityMode.AUTO_SMART || !autoRecoverResolution || isResolutionLocked) {
            return@LaunchedEffect
        }

        var lastUpgradeNoticeTier = 0
        while (true) {
            delay(8_000L)
            if (!isPrepared || !exoPlayer.isPlaying) continue
            val bitrateBps = activeBandwidthMeter.bitrateEstimate
            val bufferedMs = (exoPlayer.bufferedPosition - exoPlayer.currentPosition).coerceAtLeast(0L)
            val currentH = videoHeightPx
            if (bitrateBps >= 3_800_000L && bufferedMs >= 6_000L && currentH in 1 until 900) {
                runCatching {
                    activeTrackSelector.setParameters(
                        activeTrackSelector.buildUponParameters()
                            .setMaxVideoSize(1920, 1080)
                            .setMinVideoSize(0, 0)
                            .setForceHighestSupportedBitrate(true)
                    )
                }
                if (lastUpgradeNoticeTier < 1080) {
                    lastUpgradeNoticeTier = 1080
                    latestOnQualityUpgraded("Upgraded to 1080p")
                }
            } else if (bitrateBps >= 1_800_000L && bufferedMs >= 5_000L && currentH in 1 until 600) {
                runCatching {
                    activeTrackSelector.setParameters(
                        activeTrackSelector.buildUponParameters()
                            .setMaxVideoSize(1280, 720)
                            .setMinVideoSize(0, 0)
                            .setForceHighestSupportedBitrate(false)
                    )
                }
                if (lastUpgradeNoticeTier < 720) {
                    lastUpgradeNoticeTier = 720
                    latestOnQualityUpgraded("Upgraded to 720p")
                }
            }
        }
    }

    // One-shot live frame capture (~3.5s after playback starts) for Layer-2 AI Content Shield
    LaunchedEffect(media.id, streamUrl, isPrepared) {
        val callback = latestOnCaptureAiFrame ?: return@LaunchedEffect
        if (!isPrepared || forcePausedByShield) return@LaunchedEffect
        delay(3_500L)
        val tv = textureViewRef ?: return@LaunchedEffect
        if (!tv.isAvailable || tv.width <= 32 || tv.height <= 32) return@LaunchedEffect
        val targetW = 360.coerceAtMost(tv.width)
        val targetH = ((tv.height.toFloat() / tv.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(120, 360)
        val captured = runCatching { tv.getBitmap(targetW, targetH) }.getOrNull()
        if (captured != null) {
            callback(captured)
        }
    }

    LaunchedEffect(
        media.id,
        streamUrl,
        isPrepared,
        enableFaceBlurScan,
        blurWomenEnabled,
        blurMenEnabled,
        faceBlurEngine
    ) {
        val engine = faceBlurEngine
        if (!enableFaceBlurScan || engine == null || !isPrepared || (!blurWomenEnabled && !blurMenEnabled)) {
            engine?.reset()
            latestOnFaceScanResult(FaceScanResult())
            return@LaunchedEffect
        }
        while (true) {
            val tv = textureViewRef
            if (tv == null || !tv.isAvailable || tv.width <= 32 || tv.height <= 32) {
                delay(100L)
                continue
            }
            val (sampleW, sampleH) = FaceGenderBlurEngine.computeAspectPreservingSampleSize(
                viewWidth = tv.width,
                viewHeight = tv.height
            )
            val frame = runCatching { tv.getBitmap(sampleW, sampleH) }.getOrNull()
            if (frame != null) {
                val scanResult = try {
                    withContext(Dispatchers.Default) {
                        engine.analyzeFrame(
                            frame = frame,
                            isWomenBlurEnabled = blurWomenEnabled,
                            isMenBlurEnabled = blurMenEnabled
                        )
                    }
                } finally {
                    if (!frame.isRecycled) frame.recycle()
                }
                latestOnFaceScanResult(scanResult)
            }
            delay(latestFaceScanIntervalMs.coerceIn(100L, 650L))
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        isPrepared = true
                        latestOnPreparedChanged(true)
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        latestOnPlayStateChanged(false)
                        latestOnEnded()
                    }
                    else -> Unit
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                latestOnPlayStateChanged(isPlaying)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidthPx = videoSize.width
                    videoHeightPx = videoSize.height
                    latestOnVideoSizeChanged(videoSize.width, videoSize.height)
                    latestOnActiveVideoHeightChanged(videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && !liveRecoveredOnce) {
                    liveRecoveredOnce = true
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    return
                }
                PrewarmedVideoHeadCache.invalidate(media.id)
                val resumePos = exoPlayer.currentPosition.coerceAtLeast(lastReportedPosMs)
                if (activeCandidateIdx + 1 < candidateUrls.size) {
                    candidateResumeMs = resumePos
                    activeCandidateIdx += 1
                    return
                }
                isBuffering = false
                latestOnError(mapMedia3ErrorMessage(error), resumePos)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            lastReportedPosMs = posMs
            latestOnTimeUpdate((posMs / 1000L).toInt())
            delay(1000L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim)
            .testTag("media3_exoplayer_container")
    ) {
        val hasColorTuning = kotlin.math.abs(videoBrightness - 1f) > 0.01f ||
            kotlin.math.abs(videoContrast - 1f) > 0.01f ||
            kotlin.math.abs(videoSaturation - 1f) > 0.01f
        val effectiveFillCrop = fillCrop || aspectMode == Batch1AspectMode.FILL || aspectMode == Batch1AspectMode.ZOOM
        val useTextureSurface = enableFaceBlurScan || hasColorTuning

        DisposableEffect(Unit) {
            onDispose { latestOnSurfaceHostViewChanged(null) }
        }

        if (useTextureSurface) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .testTag("media3_texture_blur_surface"),
                contentAlignment = Alignment.Center
            ) {
                val effW = if (aspectMode == Batch1AspectMode.RATIO_16_9) 16 else videoWidthPx
                val effH = if (aspectMode == Batch1AspectMode.RATIO_16_9) 9 else videoHeightPx
                val transform = PlayerLayoutUtils.computeTextureViewportScale(
                    containerWidth = maxWidth.value,
                    containerHeight = maxHeight.value,
                    videoWidth = effW,
                    videoHeight = effH,
                    fillCrop = effectiveFillCrop
                )
                val vidModifier = if (transform.contentWidth > 0f && transform.contentHeight > 0f) {
                    Modifier.requiredSize(
                        width = transform.contentWidth.dp,
                        height = transform.contentHeight.dp
                    )
                } else {
                    Modifier.fillMaxSize()
                }
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            isOpaque = true
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surface: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    textureViewRef = this@apply
                                    latestOnSurfaceHostViewChanged(this@apply)
                                    exoPlayer.setVideoTextureView(this@apply)
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surface: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) = Unit

                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                    runCatching { exoPlayer.clearVideoTextureView(this@apply) }
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                            }
                            textureViewRef = this
                            latestOnSurfaceHostViewChanged(this)
                            if (isAvailable) {
                                exoPlayer.setVideoTextureView(this)
                            }
                        }
                    },
                    update = { tv ->
                        if (textureViewRef !== tv) {
                            textureViewRef = tv
                        }
                        latestOnSurfaceHostViewChanged(tv)
                        Batch1PlayerStore.applyColorFilterToView(
                            view = tv,
                            brightness = videoBrightness,
                            contrast = videoContrast,
                            saturation = videoSaturation
                        )
                        if (tv.isAvailable) {
                            exoPlayer.setVideoTextureView(tv)
                        }
                    },
                    onRelease = { tv ->
                        tv.surfaceTextureListener = null
                        runCatching { exoPlayer.clearVideoTextureView(tv) }
                        if (textureViewRef === tv) {
                            textureViewRef = null
                            latestOnSurfaceHostViewChanged(null)
                        }
                    },
                    modifier = vidModifier
                )
            }
        } else {
            val resolvedResizeMode = when {
                aspectMode == Batch1AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                aspectMode == Batch1AspectMode.ZOOM || fillCrop -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                aspectMode == Batch1AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = !hideHud
                        resizeMode = resolvedResizeMode
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setKeepContentOnPlayerReset(true)
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                        latestOnSurfaceHostViewChanged(this)
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                    view.useController = !hideHud
                    view.resizeMode = resolvedResizeMode
                    latestOnSurfaceHostViewChanged(view)
                },
                onRelease = {
                    latestOnSurfaceHostViewChanged(null)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!hideHud) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    modifier = Modifier.testTag("media3_engine_badge")
                ) {
                    Text(
                        text = buildString {
                            append(activeBadge)
                            append(" · ")
                            append(networkProfile.displayLabel)
                            if (enableFaceBlurScan) append(" · BLUR")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (!hasRenderedFirstFrame && media.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = media.thumbnailUrl,
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering || !hasRenderedFirstFrame) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("media3_buffering_indicator")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}
