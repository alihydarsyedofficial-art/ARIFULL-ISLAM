package com.example.ui.components

import android.content.Context
import android.media.audiofx.Equalizer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.graphics.SurfaceTexture
import android.view.TextureView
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.MediaItem
import com.example.util.FaceGenderBlurEngine
import com.example.util.FaceScanResult
import com.example.util.PlayerLayoutUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val sharedMedia3OkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

private fun isUnmeteredFastNetwork(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(net) ?: return true
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(true)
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
    adaptiveAudioUrl: String? = null,
    userAgent: String = "",
    playbackSpeed: Float = 1f,
    volumeFraction: Float = 1f,
    vocalFilterEnabled: Boolean = false,
    hideHud: Boolean = false,
    fillCrop: Boolean = false,
    startPositionMs: Long = media.startPositionMs,
    seekCommand: Pair<Long, Int>? = null,
    externalPlayPauseToggleTick: Long = 0L,
    enableFaceBlurScan: Boolean = false,
    blurWomenEnabled: Boolean = false,
    blurMenEnabled: Boolean = false,
    faceScanIntervalMs: Long = 220L,
    onFaceScanResult: (FaceScanResult) -> Unit = {},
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
    val latestOnFaceScanResult by rememberUpdatedState(onFaceScanResult)
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnError by rememberUpdatedState(onError)
    val latestFaceScanIntervalMs by rememberUpdatedState(faceScanIntervalMs)

    var isBuffering by remember(media.id, streamUrl) { mutableStateOf(true) }
    var isPrepared by remember(media.id, streamUrl) { mutableStateOf(false) }
    var activeBadge by remember(media.id, streamUrl) { mutableStateOf("EXO") }
    var lastReportedPosMs by remember(media.id, streamUrl) { mutableStateOf(startPositionMs) }
    var liveRecoveredOnce by remember(media.id, streamUrl) { mutableStateOf(false) }
    var videoWidthPx by remember(media.id, streamUrl) { mutableIntStateOf(0) }
    var videoHeightPx by remember(media.id, streamUrl) { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val faceBlurEngine = remember(appContext, enableFaceBlurScan) {
        if (enableFaceBlurScan) FaceGenderBlurEngine(appContext) else null
    }
    DisposableEffect(faceBlurEngine) {
        onDispose { faceBlurEngine?.close() }
    }

    val exoPlayer = remember(context, media.id, streamUrl, adaptiveAudioUrl) {
        val isFastWifi = isUnmeteredFastNetwork(context)
        val trackSelector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(if (isFastWifi) 1920 else 854, if (isFastWifi) 1080 else 480)
                    .setForceHighestSupportedBitrate(false)
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowVideoNonSeamlessAdaptiveness(true)
            )
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (isFastWifi) 8_000 else 6_000,
                if (isFastWifi) 36_000 else 24_000,
                if (isFastWifi) 150 else 300,
                if (isFastWifi) 600 else 1_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val effectiveUa = userAgent.ifBlank {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        }
        val dataSourceFactory = OkHttpDataSource.Factory(sharedMedia3OkHttpClient)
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

        val lowUrl = streamUrl.lowercase()
        val mimeHint = media.mimeType.orEmpty().lowercase()
        val isHls = lowUrl.contains(".m3u8") || lowUrl.contains("mpegurl") || mimeHint.contains("mpegurl")
        val isDash = lowUrl.contains(".mpd") || lowUrl.contains("dash+xml") || mimeHint.contains("dash")
        val hasMergedAudio = !isHls && !isDash && !adaptiveAudioUrl.isNullOrBlank() && adaptiveAudioUrl != streamUrl

        activeBadge = when {
            isHls -> "HLS ABR"
            isDash -> "DASH HD"
            hasMergedAudio -> "HD MERGE"
            else -> "EXO"
        }

        val player = ExoPlayer.Builder(context)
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

        val uri = Uri.parse(streamUrl)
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
        if (startPositionMs > 1_500L) {
            player.seekTo(startPositionMs)
        }
        player.playWhenReady = true
        player.prepare()
        player
    }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed.coerceIn(0.25f, 3.0f))
    }

    LaunchedEffect(exoPlayer, volumeFraction) {
        exoPlayer.volume = volumeFraction.coerceIn(0f, 1f)
    }

    // Real Android Equalizer vocal-clarity / instrumental-attenuation filter (Islamic Mode)
    DisposableEffect(exoPlayer, vocalFilterEnabled) {
        var eq: Equalizer? = null
        if (vocalFilterEnabled && exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            runCatching {
                eq = Equalizer(0, exoPlayer.audioSessionId).apply {
                    val bands = numberOfBands.toInt()
                    val minMb = bandLevelRange[0].toInt()
                    val maxMb = bandLevelRange[1].toInt()
                    for (b in 0 until bands) {
                        val freqHz = getCenterFreq(b.toShort()) / 1000
                        val targetMb = when {
                            freqHz < 220 -> (minMb * 0.65f).toInt()
                            freqHz in 800..2800 -> (maxMb * 0.35f).toInt()
                            freqHz > 5000 -> (minMb * 0.55f).toInt()
                            else -> 0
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

    LaunchedEffect(exoPlayer, externalPlayPauseToggleTick) {
        if (externalPlayPauseToggleTick <= 0L) return@LaunchedEffect
        if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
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

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                latestOnPlayStateChanged(isPlaying)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidthPx = videoSize.width
                    videoHeightPx = videoSize.height
                    latestOnVideoSizeChanged(videoSize.width, videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && !liveRecoveredOnce) {
                    liveRecoveredOnce = true
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    return
                }
                isBuffering = false
                latestOnError(mapMedia3ErrorMessage(error), exoPlayer.currentPosition.coerceAtLeast(lastReportedPosMs))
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
        if (enableFaceBlurScan) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .testTag("media3_texture_blur_surface"),
                contentAlignment = Alignment.Center
            ) {
                val transform = PlayerLayoutUtils.computeTextureViewportScale(
                    containerWidth = maxWidth.value,
                    containerHeight = maxHeight.value,
                    videoWidth = videoWidthPx,
                    videoHeight = videoHeightPx,
                    fillCrop = fillCrop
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
                            if (isAvailable) {
                                exoPlayer.setVideoTextureView(this)
                            }
                        }
                    },
                    update = { tv ->
                        if (textureViewRef !== tv) {
                            textureViewRef = tv
                        }
                        if (tv.isAvailable) {
                            exoPlayer.setVideoTextureView(tv)
                        }
                    },
                    onRelease = { tv ->
                        tv.surfaceTextureListener = null
                        runCatching { exoPlayer.clearVideoTextureView(tv) }
                        if (textureViewRef === tv) textureViewRef = null
                    },
                    modifier = vidModifier
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = !hideHud
                        resizeMode = if (fillCrop) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                    view.useController = !hideHud
                    view.resizeMode = if (fillCrop) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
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
                        text = if (enableFaceBlurScan) "$activeBadge · BLUR" else activeBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (isBuffering) {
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
