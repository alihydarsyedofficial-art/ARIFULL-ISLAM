package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
import android.widget.Toast
import android.media.PlaybackParams
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.NoiseSuppressor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaApiClient
import com.example.data.StreamUrlsResult
import com.example.firebase.AppFeatureFlags
import com.example.model.AutoDubState
import com.example.model.BackgroundPlaybackState
import com.example.model.DownloadQuality
import com.example.model.DubVoiceGender
import com.example.model.DubbingLanguage
import com.example.model.EqPreset
import com.example.model.FaceBlurMode
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MovieVerificationState
import com.example.model.PlaybackMode
import com.example.model.SafetySettings
import com.example.model.SponsorSegment
import com.example.model.ThermalGuardSnapshot
import com.example.model.VideoSummaryState
import com.example.service.AudioStreamPreloader
import com.example.service.BackgroundAudioController
import com.example.service.PrebufferedHttpMediaDataSource
import com.example.service.PrewarmedVideoHeadCache
import com.example.service.PrewarmedVideoHeadEntry
import com.example.firebase.CloudUserSyncRepository
import com.example.security.PinBiometricLockHelper
import com.example.util.AppStrings
import com.example.util.DetectedGender
import com.example.util.FaceGenderBlurEngine
import com.example.util.FaceScanResult
import com.example.util.NetworkDataSaver
import com.example.util.VideoDubbingSpeaker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Prevents Chromium WebView renderer crashes (`aw_browser_terminator.cc` / `Failed to open rendernode`)
 * on virtualized/containerized Android environments that lack `/dev/dri/renderD*` GPU render nodes,
 * and acts as a session circuit-breaker if WebView's renderer process ever terminates unexpectedly.
 */
internal object WebViewRuntimeGuard {
    @Volatile
    var rendererUnstable: Boolean = false

    val hasHardwareRenderNode: Boolean by lazy {
        val fp = Build.FINGERPRINT.lowercase()
        val hw = Build.HARDWARE.lowercase()
        val model = Build.MODEL.lowercase()
        val product = Build.PRODUCT.lowercase()
        val isVirtualized = fp.startsWith("generic") ||
            fp.contains("emulator") ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cutf") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator")
        if (!isVirtualized) return@lazy true
        // Strictly require a real DRM GPU render node (/dev/dri/renderD*) on virtualized/containerized
        // emulators. Software EGL (SwiftShader) without /dev/dri/renderD* causes Chromium WebView to
        // fail with `Failed to open rendernode` and crash its renderer process (aw_browser_terminator.cc code -1).
        runCatching {
            File("/dev/dri/renderD128").exists() ||
                File("/dev/dri/renderD129").exists() ||
                (File("/dev/dri").let { dri ->
                    dri.isDirectory && (dri.listFiles()?.any { it.name.startsWith("renderD") } == true)
                })
        }.getOrDefault(false)
    }

    /**
     * Strictly requires BOTH a healthy session AND a real hardware GPU render node (`/dev/dri/renderD*`)
     * before instantiating Chromium WebView. Virtualized/cloud emulators lacking a render node
     * crash Chromium's renderer process (`aw_browser_terminator.cc` code -1) even in software layer mode.
     */
    fun canSafelyUseWebView(): Boolean = !rendererUnstable && hasHardwareRenderNode
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerStage(
    currentMedia: MediaItem,
    safety: SafetySettings,
    playbackMode: PlaybackMode = PlaybackMode.MP4,
    backgroundPlayback: BackgroundPlaybackState = BackgroundPlaybackState(),
    features: AppFeatureFlags = AppFeatureFlags(),
    sponsorSegments: List<SponsorSegment> = emptyList(),
    sleepTimerRemainingSec: Int?,
    sleepTimerEndOfVideo: Boolean = false,
    sleepTimerPauseTick: Long = 0L,
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfVideo: (Boolean) -> Unit = {},
    onExtendSleepTimer: (Int) -> Unit = {},
    isInPipMode: Boolean = false,
    isMiniPlayer: Boolean = false,
    isFullscreenLandscape: Boolean = false,
    directStreamFailed: Boolean = false,
    isDirectStreamLoading: Boolean = false,
    autoDubState: AutoDubState = AutoDubState(),
    videoSummaryState: VideoSummaryState = VideoSummaryState(),
    movieVerificationState: MovieVerificationState = MovieVerificationState(),
    mirrorProbeStatus: com.example.data.MirrorProbeStatus = com.example.data.MirrorProbeStatus(),
    streamStateFeedback: String = "",
    externalPlayPauseToggleTick: Long = 0L,
    isChannelSubscribed: Boolean = false,
    onToggleSubscribeChannel: (String) -> Unit = {},
    onPlaybackProgress: (Long, Boolean) -> Unit = { _, _ -> },
    onSwitchPlaybackMode: (PlaybackMode, Long) -> Unit = { _, _ -> },
    onToggleBgPlayPause: () -> Unit = {},
    onSelectDubLanguage: (DubbingLanguage) -> Unit = {},
    onSelectDubVoiceGender: (DubVoiceGender) -> Unit = {},
    onToggleDubMuteOriginal: (Boolean) -> Unit = {},
    onToggleDubSubtitles: (Boolean) -> Unit = {},
    onToggleDubVoice: (Boolean) -> Unit = {},
    onToggleBilingualCaptions: () -> Unit = {},
    onToggleSummaryExpanded: () -> Unit = {},
    onSummarizeVideo: () -> Unit = {},
    onToggleMovieVerifyExpanded: () -> Unit = {},
    onRequestMovieVerify: () -> Unit = {},
    isCurrentMediaReportedFake: Boolean = false,
    onReportFakeMovie: (MediaItem) -> Unit = {},
    onToggleFullscreenLandscape: (Boolean) -> Unit = {},
    onStartBackgroundPlay: ((MediaItem, Long) -> Unit)? = null,
    onCycleFaceBlur: () -> Unit = {},
    onToggleWomenFaceBlur: () -> Unit = {},
    onToggleMenFaceBlur: () -> Unit = {},
    onToggleAutoSponsorSkip: () -> Unit = {},
    onDownloadMedia: ((MediaItem, String) -> Unit)? = null,
    onDownloadWithQuality: ((MediaItem, String, DownloadQuality?, String?) -> Unit)? = null,
    availableDownloadStreams: StreamUrlsResult? = null,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit,
    onVideoEnded: () -> Unit = onNext,
    onRetryStream: (MediaItem) -> Unit,
    onSilentRetryStream: (MediaItem) -> Unit = onRetryStream,
    onToggleMiniPlayer: () -> Unit,
    onFloatingDragDelta: ((Float, Float) -> Unit)? = null,
    onEnterSystemPip: (() -> Unit)? = null,
    onClosePlayer: () -> Unit,
    onUpdateAbLoop: (Int?, Int?) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    thermalGuard: com.example.model.ThermalGuardSnapshot = com.example.model.ThermalGuardSnapshot(),
    onToggleVideoFillCrop: () -> Unit = {},
    currentRelayUrl: String = "",
    onSaveRelayUrl: ((String) -> Unit)? = null,
    upNextQueue: List<MediaItem> = emptyList(),
    onPlayQueuedItem: (MediaItem) -> Unit = {},
    onRemoveQueuedItem: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showUpNextSheet by remember { mutableStateOf(false) }
    var showRelaySetupDialog by remember { mutableStateOf(false) }
    var relayUrlDraft by remember(currentRelayUrl, showRelaySetupDialog) {
        mutableStateOf(currentRelayUrl)
    }
    val configuration = LocalConfiguration.current
    val isLandscapeConfig = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isFullBleedVideo = isInPipMode || (isFullscreenLandscape && playbackMode == PlaybackMode.MP4)
    val isCompactMiniMode = isMiniPlayer && !isInPipMode && !isFullscreenLandscape

    fun applyLandscapeFullscreen(enter: Boolean) {
        val act = context as? Activity
        if (act != null) {
            runCatching {
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                if (enter) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onToggleFullscreenLandscape(enter)
    }

    BackHandler(enabled = isFullscreenLandscape && !isInPipMode) {
        applyLandscapeFullscreen(false)
    }

    DisposableEffect(isFullscreenLandscape) {
        val act = context as? Activity
        if (act != null && isFullscreenLandscape && !isInPipMode) {
            runCatching {
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (act != null && isFullscreenLandscape) {
                runCatching {
                    WindowCompat.getInsetsController(act.window, act.window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    var embedError by remember(currentMedia.id, currentMedia.source) { mutableStateOf<String?>(null) }
    var currentPlaybackSec by remember(currentMedia.id, currentMedia.source) { mutableIntStateOf(0) }
    var isVideoPlaying by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf(currentMedia.source != MediaSource.YOUTUBE)
    }
    var hasEverStartedPlaying by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf(false)
    }
    var showAbLoopOverlay by remember { mutableStateOf(false) }
    var showSleepTimerOverlay by remember { mutableStateOf(false) }
    var showDubbingPanel by remember { mutableStateOf(false) }
    val playerScope = rememberCoroutineScope()
    var showMoreOptionsMenu by remember(currentMedia.id) { mutableStateOf(false) }
    var showDownloadFormatDialog by remember(currentMedia.id) { mutableStateOf(false) }
    var showPinLockDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    var hasPinLock by remember { mutableStateOf(PinBiometricLockHelper.isLockConfigured(context)) }
    var dataSaverOn by remember { mutableStateOf(false) }
    var wifiOnlyOn by remember { mutableStateOf(false) }
    var brightnessBoosted by remember { mutableStateOf(false) }
    var syncFeedback by remember { mutableStateOf<String?>(null) }
    var playerHudFeedback by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var webReloadNonce by remember(currentMedia.id, currentMedia.source) { mutableIntStateOf(0) }
    var userRequestedSafeWebPlayer by remember(currentMedia.id, currentMedia.source) { mutableStateOf(false) }
    var hasIframeError by remember(currentMedia.id, currentMedia.source, webReloadNonce) {
        mutableStateOf(false)
    }
    var seekCommand by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf<Pair<Long, Int>?>(null)
    }
    var vocalFilterActive by remember(safety.islamicMode) {
        mutableStateOf(safety.islamicMode)
    }
    var showOnVideoControls by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf(false)
    }
    var onVideoControlsInteractionTick by remember(currentMedia.id, currentMedia.source) {
        mutableIntStateOf(0)
    }
    var faceScanResult by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf(FaceScanResult())
    }
    var videoAspectRatio by remember(currentMedia.id, currentMedia.source) { mutableFloatStateOf(0f) }
    var isDirectVideoReady by remember(currentMedia.id, currentMedia.source) { mutableStateOf(false) }
    var autoDirectForBlurRequested by remember(currentMedia.id) { mutableStateOf(false) }
    var webPauseCommand by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf<Pair<Long, Boolean>?>(null)
    }
    var nativePlayPauseToggleTick by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf(0L)
    }

    val latestSafetyState by rememberUpdatedState(safety)
    val latestThermalGuard by rememberUpdatedState(thermalGuard)
    val latestDirectStreamFailed by rememberUpdatedState(directStreamFailed)
    val latestIsDirectStreamLoading by rememberUpdatedState(isDirectStreamLoading)
    val latestMirrorProbeStatus by rememberUpdatedState(mirrorProbeStatus)
    val latestStreamStateFeedback by rememberUpdatedState(streamStateFeedback)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestFeatures by rememberUpdatedState(features)
    val latestOnPlaybackProgress by rememberUpdatedState(onPlaybackProgress)
    val latestOnToggleBgPlayPause by rememberUpdatedState(onToggleBgPlayPause)

    LaunchedEffect(
        currentMedia.id,
        playbackMode,
        currentPlaybackSec,
        isVideoPlaying,
        backgroundPlayback.positionMs,
        backgroundPlayback.isPlaying
    ) {
        if (playbackMode == PlaybackMode.MP3) {
            latestOnPlaybackProgress(backgroundPlayback.positionMs, backgroundPlayback.isPlaying)
        } else {
            latestOnPlaybackProgress(currentPlaybackSec * 1000L, isVideoPlaying)
        }
    }

    LaunchedEffect(externalPlayPauseToggleTick) {
        if (externalPlayPauseToggleTick <= 0L) return@LaunchedEffect
        if (playbackMode == PlaybackMode.MP3) {
            latestOnToggleBgPlayPause()
        } else if (currentMedia.source == MediaSource.YOUTUBE) {
            val shouldPause = isVideoPlaying
            webPauseCommand = System.nanoTime() to shouldPause
            isVideoPlaying = !shouldPause
        } else {
            nativePlayPauseToggleTick += 1L
        }
    }

    LaunchedEffect(sleepTimerPauseTick) {
        if (sleepTimerPauseTick <= 0L) return@LaunchedEffect
        if (playbackMode == PlaybackMode.MP3) {
            if (backgroundPlayback.isPlaying) {
                latestOnToggleBgPlayPause()
            }
        } else if (currentMedia.source == MediaSource.YOUTUBE) {
            webPauseCommand = System.nanoTime() to true
            isVideoPlaying = false
        } else if (isVideoPlaying) {
            nativePlayPauseToggleTick += 1L
            isVideoPlaying = false
        }
        playerHudFeedback = System.nanoTime() to "Sleep Timer • Paused"
    }

    LaunchedEffect(playerHudFeedback?.first) {
        if (playerHudFeedback == null) return@LaunchedEffect
        delay(950L)
        playerHudFeedback = null
    }

    fun triggerQuickSeek(deltaSec: Int) {
        if (playbackMode == PlaybackMode.MP3) {
            val targetMs = (backgroundPlayback.positionMs + deltaSec * 1000L).coerceAtLeast(0L)
            BackgroundAudioController.seekTo(context, targetMs)
        } else {
            val targetSec = (currentPlaybackSec + deltaSec).coerceAtLeast(0)
            currentPlaybackSec = targetSec
            seekCommand = System.nanoTime() to targetSec
        }
        val label = if (deltaSec > 0) "+${deltaSec}s" else "${deltaSec}s"
        playerHudFeedback = System.nanoTime() to label
    }

    LaunchedEffect(directStreamFailed, isDirectStreamLoading, hasIframeError, isVideoPlaying, hasEverStartedPlaying, currentMedia.id, currentMedia.source) {
        if (
            !isDirectStreamLoading &&
            directStreamFailed &&
            hasIframeError &&
            !isVideoPlaying &&
            !hasEverStartedPlaying &&
            currentMedia.source == MediaSource.YOUTUBE &&
            embedError == null
        ) {
            // Brief settle grace prevents transient embed/fallback handoff from flashing an error overlay
            delay(1200L)
            if (
                !isDirectStreamLoading &&
                directStreamFailed &&
                hasIframeError &&
                !isVideoPlaying &&
                !hasEverStartedPlaying &&
                currentMedia.source == MediaSource.YOUTUBE &&
                embedError == null
            ) {
                embedError = "Unable to load this video right now."
            }
        }
    }

    LaunchedEffect(isVideoPlaying) {
        if (isVideoPlaying) {
            hasEverStartedPlaying = true
            embedError = null
            hasIframeError = false
        }
    }

    // Automatic login-free watchdog: pause while direct/cloud-proxy stream is actively resolving,
    // NEVER trigger after playback has already started, and silently recover before showing any error.
    LaunchedEffect(
        currentMedia.id,
        currentMedia.source,
        playbackMode,
        isVideoPlaying,
        hasEverStartedPlaying,
        directStreamFailed,
        isDirectStreamLoading
    ) {
        if (
            playbackMode != PlaybackMode.MP4 ||
            currentMedia.source != MediaSource.YOUTUBE ||
            isVideoPlaying ||
            hasEverStartedPlaying ||
            isDirectStreamLoading
        ) {
            return@LaunchedEffect
        }
        delay(5000L)
        if (
            !isVideoPlaying &&
            !hasEverStartedPlaying &&
            !isDirectStreamLoading &&
            currentMedia.source == MediaSource.YOUTUBE &&
            playbackMode == PlaybackMode.MP4
        ) {
            if (!directStreamFailed) {
                onSilentRetryStream(currentMedia.copy(startPositionMs = currentPlaybackSec * 1000L))
                delay(4000L)
                if (!isVideoPlaying && !hasEverStartedPlaying && !isDirectStreamLoading && currentMedia.source == MediaSource.YOUTUBE && embedError == null) {
                    hasIframeError = true
                    embedError = "Unable to load this video right now."
                }
            } else if (embedError == null) {
                hasIframeError = true
                embedError = "Unable to load this video right now."
            }
        }
    }

    LaunchedEffect(currentMedia.id, currentMedia.source, safety.faceBlurMode, playbackMode) {
        if (!safety.faceBlurMode.needsFaceDetection) {
            faceScanResult = FaceScanResult()
            autoDirectForBlurRequested = false
        } else if (
            playbackMode == PlaybackMode.MP4 &&
            currentMedia.source == MediaSource.YOUTUBE &&
            !autoDirectForBlurRequested
        ) {
            autoDirectForBlurRequested = true
            onSilentRetryStream(currentMedia.copy(startPositionMs = currentPlaybackSec * 1000L))
        }
    }

    val dubSpeaker = remember(context) { VideoDubbingSpeaker(context) }
    val isDubSpeaking by dubSpeaker.isSpeaking.collectAsStateWithLifecycle()
    val missingDubVoiceLang by dubSpeaker.missingVoiceLanguage.collectAsStateWithLifecycle()
    LaunchedEffect(autoDubState.language) {
        dubSpeaker.checkLanguageSupport(autoDubState.language)
    }
    DisposableEffect(dubSpeaker) {
        onDispose { dubSpeaker.shutdown() }
    }

    val isDubActive = autoDubState.language != DubbingLanguage.OFF
    val shouldSpeakDub = isDubActive && autoDubState.voiceEnabled
    // Dynamically duck original audio during active dubbed speech and smoothly restore between cues
    val audioVolumePercent = when {
        !shouldSpeakDub || !isVideoPlaying -> 100
        autoDubState.muteOriginalAudio -> 0
        isDubSpeaking -> 8
        else -> 78
    }

    LaunchedEffect(showOnVideoControls, isVideoPlaying, onVideoControlsInteractionTick) {
        if (showOnVideoControls && isVideoPlaying) {
            delay(3000L)
            showOnVideoControls = false
        }
    }

    val activeDubCue = remember(currentPlaybackSec, autoDubState.cues, isDubActive) {
        if (!isDubActive || autoDubState.cues.isEmpty()) {
            null
        } else {
            autoDubState.cues.lastOrNull {
                currentPlaybackSec >= it.startSec && currentPlaybackSec <= it.endSec + 1
            }
        }
    }

    var lastSpokenKey by remember(currentMedia.id, autoDubState.language, autoDubState.cues) {
        mutableStateOf("")
    }

    LaunchedEffect(
        activeDubCue,
        shouldSpeakDub,
        isVideoPlaying,
        autoDubState.language,
        autoDubState.voiceGender,
        safety.playbackSpeed
    ) {
        if (!shouldSpeakDub || !isVideoPlaying) {
            dubSpeaker.stop()
            return@LaunchedEffect
        }
        val cue = activeDubCue ?: return@LaunchedEffect
        val key = "${cue.startSec}_${cue.speakerGender}_${cue.dubbedText}"
        if (key != lastSpokenKey) {
            lastSpokenKey = key
            dubSpeaker.speak(
                text = cue.dubbedText,
                language = autoDubState.language,
                playbackSpeed = safety.playbackSpeed,
                speakerGender = cue.speakerGender
            )
        }
    }

    val isAbLoopActive =
        safety.abLoopA != null && safety.abLoopB != null && safety.abLoopB > safety.abLoopA

    var isVideoEndedOverlay by remember(currentMedia.id, currentMedia.source) { mutableStateOf(false) }
    val latestAudioVolumePercent by rememberUpdatedState(audioVolumePercent)
    val latestOnVideoEnded by rememberUpdatedState<() -> Unit> {
        isVideoEndedOverlay = true
        onVideoEnded()
    }
    val latestOnSilentRetryStream by rememberUpdatedState(onSilentRetryStream)
    val latestOnSwitchPlaybackMode by rememberUpdatedState(onSwitchPlaybackMode)
    val latestOnNext by rememberUpdatedState(onNext)

    // Movable MP4 video engine surface: preserves active MediaPlayer / WebView instance seamlessly
    // across Expanded <-> Live Mini-Player <-> Landscape Fullscreen <-> System PiP with zero restart!
    val liveMp4MediaSurface = remember(currentMedia.id, currentMedia.source, playbackMode) {
        movableContentOf<Boolean> { compactSurface ->
            if (playbackMode == PlaybackMode.MP4) {
                when (currentMedia.source) {
                    MediaSource.YOUTUBE -> {
                        var autoFallbackTriggered by remember(currentMedia.id, webReloadNonce) {
                            mutableStateOf(false)
                        }
                        var rendererCrashTripped by remember(currentMedia.id) {
                            mutableStateOf(WebViewRuntimeGuard.rendererUnstable)
                        }
                        val allowWebViewFallback =
                            WebViewRuntimeGuard.canSafelyUseWebView() && !rendererCrashTripped
                        var showInitialDirectShield by remember(currentMedia.id, webReloadNonce) {
                            mutableStateOf(!latestDirectStreamFailed || latestIsDirectStreamLoading || !allowWebViewFallback)
                        }
                        LaunchedEffect(
                            currentMedia.id,
                            webReloadNonce,
                            isVideoPlaying,
                            latestDirectStreamFailed,
                            latestIsDirectStreamLoading,
                            allowWebViewFallback,
                            userRequestedSafeWebPlayer
                        ) {
                            when {
                                isVideoPlaying -> showInitialDirectShield = false
                                userRequestedSafeWebPlayer && allowWebViewFallback -> {
                                    showInitialDirectShield = false
                                    embedError = null
                                }
                                !allowWebViewFallback -> {
                                    if (latestDirectStreamFailed && !latestIsDirectStreamLoading) {
                                        showInitialDirectShield = false
                                        if (embedError == null) {
                                            embedError = "Unable to play this video right now."
                                        }
                                    } else {
                                        showInitialDirectShield = true
                                    }
                                }
                                latestIsDirectStreamLoading -> {
                                    showInitialDirectShield = true
                                    delay(4500L)
                                    showInitialDirectShield = false
                                }
                                latestDirectStreamFailed -> showInitialDirectShield = false
                                else -> {
                                    delay(900L)
                                    showInitialDirectShield = false
                                }
                            }
                        }
                        if (
                            (showInitialDirectShield || !allowWebViewFallback) &&
                            !userRequestedSafeWebPlayer &&
                            !isVideoPlaying &&
                            embedError == null
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (currentMedia.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = currentMedia.thumbnailUrl,
                                        contentDescription = currentMedia.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        alpha = if (compactSurface) 0.65f else 0.42f
                                    )
                                }
                                @Suppress("UNUSED_EXPRESSION")
                                latestStreamStateFeedback
                                Box(
                                    modifier = Modifier
                                        .size(if (compactSurface) 34.dp else 60.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCC0D0E14))
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        )
                                        .testTag("player_play_btn_loading"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(if (compactSurface) 28.dp else 52.dp),
                                        strokeWidth = if (compactSurface) 2.dp else 2.8.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = Color.White.copy(alpha = 0.14f)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_loading_video_stream),
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(if (compactSurface) 16.dp else 28.dp)
                                    )
                                }
                            }
                        } else if (allowWebViewFallback && embedError == null) {
                            if (!isVideoPlaying && currentMedia.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentMedia.thumbnailUrl,
                                    contentDescription = currentMedia.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    alpha = 0.45f
                                )
                            }
                            YouTubeWebPlayer(
                                videoId = currentMedia.id,
                                reloadNonce = webReloadNonce,
                                safety = latestSafetyState,
                                audioVolumePercent = latestAudioVolumePercent,
                                seekCommand = seekCommand,
                                isPausedCommand = webPauseCommand,
                                startPositionSec = (currentMedia.startPositionMs / 1000L).toInt().coerceAtLeast(0),
                                forceSoftwareLayer = !WebViewRuntimeGuard.hasHardwareRenderNode,
                                onTimeUpdate = { sec -> currentPlaybackSec = sec },
                                onPlayStateChanged = { playing ->
                                    isVideoPlaying = playing
                                    if (playing) {
                                        showInitialDirectShield = false
                                        hasIframeError = false
                                        embedError = null
                                    }
                                },
                                onVideoDimensions = { vw, vh ->
                                    if (vw > 0 && vh > 0) {
                                        videoAspectRatio = vw.toFloat() / vh.toFloat()
                                    }
                                },
                                onEnded = latestOnVideoEnded,
                                onRendererGone = {
                                    userRequestedSafeWebPlayer = false
                                    rendererCrashTripped = true
                                    if (!autoFallbackTriggered) {
                                        autoFallbackTriggered = true
                                        embedError = null
                                        latestOnSilentRetryStream(
                                            currentMedia.copy(
                                                startPositionMs = currentPlaybackSec * 1000L
                                            )
                                        )
                                    } else {
                                        hasIframeError = true
                                        embedError = "Unable to play this video right now."
                                    }
                                },
                                onError = { code ->
                                    if (latestIsDirectStreamLoading) {
                                        embedError = null
                                    } else if (
                                        code in setOf(-1, 2, 4, 5, 100, 101, 150, 152, 153) &&
                                        !autoFallbackTriggered &&
                                        !latestDirectStreamFailed
                                    ) {
                                        autoFallbackTriggered = true
                                        embedError = null
                                        latestOnSilentRetryStream(
                                            currentMedia.copy(
                                                startPositionMs = currentPlaybackSec * 1000L
                                            )
                                        )
                                    } else {
                                        hasIframeError = true
                                        embedError = "Unable to play this video right now."
                                    }
                                }
                            )
                        }
                    }

                    MediaSource.DIRECT_STREAM, MediaSource.OFFLINE_LOCAL -> {
                        var directRefreshAttempted by remember(currentMedia.id) { mutableStateOf(false) }
                        var useEmbedRecoveryFallback by remember(currentMedia.id) { mutableStateOf(false) }
                        val canFallbackToEmbed = currentMedia.source == MediaSource.DIRECT_STREAM &&
                            com.example.util.UrlSecurity.isValidYouTubeId(currentMedia.id) &&
                            WebViewRuntimeGuard.canSafelyUseWebView()

                        LaunchedEffect(
                            currentMedia.id,
                            latestDirectStreamFailed,
                            latestIsDirectStreamLoading,
                            directRefreshAttempted,
                            canFallbackToEmbed,
                            isVideoPlaying
                        ) {
                            if (
                                currentMedia.source == MediaSource.DIRECT_STREAM &&
                                directRefreshAttempted &&
                                latestDirectStreamFailed &&
                                !latestIsDirectStreamLoading &&
                                !isVideoPlaying &&
                                !useEmbedRecoveryFallback
                            ) {
                                if (canFallbackToEmbed) {
                                    useEmbedRecoveryFallback = true
                                    embedError = null
                                } else if (embedError == null) {
                                    embedError = "Direct mirrors are currently busy. Tap Retry or MP3 Audio."
                                }
                            }
                        }

                        if (useEmbedRecoveryFallback && canFallbackToEmbed && embedError == null) {
                            YouTubeWebPlayer(
                                videoId = currentMedia.id,
                                reloadNonce = webReloadNonce,
                                safety = latestSafetyState,
                                audioVolumePercent = latestAudioVolumePercent,
                                seekCommand = seekCommand,
                                isPausedCommand = webPauseCommand,
                                startPositionSec = currentPlaybackSec.coerceAtLeast(0),
                                forceSoftwareLayer = !WebViewRuntimeGuard.hasHardwareRenderNode,
                                onTimeUpdate = { sec -> currentPlaybackSec = sec },
                                onPlayStateChanged = { playing ->
                                    isVideoPlaying = playing
                                    if (playing) {
                                        hasEverStartedPlaying = true
                                        hasIframeError = false
                                        embedError = null
                                    }
                                },
                                onVideoDimensions = { vw, vh ->
                                    if (vw > 0 && vh > 0) {
                                        videoAspectRatio = vw.toFloat() / vh.toFloat()
                                    }
                                },
                                onEnded = latestOnVideoEnded,
                                onRendererGone = {
                                    useEmbedRecoveryFallback = false
                                    hasIframeError = true
                                    embedError = "Unable to play this video right now."
                                },
                                onError = { _ ->
                                    useEmbedRecoveryFallback = false
                                    hasIframeError = true
                                    embedError = "Unable to play this video right now."
                                }
                            )
                        } else {
                            val activeDirectUrl = currentMedia.streamUrl.orEmpty()
                            val useMedia3Engine = currentMedia.source == MediaSource.DIRECT_STREAM &&
                                activeDirectUrl.startsWith("https://") &&
                                isMedia3PreferredStream(activeDirectUrl, currentMedia.mimeType)
                            if (useMedia3Engine) {
                                Media3StreamPlayer(
                                    media = currentMedia,
                                    streamUrl = activeDirectUrl,
                                    adaptiveAudioUrl = currentMedia.audioUrl?.takeIf {
                                        it.startsWith("https://") &&
                                            it != activeDirectUrl &&
                                            currentMedia.mimeType?.contains("mpegurl", ignoreCase = true) != true
                                    },
                                    userAgent = currentMedia.streamUserAgents.firstOrNull().orEmpty(),
                                    playbackSpeed = latestSafetyState.playbackSpeed,
                                    volumeFraction = (latestAudioVolumePercent / 100f).coerceIn(0f, 1f),
                                    vocalFilterEnabled = vocalFilterActive,
                                    hideHud = compactSurface || latestIsInPipMode,
                                    fillCrop = latestSafetyState.videoFillCrop,
                                    startPositionMs = currentMedia.startPositionMs,
                                    seekCommand = seekCommand,
                                    externalPlayPauseToggleTick = nativePlayPauseToggleTick,
                                    enableFaceBlurScan = latestSafetyState.faceBlurMode.needsFaceDetection,
                                    blurWomenEnabled = latestSafetyState.faceBlurMode.isWomenBlurEnabled,
                                    blurMenEnabled = latestSafetyState.faceBlurMode.isMenBlurEnabled,
                                    faceScanIntervalMs = latestThermalGuard.recommendedFaceScanIntervalMs,
                                    onFaceScanResult = { result -> faceScanResult = result },
                                    onTimeUpdate = { sec -> currentPlaybackSec = sec },
                                    onPlayStateChanged = { playing -> isVideoPlaying = playing },
                                    onPreparedChanged = { ready -> isDirectVideoReady = ready },
                                    onVideoSizeChanged = { vw, vh ->
                                        if (vw > 0 && vh > 0) {
                                            videoAspectRatio = vw.toFloat() / vh.toFloat()
                                        }
                                    },
                                    onEnded = latestOnVideoEnded,
                                    onError = { errMsg, posMs ->
                                        if (!directRefreshAttempted) {
                                            directRefreshAttempted = true
                                            embedError = null
                                            latestOnSilentRetryStream(
                                                currentMedia.copy(startPositionMs = posMs.coerceAtLeast(currentPlaybackSec * 1000L))
                                            )
                                        } else if (canFallbackToEmbed) {
                                            useEmbedRecoveryFallback = true
                                            embedError = null
                                        } else {
                                            embedError = errMsg
                                        }
                                    }
                                )
                            } else {
                                NativeDspMediaPlayer(
                                    media = currentMedia,
                                    safety = latestSafetyState,
                                    thermalGuard = latestThermalGuard,
                                    audioVolumePercent = latestAudioVolumePercent,
                                    seekCommand = seekCommand,
                                    hideHud = compactSurface || latestIsInPipMode,
                                    isStreamLoading = latestIsDirectStreamLoading,
                                    streamStateFeedback = latestStreamStateFeedback,
                                    externalPlayPauseToggleTick = nativePlayPauseToggleTick,
                                    onToggleVideoFillCrop = onToggleVideoFillCrop,
                                    onTimeUpdate = { sec -> currentPlaybackSec = sec },
                                    onPlayStateChanged = { playing -> isVideoPlaying = playing },
                                    onPreparedChanged = { ready -> isDirectVideoReady = ready },
                                    onVideoSizeChanged = { vw, vh ->
                                        if (vw > 0 && vh > 0) {
                                            videoAspectRatio = vw.toFloat() / vh.toFloat()
                                        }
                                    },
                                    onFaceScanResult = { result -> faceScanResult = result },
                                    onEnded = latestOnVideoEnded,
                                    onError = { errMsg ->
                                        if (currentMedia.source == MediaSource.DIRECT_STREAM && !directRefreshAttempted) {
                                            directRefreshAttempted = true
                                            embedError = null
                                            latestOnSilentRetryStream(
                                                currentMedia.copy(
                                                    startPositionMs = currentPlaybackSec * 1000L
                                                )
                                            )
                                        } else if (canFallbackToEmbed) {
                                            useEmbedRecoveryFallback = true
                                            embedError = null
                                        } else {
                                            embedError = errMsg
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Floating Mini-Player Mode: draggable live PiP-style video card (MP4) or floating audio capsule (MP3)
    // Automatically floats when scrolling away from the active video or when minimized/browsing tabs!
    if (isCompactMiniMode) {
        val miniIsPlaying = if (playbackMode == PlaybackMode.MP3) {
            backgroundPlayback.isPlaying
        } else {
            isVideoPlaying
        }
        val toggleMiniPlayPause: () -> Unit = {
            if (playbackMode == PlaybackMode.MP3) {
                onToggleBgPlayPause()
            } else if (currentMedia.source == MediaSource.YOUTUBE) {
                val nextPaused = isVideoPlaying
                webPauseCommand = System.nanoTime() to nextPaused
                isVideoPlaying = !nextPaused
            } else {
                nativePlayPauseToggleTick += 1L
            }
        }
        val dragModifier = Modifier.pointerInput(currentMedia.id, onFloatingDragDelta != null) {
            if (onFloatingDragDelta != null) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onFloatingDragDelta(dragAmount.x, dragAmount.y)
                }
            } else {
                var dragTotalX = 0f
                var dragTotalY = 0f
                detectDragGestures(
                    onDragStart = {
                        dragTotalX = 0f
                        dragTotalY = 0f
                    },
                    onDragEnd = {
                        if (dragTotalY < -42f) {
                            onToggleMiniPlayer()
                        } else if (dragTotalY > 56f || abs(dragTotalX) > 100f) {
                            onClosePlayer()
                        }
                        dragTotalX = 0f
                        dragTotalY = 0f
                    },
                    onDragCancel = {
                        dragTotalX = 0f
                        dragTotalY = 0f
                    },
                    onDrag = { _, dragAmount ->
                        dragTotalX += dragAmount.x
                        dragTotalY += dragAmount.y
                    }
                )
            }
        }

        if (playbackMode == PlaybackMode.MP4) {
            val floatingWidth = if (configuration.screenWidthDp >= 600) 284.dp else 236.dp
            Surface(
                modifier = modifier
                    .width(floatingWidth)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                        RoundedCornerShape(16.dp)
                    )
                    .then(dragModifier)
                    .testTag("live_docked_mini_player"),
                color = Color(0xF5141414),
                tonalElevation = 0.dp,
                shadowElevation = 14.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Subtle top drag handle strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0E0E0E))
                            .padding(vertical = 5.dp)
                            .testTag("floating_mini_player_drag_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.34f))
                        )
                    }

                    // Live 16:9 video preview with overlay Expand & Close corner controls
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        liveMp4MediaSurface(true)
                        // Transparent click catcher over preview so tapping expands cleanly
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(onClick = onToggleMiniPlayer)
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            IconButton(
                                onClick = onToggleMiniPlayer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mini_player_expand_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xAA000000)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = "Expand floating video player",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClosePlayer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mini_player_close_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xAA000000)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close floating video player",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact bottom bar with title, Play/Pause, and Next
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleMiniPlayer)
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = currentMedia.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${currentMedia.channel} • ${if (miniIsPlaying) "Playing" else "Paused"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = toggleMiniPlayPause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_player_play_pause_btn")
                        ) {
                            if (latestIsDirectStreamLoading) {
                                Box(
                                    modifier = Modifier.size(26.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = Color.White.copy(alpha = 0.16f)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_loading_video_stream),
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (miniIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (miniIsPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_player_next_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = stringResource(R.string.cd_next),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // MP3 Floating Audio Capsule
            Surface(
                modifier = modifier
                    .widthIn(min = 260.dp, max = 356.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        RoundedCornerShape(16.dp)
                    )
                    .then(dragModifier)
                    .clickable(onClick = onToggleMiniPlayer)
                    .testTag("live_docked_mini_player"),
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 10.dp,
                shadowElevation = 12.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentMedia.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = currentMedia.thumbnailUrl,
                                contentDescription = currentMedia.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                alpha = 0.78f
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = currentMedia.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val st = when {
                            backgroundPlayback.isPreparing -> "MP3 Audio • Tap to open"
                            backgroundPlayback.isPlaying -> "MP3 Playing • Tap to open"
                            else -> "MP3 Paused • Tap to open"
                        }
                        Text(
                            text = "${currentMedia.channel} • $st",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val isAudioPlayLoading = backgroundPlayback.isPreparing || latestIsDirectStreamLoading
                    IconButton(
                        onClick = toggleMiniPlayPause,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_play_pause_btn")
                    ) {
                        if (isAudioPlayLoading) {
                            Box(
                                modifier = Modifier.size(26.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_loading_video_stream),
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (miniIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(
                                    if (miniIsPlaying) R.string.cd_pause else R.string.cd_play
                                ),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = onClosePlayer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close player",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    var minimizeDragOffsetPx by remember(currentMedia.id, isCompactMiniMode) {
        mutableFloatStateOf(0f)
    }
    val containerModifier = if (isFullBleedVideo) {
        modifier.fillMaxSize().background(Color.Black)
    } else {
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = minimizeDragOffsetPx.coerceIn(0f, 160f)
            }
            .clip(RoundedCornerShape(14.dp))
            .border(
                1.dp,
                Color(0xFF2A2A2A),
                RoundedCornerShape(14.dp)
            )
    }

    Surface(
        modifier = containerModifier,
        color = Color.Black,
        tonalElevation = 0.dp
    ) {
        Column(modifier = if (isFullBleedVideo) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            val bounds = com.example.util.PlayerLayoutUtils.computeExpandedBounds(
                viewportWidthDp = configuration.screenWidthDp.toFloat(),
                viewportHeightDp = configuration.screenHeightDp.toFloat(),
                isWideScreen = configuration.screenWidthDp >= 720
            )
            Box(
                modifier = if (isFullBleedVideo) {
                    Modifier.fillMaxSize().background(Color.Black)
                } else if (playbackMode == PlaybackMode.MP3) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 196.dp, max = 236.dp)
                        .background(Color(0xFF121212))
                } else {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = bounds.maxVideoHeightDp.dp)
                        .aspectRatio(16f / 9f, matchHeightConstraintsFirst = false)
                        .clipToBounds()
                        .background(Color.Black)
                },
                contentAlignment = Alignment.Center
            ) {
                if (playbackMode == PlaybackMode.MP3) {
                    var webAudioPlaying by remember(currentMedia.id, playbackMode) {
                        mutableStateOf(true)
                    }
                    var webAudioPosSec by remember(currentMedia.id, playbackMode) {
                        mutableIntStateOf(0)
                    }
                    var webAudioReloadNonce by remember(currentMedia.id, playbackMode) {
                        mutableIntStateOf(0)
                    }
                    var webAudioEmbedError by remember(currentMedia.id, playbackMode) {
                        mutableStateOf(false)
                    }
                    var webAudioSeekCmd by remember(currentMedia.id, playbackMode) {
                        mutableStateOf<Pair<Long, Int>?>(null)
                    }
                    var webAudioPauseCmd by remember(currentMedia.id, playbackMode) {
                        mutableStateOf<Pair<Long, Boolean>?>(null)
                    }
                    // Strict single-audio-engine guard: NEVER activate web audio fallback while BackgroundAudioService is active or connecting
                    val isWebAudioFallbackActive =
                        currentMedia.source == MediaSource.YOUTUBE &&
                            !backgroundPlayback.isActive &&
                            !backgroundPlayback.isPreparing &&
                            backgroundPlayback.error != null &&
                            !webAudioEmbedError &&
                            WebViewRuntimeGuard.canSafelyUseWebView()

                    if (isInPipMode) {
                        // Dedicated compact PiP Audio Card for MP3 Mode: clean artwork + title + live progress in 16:9 PiP window
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF121212))
                                .testTag("mp3_pip_compact_stage"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentMedia.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentMedia.thumbnailUrl,
                                    contentDescription = currentMedia.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    alpha = 0.28f
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0x880B1020), Color(0xDD070A12))
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(8.dp))
                                            .background(Color(0xFF222222)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (currentMedia.thumbnailUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = currentMedia.thumbnailUrl,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.MusicNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (backgroundPlayback.isPlaying) "MP3 • BG ACTIVE" else if (backgroundPlayback.isPreparing) "MP3 • LOADING" else "MP3 • PAUSED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = currentMedia.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val pipDur = (backgroundPlayback.durationMs / 1000L)
                                    .takeIf { it > 0L } ?: currentMedia.durationSec.coerceAtLeast(1L)
                                val pipPos = (backgroundPlayback.positionMs / 1000L).coerceIn(0L, pipDur)
                                val pipFrac = (pipPos.toFloat() / pipDur.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = MediaApiClient.formatDuration(pipPos).ifBlank { "0:00" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFCBD5E1)
                                        )
                                        Text(
                                            text = MediaApiClient.formatDuration(pipDur).ifBlank { "0:00" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x44FFFFFF))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(pipFrac)
                                                .fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.secondary)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 248.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1E1E1E), Color(0xFF0F0F0F))
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("mp3_audio_only_stage"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isWebAudioFallbackActive) {
                            Box(
                                modifier = Modifier
                                    .size(1.dp)
                                    .alpha(0.01f)
                            ) {
                                YouTubeWebPlayer(
                                    videoId = currentMedia.id,
                                    reloadNonce = webAudioReloadNonce,
                                    safety = safety,
                                    audioVolumePercent = audioVolumePercent,
                                    seekCommand = webAudioSeekCmd,
                                    isPausedCommand = webAudioPauseCmd,
                                    startPositionSec = (currentMedia.startPositionMs / 1000L).toInt().coerceAtLeast(0),
                                    onTimeUpdate = { sec -> webAudioPosSec = sec },
                                    onPlayStateChanged = { playing -> webAudioPlaying = playing },
                                    onEnded = onVideoEnded,
                                    onRendererGone = { webAudioEmbedError = true },
                                    onError = { _ -> webAudioEmbedError = true }
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.secondary,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .background(Color(0xFF222222)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (currentMedia.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = currentMedia.thumbnailUrl,
                                            contentDescription = currentMedia.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Headphones,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "MP3 AUDIO • VIDEO OFF • BG ACTIVE",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isWebAudioFallbackActive && webAudioPlaying ->
                                                "Playing Audio-Only Mode (Video OFF • Ad-Shielded)"
                                            isWebAudioFallbackActive ->
                                                "MP3 audio paused — tap Play to resume"
                                            backgroundPlayback.error != null ->
                                                backgroundPlayback.error
                                            backgroundPlayback.isPreparing ->
                                                "Playing in background (safe to lock screen)"
                                            backgroundPlayback.isPlaying ->
                                                "Playing in background (safe to lock screen)"
                                            else ->
                                                "MP3 audio paused — tap Play to resume"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (
                                            backgroundPlayback.error != null &&
                                            !isWebAudioFallbackActive
                                        ) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            Color(0xFFCBD5E1)
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val hasNativeBgDur =
                                !isWebAudioFallbackActive && backgroundPlayback.durationMs > 0L
                            val effectiveDurSec = when {
                                hasNativeBgDur -> (backgroundPlayback.durationMs / 1000L).coerceAtLeast(1L)
                                currentMedia.durationSec > 0L -> currentMedia.durationSec.coerceAtLeast(1L)
                                else -> 0L
                            }
                            if (effectiveDurSec > 0L) {
                                val sliderDurSec = effectiveDurSec
                                val sliderPosSec = if (!isWebAudioFallbackActive) {
                                    (backgroundPlayback.positionMs / 1000L).coerceIn(0L, sliderDurSec)
                                } else {
                                    webAudioPosSec.toLong().coerceIn(0L, sliderDurSec)
                                }
                                val frac =
                                    (sliderPosSec.toFloat() / sliderDurSec.toFloat()).coerceIn(0f, 1f)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 520.dp)
                                        .padding(horizontal = 4.dp)
                                        .clipToBounds(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = MediaApiClient.formatDuration(sliderPosSec)
                                            .ifBlank { "0:00" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Slider(
                                        value = frac,
                                        onValueChange = { nextFrac ->
                                            if (!isWebAudioFallbackActive) {
                                                val bgDur = if (backgroundPlayback.durationMs > 0L) {
                                                    backgroundPlayback.durationMs
                                                } else {
                                                    sliderDurSec * 1000L
                                                }
                                                BackgroundAudioController.seekTo(
                                                    context,
                                                    (nextFrac * bgDur).toLong()
                                                )
                                            } else {
                                                val targetSec = (nextFrac * sliderDurSec).toInt()
                                                webAudioPosSec = targetSec
                                                webAudioSeekCmd = System.nanoTime() to targetSec
                                            }
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.secondary,
                                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                                            inactiveTrackColor = Color(0xFF3A3A3A)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .widthIn(min = 0.dp)
                                            .heightIn(min = 48.dp)
                                            .testTag("mp3_seek_slider")
                                    )
                                    Text(
                                        text = MediaApiClient.formatDuration(sliderDurSec)
                                            .ifBlank { "0:00" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    8.dp,
                                    Alignment.CenterHorizontally
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val effectivePlaying = if (isWebAudioFallbackActive) {
                                    webAudioPlaying
                                } else {
                                    backgroundPlayback.isPlaying
                                }
                                val hasFatalMp3Error =
                                    backgroundPlayback.error != null && !isWebAudioFallbackActive
                                OutlinedButton(
                                    onClick = {
                                        if (isWebAudioFallbackActive) {
                                            val target = (webAudioPosSec - 10).coerceAtLeast(0)
                                            webAudioPosSec = target
                                            webAudioSeekCmd = System.nanoTime() to target
                                        } else {
                                            val targetMs = (backgroundPlayback.positionMs - 10_000L).coerceAtLeast(0L)
                                            BackgroundAudioController.seekTo(context, targetMs)
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mp3_stage_back_10s_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.Replay10,
                                        contentDescription = "Rewind 10 seconds",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (isWebAudioFallbackActive) {
                                            val nextPaused = webAudioPlaying
                                            webAudioPauseCmd = System.nanoTime() to nextPaused
                                            webAudioPlaying = !nextPaused
                                        } else {
                                            if (webAudioEmbedError) {
                                                webAudioEmbedError = false
                                                webAudioReloadNonce++
                                            }
                                            onToggleBgPlayPause()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mp3_stage_play_pause_btn")
                                ) {
                                    Icon(
                                        imageVector = if (effectivePlaying) {
                                            Icons.Filled.Pause
                                        } else {
                                            Icons.Filled.PlayArrow
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            hasFatalMp3Error -> "Retry MP3"
                                            !isWebAudioFallbackActive &&
                                                backgroundPlayback.isPreparing -> "Loading…"
                                            effectivePlaying -> "Pause"
                                            else -> "Play"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (isWebAudioFallbackActive) {
                                            val maxSec = currentMedia.durationSec.toInt().coerceAtLeast(webAudioPosSec + 10)
                                            val target = (webAudioPosSec + 10).coerceAtMost(maxSec)
                                            webAudioPosSec = target
                                            webAudioSeekCmd = System.nanoTime() to target
                                        } else {
                                            val maxMs = backgroundPlayback.durationMs.takeIf { it > 0L }
                                                ?: (currentMedia.durationSec * 1000L).takeIf { it > 0L }
                                                ?: (backgroundPlayback.positionMs + 10_000L)
                                            val targetMs = (backgroundPlayback.positionMs + 10_000L).coerceAtMost(maxMs)
                                            BackgroundAudioController.seekTo(context, targetMs)
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mp3_stage_fwd_10s_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.Forward10,
                                        contentDescription = "Forward 10 seconds",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onNext,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mp3_stage_next_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Next", style = MaterialTheme.typography.labelMedium)
                                }
                                if (features.mp4Mode) {
                                    OutlinedButton(
                                        onClick = {
                                            val resumePosMs = if (isWebAudioFallbackActive) {
                                                webAudioPosSec * 1000L
                                            } else {
                                                backgroundPlayback.positionMs
                                            }
                                            onSwitchPlaybackMode(PlaybackMode.MP4, resumePosMs)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("mp3_stage_switch_mp4_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Movie,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("MP4", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                    }
                } else {
                    liveMp4MediaSurface(false)
                }

                if (
                    playbackMode == PlaybackMode.MP4 &&
                    embedError == null &&
                    safety.faceBlurMode != FaceBlurMode.OFF
                ) {
                    val isWomenBlurEnabled = safety.faceBlurMode.isWomenBlurEnabled
                    val isMenBlurEnabled = safety.faceBlurMode.isMenBlurEnabled
                    val isFullFrameBlurEnabled = safety.faceBlurMode.isFullFrameBlurEnabled
                    val activeMasks = remember(
                        faceScanResult,
                        isWomenBlurEnabled,
                        isMenBlurEnabled,
                        isFullFrameBlurEnabled
                    ) {
                        if (
                            isFullFrameBlurEnabled ||
                            (!isWomenBlurEnabled && !isMenBlurEnabled)
                        ) {
                            emptyList()
                        } else if (
                            faceScanResult.isWomenBlurEnabled == isWomenBlurEnabled &&
                            faceScanResult.isMenBlurEnabled == isMenBlurEnabled
                        ) {
                            faceScanResult.targetMasks
                        } else {
                            FaceGenderBlurEngine.filterTargetMasks(
                                regions = faceScanResult.allTrackedFaces,
                                isWomenBlurEnabled = isWomenBlurEnabled,
                                isMenBlurEnabled = isMenBlurEnabled
                            )
                        }
                    }
                    val menCount = faceScanResult.menCount
                    val womenCount = faceScanResult.womenCount
                    when {
                        isFullFrameBlurEnabled -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xEB0B0D14),
                                                Color(0xDF141824),
                                                Color(0xEB0B0D14)
                                            )
                                        )
                                    )
                                    .testTag("full_blur_overlay")
                            )
                        }

                        (isWomenBlurEnabled || isMenBlurEnabled) &&
                            isDirectVideoReady &&
                            activeMasks.isNotEmpty() -> {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("face_blur_zone_overlay")
                            ) {
                                val cw = size.width
                                val ch = size.height
                                val vidW: Float
                                val vidH: Float
                                val vidX: Float
                                val vidY: Float
                                if (videoAspectRatio > 0.01f) {
                                    val transform = com.example.util.PlayerLayoutUtils.computeTextureViewportScale(
                                        containerWidth = cw,
                                        containerHeight = ch,
                                        videoWidth = (videoAspectRatio * 1000f).toInt().coerceAtLeast(1),
                                        videoHeight = 1000,
                                        fillCrop = safety.videoFillCrop
                                    )
                                    vidW = transform.contentWidth.coerceAtLeast(1f)
                                    vidH = transform.contentHeight.coerceAtLeast(1f)
                                    vidX = (cw - vidW) * 0.5f
                                    vidY = (ch - vidH) * 0.5f
                                } else {
                                    vidW = cw
                                    vidH = ch
                                    vidX = 0f
                                    vidY = 0f
                                }

                                for (face in activeMasks) {
                                    if (
                                        !face.shouldBlur(
                                            isWomenBlurEnabled = isWomenBlurEnabled,
                                            isMenBlurEnabled = isMenBlurEnabled
                                        )
                                    ) {
                                        continue
                                    }
                                    val x1 = (vidX + face.leftNorm * vidW).coerceIn(0f, cw)
                                    val y1 = (vidY + face.topNorm * vidH).coerceIn(0f, ch)
                                    val bw = ((face.rightNorm - face.leftNorm) * vidW)
                                        .coerceAtLeast(24f)
                                    val bh = ((face.bottomNorm - face.topNorm) * vidH)
                                        .coerceAtLeast(24f)
                                    val center = Offset(x1 + bw * 0.5f, y1 + bh * 0.5f)
                                    val radius = maxOf(bw, bh) * 0.72f

                                    drawOval(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xF5111521),
                                                Color(0xE8171D2E),
                                                Color(0xA6141926),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = radius
                                        ),
                                        topLeft = Offset(x1 - bw * 0.08f, y1 - bh * 0.08f),
                                        size = Size(bw * 1.16f, bh * 1.16f)
                                    )

                                    val cols = 5
                                    val rows = 6
                                    val cellW = (bw * 0.84f) / cols
                                    val cellH = (bh * 0.84f) / rows
                                    val startX = x1 + bw * 0.08f
                                    val startY = y1 + bh * 0.08f
                                    for (r in 0 until rows) {
                                        for (c in 0 until cols) {
                                            val shade = if ((r + c) % 2 == 0) {
                                                Color(0xD91A2033)
                                            } else {
                                                Color(0xD9121726)
                                            }
                                            drawRoundRect(
                                                color = shade,
                                                topLeft = Offset(
                                                    startX + c * cellW,
                                                    startY + r * cellH
                                                ),
                                                size = Size(cellW + 0.5f, cellH + 0.5f),
                                                cornerRadius = CornerRadius(4f, 4f)
                                            )
                                        }
                                    }

                                    val ringColor = when (face.gender) {
                                        DetectedGender.WOMAN -> Color(0x99EC4899)
                                        DetectedGender.MAN -> Color(0x9938BDF8)
                                        DetectedGender.UNCERTAIN -> Color(0x88A78BFA)
                                    }
                                    drawOval(
                                        color = ringColor,
                                        topLeft = Offset(x1, y1),
                                        size = Size(bw, bh),
                                        style = Stroke(width = 1.5f)
                                    )
                                }
                            }
                        }
                    }

                    if (!isInPipMode) {
                        val badgeLabel = when {
                            safety.faceBlurMode == FaceBlurMode.FULL_BLUR -> "Full Blur ON"
                            !isDirectVideoReady && latestIsDirectStreamLoading ->
                                "AI ${safety.faceBlurMode.label} • Loading direct scan…"
                            !isDirectVideoReady && directStreamFailed ->
                                "AI ${safety.faceBlurMode.label} • Direct scan failed (Tap to retry)"
                            !isDirectVideoReady && currentMedia.source == MediaSource.YOUTUBE ->
                                "AI ${safety.faceBlurMode.label} • Tap for Direct Scan"
                            !isDirectVideoReady -> "AI ${safety.faceBlurMode.label} • Preparing…"
                            safety.faceBlurMode == FaceBlurMode.MEN_FACES -> when {
                                activeMasks.isNotEmpty() ->
                                    "AI Men Blur • ${activeMasks.size}M masked (${womenCount}W clear)"
                                womenCount > 0 -> "AI Men Blur • 0M (${womenCount}W clear)"
                                else -> "AI Men Blur • Scanning"
                            }
                            safety.faceBlurMode == FaceBlurMode.WOMEN_FACES -> when {
                                activeMasks.isNotEmpty() ->
                                    "AI Women Blur • ${activeMasks.size}W masked (${menCount}M clear)"
                                menCount > 0 -> "AI Women Blur • 0W (${menCount}M clear)"
                                else -> "AI Women Blur • Scanning"
                            }
                            activeMasks.isNotEmpty() ->
                                "AI All Faces • ${activeMasks.size} masked (${menCount}M / ${womenCount}W)"
                            else -> "AI All Faces • Scanning"
                        }
                        Surface(
                            color = Color(0xCC111522),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (currentMedia.source == MediaSource.YOUTUBE) {
                                        Modifier.clickable {
                                            onRetryStream(
                                                currentMedia.copy(
                                                    startPositionMs = currentPlaybackSec * 1000L
                                                )
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (currentMedia.source == MediaSource.YOUTUBE && directStreamFailed) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .testTag("face_blur_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BlurOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }


                if (
                    isDubActive &&
                    autoDubState.showSubtitles &&
                    activeDubCue != null &&
                    embedError == null
                ) {
                    Surface(
                        color = Color(0xD9090910),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (isInPipMode) 6.dp else 12.dp
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f),
                                RoundedCornerShape(10.dp)
                            )
                            .testTag("auto_dub_subtitle_pill")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (
                                safety.bilingualCaptions &&
                                activeDubCue.originalText.isNotBlank() &&
                                !activeDubCue.originalText.equals(
                                    activeDubCue.dubbedText,
                                    ignoreCase = true
                                )
                            ) {
                                Text(
                                    text = activeDubCue.originalText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isFemaleSpeaker = activeDubCue.speakerGender.equals("female", ignoreCase = true)
                                Surface(
                                    color = if (isFemaleSpeaker) Color(0xCCDB2777) else Color(0xCC0284C7),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (isFemaleSpeaker) "[Female]" else "[Male]",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Text(
                                    text = activeDubCue.dubbedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // YouTube-style Top-Left Minimize Down button right on the video stage
                if (!isFullBleedVideo && !isInPipMode) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x8A000000),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        IconButton(
                            onClick = onToggleMiniPlayer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_overlay_minimize_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Minimize video to mini-player",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // YouTube-style Top-Right Three-Dot (⋮) overlay button (single consolidated menu trigger)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(if (isFullscreenLandscape) 12.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isFullscreenLandscape && !isInPipMode && playbackMode == PlaybackMode.MP4) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x99000000)
                        ) {
                            IconButton(
                                onClick = { applyLandscapeFullscreen(false) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_exit_landscape_fullscreen_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FullscreenExit,
                                    contentDescription = "Exit fullscreen",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                    if (!isInPipMode) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x8A000000)
                        ) {
                            IconButton(
                                onClick = { showMoreOptionsMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_more_options_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "More video options",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                // YouTube-style Bottom-Right Fullscreen button inside the video frame
                if (!isInPipMode && playbackMode == PlaybackMode.MP4 && !isFullscreenLandscape) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x8A000000),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        IconButton(
                            onClick = { applyLandscapeFullscreen(true) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_fullscreen_landscape_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Enter fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Native YouTube-style tap/double-tap gesture band (leaves top corners & bottom scrub bar unobstructed)
                if (
                    !isInPipMode &&
                    playbackMode == PlaybackMode.MP4 &&
                    embedError == null &&
                    !isVideoEndedOverlay &&
                    !showAbLoopOverlay &&
                    !showSleepTimerOverlay
                ) {
                    val togglePlayPauseAction: () -> Unit = {
                        if (currentMedia.source == MediaSource.YOUTUBE) {
                            val nextPaused = isVideoPlaying
                            webPauseCommand = System.nanoTime() to nextPaused
                            isVideoPlaying = !nextPaused
                        } else {
                            nativePlayPauseToggleTick += 1L
                        }
                        onVideoControlsInteractionTick += 1
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 56.dp, bottom = 52.dp)
                            .pointerInput(currentMedia.id, currentMedia.source) {
                                detectTapGestures(
                                    onTap = {
                                        showOnVideoControls = !showOnVideoControls
                                        if (showOnVideoControls) {
                                            onVideoControlsInteractionTick += 1
                                        }
                                    },
                                    onDoubleTap = { offset ->
                                        val third = size.width / 3f
                                        when {
                                            offset.x < third -> {
                                                triggerQuickSeek(-10)
                                            }
                                            offset.x > third * 2f -> {
                                                triggerQuickSeek(10)
                                            }
                                            else -> {
                                                togglePlayPauseAction()
                                            }
                                        }
                                    }
                                )
                            }
                            .testTag("player_video_gesture_layer")
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showOnVideoControls,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0x66000000))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("player_on_video_controls_overlay")
                        ) {
                            IconButton(
                                onClick = {
                                    onVideoControlsInteractionTick += 1
                                    onPrevious()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                                    .testTag("player_overlay_prev_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = "Previous video",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            IconButton(
                                onClick = togglePlayPauseAction,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xB3000000))
                                    .testTag("player_overlay_play_pause_btn")
                            ) {
                                Icon(
                                    imageVector = if (isVideoPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isVideoPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onVideoControlsInteractionTick += 1
                                    onNext()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                                    .testTag("player_overlay_next_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = stringResource(R.string.cd_next),
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                val isSleepTimerActive = sleepTimerRemainingSec != null || sleepTimerEndOfVideo
                if (
                    !isInPipMode &&
                    !showAbLoopOverlay &&
                    !showSleepTimerOverlay &&
                    embedError == null &&
                    (isAbLoopActive || isSleepTimerActive)
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSleepTimerActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable { showSleepTimerOverlay = true }
                                    .testTag("sleep_timer_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bedtime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (sleepTimerEndOfVideo) {
                                            stringResource(R.string.sleep_timer_active_end_video)
                                        } else {
                                            "Sleep ${
                                                MediaApiClient.formatDuration((sleepTimerRemainingSec ?: 0).toLong())
                                            }"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (isAbLoopActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable { showAbLoopOverlay = true }
                                    .testTag("ab_loop_active_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Repeat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "A-B ${
                                            MediaApiClient.formatDuration(safety.abLoopA!!.toLong())
                                        }–${
                                            MediaApiClient.formatDuration(safety.abLoopB!!.toLong())
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isInPipMode && playerHudFeedback != null && embedError == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC090910),
                        modifier = Modifier
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                RoundedCornerShape(999.dp)
                            )
                            .testTag("player_hud_feedback_pill")
                    ) {
                        Text(
                            text = playerHudFeedback?.second.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // YouTube-style End-of-Video Overlay: Next, Replay, or Minimize to Browse/Search
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isInPipMode && isVideoEndedOverlay && !isVideoPlaying && embedError == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("player_ended_overlay")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xD80A0C12)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Video Finished",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        isVideoEndedOverlay = false
                                        latestOnNext()
                                    },
                                    modifier = Modifier.testTag("player_ended_next_btn")
                                ) {
                                    Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Next Video")
                                }
                                OutlinedButton(
                                    onClick = {
                                        isVideoEndedOverlay = false
                                        seekCommand = System.nanoTime() to 0
                                        webPauseCommand = System.nanoTime() to false
                                        nativePlayPauseToggleTick = System.nanoTime()
                                    },
                                    modifier = Modifier.testTag("player_ended_replay_btn")
                                ) {
                                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Replay", color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = {
                                        isVideoEndedOverlay = false
                                        onToggleMiniPlayer()
                                    },
                                    modifier = Modifier.testTag("player_ended_browse_btn")
                                ) {
                                    Text("Browse", color = Color.White)
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isInPipMode && showAbLoopOverlay && embedError == null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    AbLoopOverlayCard(
                        currentSec = currentPlaybackSec,
                        loopA = safety.abLoopA,
                        loopB = safety.abLoopB,
                        onUpdateAbLoop = onUpdateAbLoop,
                        onJumpToA = { targetSec ->
                            seekCommand = System.nanoTime() to targetSec
                        },
                        onClose = { showAbLoopOverlay = false }
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isInPipMode && showSleepTimerOverlay && embedError == null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    SleepTimerOverlayCard(
                        remainingSec = sleepTimerRemainingSec,
                        endOfVideo = sleepTimerEndOfVideo,
                        onSetMinutes = { mins ->
                            onSetSleepTimerMinutes(mins)
                            playerHudFeedback = System.nanoTime() to (if (mins > 0) "Sleep ${mins}m" else "Sleep Off")
                        },
                        onSetEndOfVideo = { enabled ->
                            onSetSleepTimerEndOfVideo(enabled)
                            playerHudFeedback = System.nanoTime() to (if (enabled) "Sleep: End of video" else "Sleep Off")
                        },
                        onExtend5Min = {
                            onExtendSleepTimer(5)
                            playerHudFeedback = System.nanoTime() to "Sleep +5m"
                        },
                        onClose = { showSleepTimerOverlay = false }
                    )
                }

                if (embedError != null && !latestIsDirectStreamLoading && !isVideoPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.92f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            val errorHeadline = "Unable to load this video right now."
                            Text(
                                text = errorHeadline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    8.dp,
                                    Alignment.CenterHorizontally
                                ),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (currentMedia.source != MediaSource.OFFLINE_LOCAL) {
                                    Button(
                                        onClick = {
                                            embedError = null
                                            hasIframeError = false
                                            userRequestedSafeWebPlayer = false
                                            webReloadNonce++
                                            onRetryStream(
                                                currentMedia.copy(
                                                    startPositionMs = currentPlaybackSec * 1000L
                                                )
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("retry_direct_stream_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Retry",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        embedError = null
                                        hasIframeError = false
                                        userRequestedSafeWebPlayer = false
                                        onNext()
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("error_next_video_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Next",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (features.mp3Mode && playbackMode != PlaybackMode.MP3) {
                                    OutlinedButton(
                                        onClick = {
                                            embedError = null
                                            hasIframeError = false
                                            userRequestedSafeWebPlayer = false
                                            onSwitchPlaybackMode(
                                                PlaybackMode.MP3,
                                                currentPlaybackSec * 1000L
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("error_mp3_mode_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Headphones,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Audio",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (com.example.util.UrlSecurity.isValidYouTubeId(currentMedia.id)) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val watchUri = Uri.parse("https://m.youtube.com/watch?v=${currentMedia.id}")
                                                val intent = Intent(Intent.ACTION_VIEW, watchUri).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("error_open_external_btn")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Open",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (!WebViewRuntimeGuard.canSafelyUseWebView() && onSaveRelayUrl != null) {
                                    OutlinedButton(
                                        onClick = { showRelaySetupDialog = true },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("error_set_relay_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Cloud,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Relay",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (showRelaySetupDialog && onSaveRelayUrl != null) {
                    AlertDialog(
                        onDismissRequest = { showRelaySetupDialog = false },
                        title = { Text("Cloudflare Edge Relay") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Paste your deployed Cloudflare Worker URL (https://...workers.dev) to stream MP4 directly from cloud/emulator networks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = relayUrlDraft,
                                    onValueChange = { relayUrlDraft = it },
                                    singleLine = true,
                                    placeholder = { Text("https://trick-a4if-edge.yourname.workers.dev") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_relay_url_input")
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showRelaySetupDialog = false
                                    embedError = null
                                    hasIframeError = false
                                    onSaveRelayUrl(relayUrlDraft.trim())
                                },
                                modifier = Modifier.testTag("quick_relay_save_btn")
                            ) {
                                Text("Save & Retry")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRelaySetupDialog = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }

            if (!isFullBleedVideo) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                // Swipe-down drag handle pill (YouTube-style collapse into live mini-player)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .pointerInput(currentMedia.id) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (minimizeDragOffsetPx > 72f) {
                                        minimizeDragOffsetPx = 0f
                                        onToggleMiniPlayer()
                                    } else {
                                        minimizeDragOffsetPx = 0f
                                    }
                                },
                                onDragCancel = { minimizeDragOffsetPx = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    minimizeDragOffsetPx = (minimizeDragOffsetPx + dragAmount).coerceAtLeast(0f)
                                }
                            )
                        }
                        .clickable(onClick = onToggleMiniPlayer)
                        .padding(top = 6.dp, bottom = 2.dp)
                        .testTag("player_drag_minimize_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF4B5563))
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .pointerInput(currentMedia.id) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (minimizeDragOffsetPx > 84f) {
                                        minimizeDragOffsetPx = 0f
                                        onToggleMiniPlayer()
                                    } else {
                                        minimizeDragOffsetPx = 0f
                                    }
                                },
                                onDragCancel = { minimizeDragOffsetPx = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    if (dragAmount > 0f || minimizeDragOffsetPx > 0f) {
                                        minimizeDragOffsetPx = (minimizeDragOffsetPx + dragAmount).coerceAtLeast(0f)
                                    }
                                }
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentMedia.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val meta = buildString {
                                    append(currentMedia.channel)
                                    if (isAbLoopActive) append(" • A-B ${safety.abLoopA}s–${safety.abLoopB}s")
                                    if (safety.eqPreset != EqPreset.FLAT) append(" • ${safety.eqPreset.label}")
                                }
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD1D5DB),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (currentMedia.channel.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isChannelSubscribed) {
                                            Color(0xFF272727)
                                        } else {
                                            Color.White
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onToggleSubscribeChannel(currentMedia.channel) }
                                            .testTag("player_subscribe_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isChannelSubscribed) {
                                                    Icons.Filled.NotificationsActive
                                                } else {
                                                    Icons.Filled.NotificationsNone
                                                },
                                                contentDescription = if (isChannelSubscribed) "Subscribed" else "Subscribe",
                                                tint = if (isChannelSubscribed) Color.White else Color.Black,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isChannelSubscribed) "Subscribed" else "Subscribe",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isChannelSubscribed) Color.White else Color.Black
                                            )
                                        }
                                    }
                                }
                            }
                            // Technical mirror/5-layer status stays silent in the background
                            @Suppress("UNUSED_EXPRESSION")
                            mirrorProbeStatus
                        }
                        IconButton(
                            onClick = onClosePlayer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close player and stop playback",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (features.mp4Mode || features.mp3Mode) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(2.dp)
                            ) {
                                if (features.mp4Mode) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (playbackMode == PlaybackMode.MP4) {
                                            MaterialTheme.colorScheme.primary
                                        } else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                val resumePosMs = if (playbackMode == PlaybackMode.MP3) {
                                                    backgroundPlayback.positionMs
                                                } else currentPlaybackSec * 1000L
                                                onSwitchPlaybackMode(PlaybackMode.MP4, resumePosMs)
                                            }
                                            .testTag("player_mode_mp4_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Movie,
                                                contentDescription = "MP4 video mode",
                                                tint = if (playbackMode == PlaybackMode.MP4) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "MP4",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (playbackMode == PlaybackMode.MP4) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (features.mp3Mode) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (playbackMode == PlaybackMode.MP3) {
                                            MaterialTheme.colorScheme.secondary
                                        } else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                onSwitchPlaybackMode(PlaybackMode.MP3, currentPlaybackSec * 1000L)
                                            }
                                            .testTag("player_mode_mp3_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MusicNote,
                                                contentDescription = "MP3 audio mode",
                                                tint = if (playbackMode == PlaybackMode.MP3) {
                                                    MaterialTheme.colorScheme.onSecondary
                                                } else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "MP3",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (playbackMode == PlaybackMode.MP3) {
                                                    MaterialTheme.colorScheme.onSecondary
                                                } else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (currentMedia.source != MediaSource.OFFLINE_LOCAL) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val shareUrl = "https://www.youtube.com/watch?v=${currentMedia.id}"
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${currentMedia.title}\n$shareUrl")
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(sendIntent, "Share video"))
                                    }
                                }
                                .testTag("player_share_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share video link",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Share",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (
                        features.downloads &&
                        onDownloadMedia != null &&
                        currentMedia.source != MediaSource.OFFLINE_LOCAL
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDownloadFormatDialog = true }
                                .testTag("player_download_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download media",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Download",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // Up Next Queue bottom sheet trigger
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showUpNextSheet = true }
                            .testTag("player_up_next_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Open Up Next queue",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (upNextQueue.isNotEmpty()) "Up Next (${upNextQueue.size})" else "Up Next",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (showDownloadFormatDialog && (onDownloadMedia != null || onDownloadWithQuality != null)) {
                    var selectedFormat by remember(currentMedia.id) { mutableStateOf("mp4") }
                    var selectedQuality by remember(currentMedia.id, safety.downloadQuality) {
                        mutableStateOf(safety.downloadQuality)
                    }
                    val detectedVideoCandidates = remember(availableDownloadStreams) {
                        ((availableDownloadStreams?.videoCandidates.orEmpty()) +
                            (availableDownloadStreams?.adaptiveVideoCandidates.orEmpty()))
                            .filter { !it.isAudioOnly }
                    }
                    val detectedAudioOptions = remember(availableDownloadStreams) {
                        availableDownloadStreams?.audioCandidates
                            .orEmpty()
                            .filter { it.bitrate > 0 }
                            .sortedByDescending { it.bitrate }
                            .distinctBy { "${(it.bitrate / 1000)}_${it.mimeType.substringBefore(';')}" }
                            .take(4)
                    }
                    var selectedAudioLabel by remember(currentMedia.id, detectedAudioOptions) {
                        val first = detectedAudioOptions.firstOrNull()
                        val initial = if (first != null) {
                            val codec = if (first.mimeType.contains("webm", ignoreCase = true) ||
                                first.mimeType.contains("opus", ignoreCase = true)
                            ) "Opus" else "M4A"
                            "${first.bitrate / 1000} kbps • $codec"
                        } else {
                            "Auto Audio"
                        }
                        mutableStateOf(initial)
                    }

                    AlertDialog(
                        onDismissRequest = { showDownloadFormatDialog = false },
                        title = {
                            Text(
                                text = "Download Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = currentMedia.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedFormat == "mp4",
                                        onClick = { selectedFormat = "mp4" },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("MP4 Video") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("player_download_format_mp4_tab")
                                    )
                                    FilterChip(
                                        selected = selectedFormat == "mp3",
                                        onClick = { selectedFormat = "mp3" },
                                        leadingIcon = {
                                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("MP3 Audio") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("player_download_format_mp3_tab")
                                    )
                                }

                                if (selectedFormat == "mp4") {
                                    val tiers = listOf(
                                        DownloadQuality.AUTO,
                                        DownloadQuality.HD_720,
                                        DownloadQuality.SD_360
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        tiers.forEach { tier ->
                                            val bestMatch = detectedVideoCandidates
                                                .filter { it.heightPx in 1..tier.maxHeight }
                                                .maxWithOrNull(compareBy({ it.heightPx }, { it.fps }, { it.bitrate }))
                                            val metaParts = buildList {
                                                if (bestMatch != null && bestMatch.heightPx > 0) {
                                                    add("${bestMatch.heightPx}p")
                                                } else {
                                                    add("up to ${tier.maxHeight}p")
                                                }
                                                if (bestMatch != null && bestMatch.fps > 30) {
                                                    add("${bestMatch.fps}fps")
                                                }
                                                if (bestMatch != null && bestMatch.bitrate > 0) {
                                                    val mbps = bestMatch.bitrate / 1_000_000.0
                                                    add(String.format("%.1f Mbps", mbps))
                                                }
                                            }
                                            val isSelected = selectedQuality == tier
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { selectedQuality = tier }
                                                    .testTag("player_download_quality_${tier.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RadioButton(
                                                        selected = isSelected,
                                                        onClick = { selectedQuality = tier }
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = tier.label,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = metaParts.joinToString(" • "),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (detectedVideoCandidates.isEmpty()) {
                                            Text(
                                                text = "Exact stream details resolve automatically when download starts.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (detectedAudioOptions.isEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Best available audio",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = "Highest real bitrate resolved automatically",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            detectedAudioOptions.forEach { aud ->
                                                val codec = if (aud.mimeType.contains("webm", ignoreCase = true) ||
                                                    aud.mimeType.contains("opus", ignoreCase = true)
                                                ) "Opus" else "M4A"
                                                val label = "${aud.bitrate / 1000} kbps • $codec"
                                                val isSelected = selectedAudioLabel == label
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { selectedAudioLabel = label }
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(
                                                            selected = isSelected,
                                                            onClick = { selectedAudioLabel = label }
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = label,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                            Text(
                                                                text = "Direct extracted audio stream",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showDownloadFormatDialog = false
                                    if (wifiOnlyOn && !NetworkDataSaver.isOnUnmeteredWifi(context)) {
                                        Toast.makeText(
                                            context,
                                            "Wi-Fi Only ON — connect to Wi-Fi to download",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }
                                    if (selectedFormat == "mp4") {
                                        if (onDownloadWithQuality != null) {
                                            onDownloadWithQuality(currentMedia, "mp4", selectedQuality, selectedQuality.label)
                                        } else {
                                            onDownloadMedia?.invoke(currentMedia, "mp4")
                                        }
                                    } else {
                                        if (onDownloadWithQuality != null) {
                                            onDownloadWithQuality(currentMedia, "mp3", null, selectedAudioLabel)
                                        } else {
                                            onDownloadMedia?.invoke(currentMedia, "mp3")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(
                                        if (selectedFormat == "mp4") "player_download_mp4_btn"
                                        else "player_download_mp3_btn"
                                    )
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (selectedFormat == "mp4") "Download ${selectedQuality.label}"
                                    else "Download MP3"
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { showDownloadFormatDialog = false },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                if (showUpNextSheet) {
                    @OptIn(ExperimentalMaterial3Api::class)
                    ModalBottomSheet(
                        onDismissRequest = { showUpNextSheet = false },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Up Next (${upNextQueue.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (upNextQueue.isNotEmpty()) {
                                    TextButton(
                                        onClick = { onClearQueue() },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Clear All")
                                    }
                                }
                            }
                            if (upNextQueue.isEmpty()) {
                                Text(
                                    text = "Your queue is empty. Add videos from the feed to play them next.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 18.dp)
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    upNextQueue.forEachIndexed { idx, item ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    showUpNextSheet = false
                                                    onPlayQueuedItem(item)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                AsyncImage(
                                                    model = item.thumbnailUrl,
                                                    contentDescription = item.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(width = 76.dp, height = 44.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color.Black)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    if (item.channel.isNotBlank()) {
                                                        Text(
                                                            text = item.channel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onRemoveQueuedItem(idx) }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = "Remove from queue",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showMoreOptionsMenu) {
                    AlertDialog(
                        onDismissRequest = { showMoreOptionsMenu = false },
                        title = {
                            Text(
                                text = "Video Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            @OptIn(ExperimentalLayoutApi::class)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (features.autoDub && playbackMode == PlaybackMode.MP4) {
                                    FilterChip(
                                        selected = isDubActive || showDubbingPanel,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            showDubbingPanel = !showDubbingPanel
                                        },
                                        label = {
                                            Text(
                                                if (isDubActive) "Dubbing: ${autoDubState.language.shortLabel}"
                                                else "Dubbing"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("player_auto_dub_toggle_btn")
                                    )
                                }

                                if (features.backgroundAudio && onStartBackgroundPlay != null) {
                                    FilterChip(
                                        selected = backgroundPlayback.isActive,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            onStartBackgroundPlay(
                                                currentMedia,
                                                if (playbackMode == PlaybackMode.MP3) {
                                                    backgroundPlayback.positionMs
                                                } else {
                                                    currentPlaybackSec * 1000L
                                                }
                                            )
                                        },
                                        label = {
                                            Text(
                                                if (backgroundPlayback.isActive) "Background Player ON"
                                                else "Background Player"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("player_bg_play_btn")
                                    )
                                }

                                if (features.faceBlur && playbackMode == PlaybackMode.MP4) {
                                    Text(
                                        text = "Privacy Blur",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        FilterChip(
                                            selected = safety.faceBlurMode == FaceBlurMode.OFF,
                                            onClick = {
                                                if (safety.faceBlurMode == FaceBlurMode.WOMEN_FACES) onToggleWomenFaceBlur()
                                                else if (safety.faceBlurMode == FaceBlurMode.MEN_FACES) onToggleMenFaceBlur()
                                                else if (safety.faceBlurMode != FaceBlurMode.OFF) onCycleFaceBlur()
                                            },
                                            label = { Text("Off") },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("player_face_blur_off_btn")
                                        )
                                        FilterChip(
                                            selected = safety.faceBlurMode == FaceBlurMode.WOMEN_FACES,
                                            onClick = onToggleWomenFaceBlur,
                                            label = { Text("Blur Women") },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("player_women_face_blur_btn")
                                        )
                                        FilterChip(
                                            selected = safety.faceBlurMode == FaceBlurMode.MEN_FACES,
                                            onClick = onToggleMenFaceBlur,
                                            label = { Text("Blur Men") },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("player_men_face_blur_btn")
                                        )
                                    }
                                }

                                Text(
                                    text = "Audio & Playback",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = vocalFilterActive,
                                        onClick = {
                                            vocalFilterActive = !vocalFilterActive
                                            playerHudFeedback = System.nanoTime() to (
                                                if (vocalFilterActive) "Vocal Filter ON" else "Vocal Filter OFF"
                                            )
                                        },
                                        label = { Text(if (vocalFilterActive) "Vocal Filter ON" else "Vocal Filter") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_vocal_filter_btn")
                                    )

                                    FilterChip(
                                        selected = safety.playbackSpeed != 1.0f,
                                        onClick = {
                                            val steps = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                            val nextSpeed = steps.firstOrNull { it > safety.playbackSpeed + 0.01f } ?: steps.first()
                                            playerHudFeedback = System.nanoTime() to "${nextSpeed}x"
                                            onCyclePlaybackSpeed()
                                        },
                                        label = { Text("Speed ${safety.playbackSpeed}x") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_speed_pill")
                                    )

                                    if (playbackMode == PlaybackMode.MP4) {
                                        FilterChip(
                                            selected = safety.videoFillCrop,
                                            onClick = {
                                                playerHudFeedback = System.nanoTime() to (if (!safety.videoFillCrop) "Fill Crop" else "Fit Screen")
                                                onToggleVideoFillCrop()
                                            },
                                            label = {
                                                Text(if (safety.videoFillCrop) "Fill Crop" else "Fit Screen")
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("player_fit_fill_btn")
                                        )
                                    }
                                }

                                Text(
                                    text = "Tools (Tip: Double-tap video sides for ±10s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val sleepActive = sleepTimerRemainingSec != null || sleepTimerEndOfVideo
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            triggerQuickSeek(-10)
                                            showMoreOptionsMenu = false
                                        },
                                        label = { Text("-10s") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Replay10, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_seek_back_10_btn")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            triggerQuickSeek(10)
                                            showMoreOptionsMenu = false
                                        },
                                        label = { Text("+10s") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Forward10, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_seek_forward_10_btn")
                                    )
                                    FilterChip(
                                        selected = showSleepTimerOverlay || sleepActive,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            showAbLoopOverlay = false
                                            showSleepTimerOverlay = !showSleepTimerOverlay
                                        },
                                        label = { Text("Sleep Timer") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_sleep_timer_btn")
                                    )
                                    FilterChip(
                                        selected = showAbLoopOverlay || isAbLoopActive,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            showSleepTimerOverlay = false
                                            showAbLoopOverlay = !showAbLoopOverlay
                                        },
                                        label = { Text("A-B Loop") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Repeat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("player_ab_loop_toggle_btn")
                                    )
                                    if (onEnterSystemPip != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                showMoreOptionsMenu = false
                                                onEnterSystemPip()
                                            },
                                            label = { Text("System PiP") },
                                            leadingIcon = {
                                                Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("player_system_pip_btn")
                                        )
                                    }
                                    FilterChip(
                                        selected = brightnessBoosted,
                                        onClick = {
                                            val act = context as? Activity
                                            if (act != null) {
                                                val lp = act.window.attributes
                                                val nextHigh = lp.screenBrightness < 0.85f
                                                lp.screenBrightness = if (nextHigh) 0.95f else -1f
                                                act.window.attributes = lp
                                                brightnessBoosted = nextHigh
                                            }
                                        },
                                        label = { Text(if (brightnessBoosted) "Bright ON" else "Bright") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.BrightnessHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_brightness_chip")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                            am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                                        },
                                        label = { Text("Vol +") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_volume_up_chip")
                                    )
                                    FilterChip(
                                        selected = safety.bilingualCaptions,
                                        onClick = onToggleBilingualCaptions,
                                        label = { Text(if (safety.bilingualCaptions) "BN CC" else "CC") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_dual_cc_chip")
                                    )
                                    FilterChip(
                                        selected = dataSaverOn,
                                        onClick = { dataSaverOn = !dataSaverOn },
                                        label = { Text(if (dataSaverOn) "Data ON" else "Data") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_data_saver_chip")
                                    )
                                    FilterChip(
                                        selected = wifiOnlyOn,
                                        onClick = { wifiOnlyOn = !wifiOnlyOn },
                                        label = { Text(if (wifiOnlyOn) "Wi-Fi ON" else "Wi-Fi") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_wifi_only_chip")
                                    )
                                    FilterChip(
                                        selected = hasPinLock,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            pinMessage = null
                                            pinInput = ""
                                            showPinLockDialog = true
                                        },
                                        label = { Text(if (hasPinLock) "PIN ON" else "Lock") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_pin_lock_chip")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            playerScope.launch {
                                                val res = CloudUserSyncRepository.pushSnapshot(
                                                    lastVideoId = currentMedia.id,
                                                    lastPositionSec = currentPlaybackSec,
                                                    autoSponsorSkip = false,
                                                    dataSaverEnabled = dataSaverOn,
                                                    wifiOnlyDownload = wifiOnlyOn,
                                                    islamicVocalFilter = vocalFilterActive
                                                )
                                                syncFeedback = res.message
                                            }
                                        },
                                        label = { Text("Sync") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_cloud_sync_chip")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            showMoreOptionsMenu = false
                                            runCatching {
                                                context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }.onFailure {
                                                Toast.makeText(context, "Open system Wireless Display / Cast settings", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        label = { Text("Cast TV") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Cast, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_cast_tv_chip")
                                    )
                                }
                                syncFeedback?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = { showMoreOptionsMenu = false },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Done")
                            }
                        }
                    )
                }

                if (showPinLockDialog) {
                    AlertDialog(
                        onDismissRequest = { showPinLockDialog = false },
                        title = { Text(if (hasPinLock) "Verify or Clear App PIN" else "Set 4–8 Digit App PIN") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = { if (it.length <= 8) pinInput = it.filter(Char::isDigit) },
                                    label = { Text("PIN") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    singleLine = true
                                )
                                pinMessage?.let { msg ->
                                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                if (hasPinLock) {
                                    if (PinBiometricLockHelper.verifyPin(context, pinInput)) {
                                        showPinLockDialog = false
                                    } else {
                                        pinMessage = "Incorrect PIN"
                                    }
                                } else {
                                    if (PinBiometricLockHelper.setPin(context, pinInput)) {
                                        hasPinLock = true
                                        showPinLockDialog = false
                                    } else {
                                        pinMessage = "Enter 4 to 8 digits"
                                    }
                                }
                            }) {
                                Text(if (hasPinLock) "Verify" else "Save PIN")
                            }
                        },
                        dismissButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (hasPinLock) {
                                    OutlinedButton(onClick = {
                                        if (PinBiometricLockHelper.verifyPin(context, pinInput)) {
                                            PinBiometricLockHelper.clearPin(context)
                                            hasPinLock = false
                                            showPinLockDialog = false
                                        } else {
                                            pinMessage = "Enter current PIN to clear"
                                        }
                                    }) {
                                        Text("Clear")
                                    }
                                }
                                TextButton(onClick = { showPinLockDialog = false }) { Text("Close") }
                            }
                        }
                    )
                }

                androidx.compose.animation.AnimatedVisibility(visible = showDubbingPanel) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(10.dp)
                            .testTag("auto_dub_panel"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bilingual Captions & AI Dubbing",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        onToggleDubMuteOriginal(!autoDubState.muteOriginalAudio)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dub_mute_original_btn")
                                ) {
                                    Icon(
                                        imageVector = if (autoDubState.muteOriginalAudio) {
                                            Icons.Filled.VolumeOff
                                        } else {
                                            Icons.Filled.VolumeUp
                                        },
                                        contentDescription = "Toggle mute original audio",
                                        tint = if (autoDubState.muteOriginalAudio) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleDubSubtitles(!autoDubState.showSubtitles) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dub_subtitles_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Subtitles,
                                        contentDescription = "Toggle subtitles overlay",
                                        tint = if (autoDubState.showSubtitles) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = safety.bilingualCaptions,
                                onClick = onToggleBilingualCaptions,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text("Bilingual CC", style = MaterialTheme.typography.labelSmall)
                                },
                                modifier = Modifier.testTag("toggle_bilingual_cc_chip")
                            )
                            FilterChip(
                                selected = autoDubState.voiceEnabled,
                                onClick = { onToggleDubVoice(!autoDubState.voiceEnabled) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.RecordVoiceOver,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (autoDubState.voiceEnabled) {
                                            "AI Voice: ON"
                                        } else {
                                            "Captions Only"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("toggle_dub_voice_chip")
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DubbingLanguage.entries) { lang ->
                                FilterChip(
                                    selected = autoDubState.language == lang,
                                    onClick = { onSelectDubLanguage(lang) },
                                    label = {
                                        Text(lang.label, style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier.testTag("dub_lang_${lang.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voice:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DubVoiceGender.entries.forEach { gender ->
                                FilterChip(
                                    selected = autoDubState.voiceGender == gender,
                                    onClick = { onSelectDubVoiceGender(gender) },
                                    label = {
                                        Text(gender.label, style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("dub_voice_${gender.name.lowercase()}")
                                )
                            }
                        }

                        val statusOrErr = autoDubState.errorText ?: autoDubState.statusText
                        if (!statusOrErr.isNullOrBlank()) {
                            Text(
                                text = statusOrErr,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (autoDubState.errorText != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        } else {
                            Text(
                                text = if (!autoDubState.voiceEnabled) {
                                    "Captions-only mode • Pick a language for bilingual dual-language subtitles."
                                } else if (autoDubState.muteOriginalAudio) {
                                    "Original audio: Auto-Muted • Male/Female AI dubbing active."
                                } else {
                                    "Original audio: Ducked to 8% • Select a language for live voice dub + bilingual captions."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!missingDubVoiceLang.isNullOrBlank()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Missing TTS voice pack: $missingDubVoiceLang",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.onFailure {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("install_tts_voice_pack_btn")
                                    ) {
                                        Text("Install Voice", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Secondary controls moved inside the single top-right 3-dot overlay menu.

                // Togglable AI-powered Video Summary accordion below the player
                VideoSummaryAccordion(
                    currentVideoId = currentMedia.id,
                    summaryState = videoSummaryState,
                    appLanguage = safety.appLanguage,
                    onToggleExpanded = onToggleSummaryExpanded,
                    onRequestSummary = onSummarizeVideo,
                    onSeekToSeconds = { targetSec ->
                        if (playbackMode == PlaybackMode.MP3) {
                            BackgroundAudioController.seekTo(
                                context,
                                targetSec.toLong() * 1000L
                            )
                        } else {
                            seekCommand = System.nanoTime() to targetSec
                        }
                    },
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                )

                // Togglable AI Movie Authenticity (Verified Real vs Non-Verified) & Viewer Comments Analysis
                MovieVerifyCommentsAccordion(
                    currentVideoId = currentMedia.id,
                    state = movieVerificationState,
                    appLanguage = safety.appLanguage,
                    onToggleExpanded = onToggleMovieVerifyExpanded,
                    onRequestVerify = onRequestMovieVerify,
                    isReportedFake = isCurrentMediaReportedFake,
                    onReportFake = { onReportFakeMovie(currentMedia) },
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerOverlayCard(
    remainingSec: Int?,
    endOfVideo: Boolean,
    onSetMinutes: (Int) -> Unit,
    onSetEndOfVideo: (Boolean) -> Unit,
    onExtend5Min: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEB0B0B12),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                RoundedCornerShape(14.dp)
            )
            .testTag("sleep_timer_overlay")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bedtime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildString {
                            append(stringResource(R.string.sleep_timer_title))
                            if (endOfVideo) {
                                append(" • ")
                                append(stringResource(R.string.sleep_timer_end_of_video))
                            } else if (remainingSec != null) {
                                append(" • ")
                                append(MediaApiClient.formatDuration(remainingSec.toLong()))
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (remainingSec != null) {
                        TextButton(
                            onClick = onExtend5Min,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("sleep_timer_extend_5m_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.sleep_timer_extend_5m),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_sleep_timer),
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val offSelected = remainingSec == null && !endOfVideo
                FilterChip(
                    selected = offSelected,
                    onClick = { onSetMinutes(0) },
                    label = { Text(stringResource(R.string.sleep_timer_off), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("player_sleep_opt_0")
                )
                listOf(15, 30, 45, 60).forEach { mins ->
                    val selected = !endOfVideo && remainingSec != null && when (mins) {
                        15 -> remainingSec in 1..900
                        30 -> remainingSec in 901..1800
                        45 -> remainingSec in 1801..2700
                        else -> remainingSec > 2700
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSetMinutes(mins) },
                        label = { Text("${mins}m", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.testTag("player_sleep_opt_$mins")
                    )
                }
                FilterChip(
                    selected = endOfVideo,
                    onClick = { onSetEndOfVideo(!endOfVideo) },
                    label = { Text(stringResource(R.string.sleep_timer_end_of_video), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("player_sleep_opt_end_video")
                )
            }
        }
    }
}

@Composable
private fun AbLoopOverlayCard(
    currentSec: Int,
    loopA: Int?,
    loopB: Int?,
    onUpdateAbLoop: (Int?, Int?) -> Unit,
    onJumpToA: (Int) -> Unit,
    onClose: () -> Unit
) {
    var startDraft by remember(loopA) { mutableStateOf(loopA?.toString() ?: "") }
    var endDraft by remember(loopB) { mutableStateOf(loopB?.toString() ?: "") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE60B0B12),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                RoundedCornerShape(14.dp)
            )
            .testTag("ab_loop_overlay")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "A-B Loop • Now: ${
                            MediaApiClient.formatDuration(currentSec.toLong()).ifBlank { "${currentSec}s" }
                        }",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val jumpTarget = startDraft.toIntOrNull()
                    if (jumpTarget != null) {
                        TextButton(
                            onClick = { onJumpToA(jumpTarget) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("ab_loop_jump_a_btn")
                        ) {
                            Text("Jump A", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(
                        onClick = {
                            startDraft = ""
                            endDraft = ""
                            onUpdateAbLoop(null, null)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("ab_loop_clear_btn")
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close A-B Loop overlay",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = startDraft,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        startDraft = digits
                        onUpdateAbLoop(digits.toIntOrNull(), endDraft.toIntOrNull())
                    },
                    label = { Text("Start A (s)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_loop_input_a")
                )

                OutlinedTextField(
                    value = endDraft,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        endDraft = digits
                        onUpdateAbLoop(startDraft.toIntOrNull(), digits.toIntOrNull())
                    },
                    label = { Text("End B (s)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ab_loop_input_b")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val captured = currentSec.coerceAtLeast(0)
                        startDraft = captured.toString()
                        val bVal = endDraft.toIntOrNull()
                        val adjustedB = if (bVal != null && bVal <= captured) null else bVal
                        if (adjustedB == null && bVal != null) endDraft = ""
                        onUpdateAbLoop(captured, adjustedB)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ab_loop_set_a_btn")
                ) {
                    Text("Set A (${currentSec}s)", style = MaterialTheme.typography.labelMedium)
                }

                Button(
                    onClick = {
                        val captured = currentSec.coerceAtLeast(0)
                        endDraft = captured.toString()
                        val aVal = startDraft.toIntOrNull() ?: 0
                        if (startDraft.isBlank()) startDraft = aVal.toString()
                        onUpdateAbLoop(aVal, captured)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ab_loop_set_b_btn")
                ) {
                    Text(
                        "Set B (${currentSec}s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingMiniPlayerBar(
    currentMedia: MediaItem,
    onExpand: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    isAudioMode: Boolean = false,
    isAudioPlaying: Boolean = false,
    onToggleAudioPlayPause: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onExpand)
            .testTag("floating_mini_player"),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isAudioMode) "🎵 ${currentMedia.title}" else currentMedia.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isAudioMode) {
                        "${currentMedia.channel} • MP3 Audio • Tap to open"
                    } else {
                        "${currentMedia.channel} • Tap to expand"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isAudioMode && onToggleAudioPlayPause != null) {
                IconButton(onClick = onToggleAudioPlayPause) {
                    Icon(
                        imageVector = if (isAudioPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = if (isAudioPlaying) {
                            "Pause background audio"
                        } else {
                            "Play background audio"
                        }
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.cd_next))
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close mini player")
            }
        }
    }
}

private const val YOUTUBE_EMBED_REFERER_ORIGIN = "https://www.youtube.com"

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeWebPlayer(
    videoId: String,
    reloadNonce: Int,
    safety: SafetySettings,
    audioVolumePercent: Int,
    seekCommand: Pair<Long, Int>?,
    isPausedCommand: Pair<Long, Boolean>? = null,
    startPositionSec: Int = 0,
    forceSoftwareLayer: Boolean = false,
    onTimeUpdate: (Int) -> Unit,
    onPlayStateChanged: (Boolean) -> Unit,
    onVideoDimensions: (Int, Int) -> Unit = { _, _ -> },
    onEnded: () -> Unit,
    onRendererGone: () -> Unit = {},
    onError: (Int) -> Unit
) {
    if (!WebViewRuntimeGuard.canSafelyUseWebView()) {
        val latestOnRendererGoneGuard by rememberUpdatedState(onRendererGone)
        LaunchedEffect(videoId, reloadNonce) {
            latestOnRendererGoneGuard()
        }
        return
    }
    val context = LocalContext.current
    val webViewHolder = remember { mutableStateOf<WebView?>(null) }
    val isWebViewDestroyed = remember { AtomicBoolean(false) }
    val isWatchFallbackMode = remember(videoId, reloadNonce) { AtomicBoolean(false) }
    val safeVideoId = remember(videoId) { videoId.replace(Regex("[^a-zA-Z0-9_-]"), "") }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // Freeze initial start position per video/reload so playback progress ticks NEVER trigger a WebView reload!
    val initialStartSec = remember(safeVideoId, reloadNonce) { startPositionSec.coerceAtLeast(0) }
    val tagKey = "${safeVideoId}_$reloadNonce"

    val latestOnTimeUpdate by rememberUpdatedState(onTimeUpdate)
    val latestOnPlayStateChanged by rememberUpdatedState(onPlayStateChanged)
    val latestOnVideoDimensions by rememberUpdatedState(onVideoDimensions)
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnRendererGone by rememberUpdatedState(onRendererGone)
    val latestOnError by rememberUpdatedState(onError)
    val latestSafety by rememberUpdatedState(safety)
    val latestVolumePercent by rememberUpdatedState(audioVolumePercent)

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun dismissCustomFullscreenView() {
        val act = context as? Activity
        val decor = act?.window?.decorView as? FrameLayout
        customFullscreenView?.let { v ->
            runCatching { decor?.removeView(v) }
        }
        customFullscreenView = null
        runCatching { customFullscreenCallback?.onCustomViewHidden() }
        customFullscreenCallback = null
        act?.let { a ->
            runCatching {
                a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(a.window, a.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val embedHtml = remember(safeVideoId, reloadNonce, safety.hdClarity) {
        buildAdShieldedYouTubeHtml(
            videoId = safeVideoId,
            hdClarity = safety.hdClarity,
            playbackSpeed = safety.playbackSpeed,
            startPositionSec = initialStartSec,
            videoFillCrop = safety.videoFillCrop
        )
    }

    LaunchedEffect(safety.videoFillCrop) {
        if (isWebViewDestroyed.get()) return@LaunchedEffect
        runCatching {
            webViewHolder.value?.evaluateJavascript(
                "window.__setVideoFitMode && window.__setVideoFitMode(${safety.videoFillCrop});",
                null
            )
        }
    }

    LaunchedEffect(safety.playbackSpeed, safety.abLoopA, safety.abLoopB) {
        if (isWebViewDestroyed.get()) return@LaunchedEffect
        val wv = webViewHolder.value ?: return@LaunchedEffect
        val aVal = safety.abLoopA ?: -1
        val bVal = safety.abLoopB ?: -1
        runCatching {
            wv.evaluateJavascript(
                "window.__setPlaybackParams && window.__setPlaybackParams(${safety.playbackSpeed}, $aVal, $bVal);",
                null
            )
        }
    }

    LaunchedEffect(audioVolumePercent) {
        if (isWebViewDestroyed.get()) return@LaunchedEffect
        runCatching {
            webViewHolder.value?.evaluateJavascript(
                "window.__setAudioDuck && window.__setAudioDuck($audioVolumePercent);",
                null
            )
        }
    }

    LaunchedEffect(seekCommand) {
        if (isWebViewDestroyed.get()) return@LaunchedEffect
        val target = seekCommand?.second ?: return@LaunchedEffect
        runCatching {
            webViewHolder.value?.evaluateJavascript(
                "window.__seekTo && window.__seekTo($target);",
                null
            )
        }
    }

    LaunchedEffect(isPausedCommand) {
        if (isWebViewDestroyed.get()) return@LaunchedEffect
        val paused = isPausedCommand?.second ?: return@LaunchedEffect
        runCatching {
            webViewHolder.value?.evaluateJavascript(
                "window.__setPaused && window.__setPaused($paused);",
                null
            )
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                visibility = View.VISIBLE
                setBackgroundColor(AndroidColor.BLACK)
                if (forceSoftwareLayer || !WebViewRuntimeGuard.hasHardwareRenderNode) {
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                } else {
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.allowContentAccess = true
                settings.setSupportMultipleWindows(false)
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, true)
                    cm.setCookie("https://www.youtube.com", "SOCS=CAI; Path=/; Secure")
                    cm.setCookie("https://www.youtube.com", "CONSENT=YES+cb; Path=/; Secure")
                    cm.setCookie("https://m.youtube.com", "SOCS=CAI; Path=/; Secure")
                    cm.setCookie("https://m.youtube.com", "CONSENT=YES+cb; Path=/; Secure")
                    cm.setCookie("https://www.youtube-nocookie.com", "SOCS=CAI; Path=/; Secure")
                    cm.setCookie(
                        "https://www.youtube-nocookie.com",
                        "CONSENT=YES+cb; Path=/; Secure"
                    )
                    cm.flush()
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view == null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        dismissCustomFullscreenView()
                        val act = ctx as? Activity
                        val decor = act?.window?.decorView as? FrameLayout
                        if (decor != null) {
                            view.setBackgroundColor(AndroidColor.BLACK)
                            decor.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            customFullscreenView = view
                            customFullscreenCallback = callback
                            runCatching {
                                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                                controller.systemBarsBehavior =
                                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                controller.hide(WindowInsetsCompat.Type.systemBars())
                            }
                        } else {
                            callback?.onCustomViewHidden()
                        }
                    }

                    override fun onHideCustomView() {
                        dismissCustomFullscreenView()
                    }
                }
                webViewClient = object : WebViewClient() {
                    private val allowedDomains = listOf(
                        "youtube-nocookie.com",
                        "youtube.com",
                        "youtu.be",
                        "googlevideo.com",
                        "ytimg.com",
                        "ggpht.com",
                        "gstatic.com"
                    )

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val rawUrl = request?.url?.toString()?.lowercase().orEmpty()
                        val host = request?.url?.host?.lowercase().orEmpty()
                        // Strictly block Google Sign-In, bot captcha, and help pages so the app NEVER asks users to sign in.
                        if (
                            host.contains("accounts.google.com") ||
                            host.contains("support.google.com") ||
                            rawUrl.contains("/signin") ||
                            rawUrl.contains("servicelogin") ||
                            rawUrl.contains("/sorry/") ||
                            rawUrl.contains("challenge/")
                        ) {
                            post { latestOnError(150) }
                            return true
                        }
                        if (rawUrl.contains("/watch?v=")) {
                            // Permit the active video in Clean Mobile Watch fallback mode; block off-video redirects
                            val matchesCurrentVideo = safeVideoId.isNotEmpty() &&
                                rawUrl.contains("v=${safeVideoId.lowercase()}")
                            if (isWatchFallbackMode.get() && matchesCurrentVideo) {
                                return false
                            }
                            return true
                        }
                        val allowed = allowedDomains.any { domain ->
                            host == domain || host.endsWith(".$domain")
                        }
                        return !allowed
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (isWebViewDestroyed.get()) return
                        val lowerUrl = url?.lowercase().orEmpty()
                        if (isWatchFallbackMode.get() && lowerUrl.contains("m.youtube.com/watch")) {
                            val js = buildCleanMobileWatchOverlayJs(
                                playbackSpeed = latestSafety.playbackSpeed,
                                abLoopA = latestSafety.abLoopA ?: -1,
                                abLoopB = latestSafety.abLoopB ?: -1,
                                volumePercent = latestVolumePercent,
                                startPositionSec = initialStartSec,
                                videoFillCrop = latestSafety.videoFillCrop
                            )
                            runCatching { view?.evaluateJavascript(js, null) }
                        } else {
                            runCatching {
                                view?.evaluateJavascript(
                                    "window.__setVideoFitMode && window.__setVideoFitMode(${latestSafety.videoFillCrop});",
                                    null
                                )
                            }
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (isWebViewDestroyed.get()) return
                        if (request?.isForMainFrame == true) {
                            // Never expose Chromium's white "Webpage not available" error page to users
                            runCatching {
                                view?.stopLoading()
                                view?.loadDataWithBaseURL(
                                    YOUTUBE_EMBED_REFERER_ORIGIN,
                                    "<html><body style='margin:0;background:#000000;'></body></html>",
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                            mainHandler.post { latestOnError(-1) }
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (isWebViewDestroyed.get()) return
                        val status = errorResponse?.statusCode ?: 0
                        if (request?.isForMainFrame == true && status >= 400) {
                            runCatching {
                                view?.stopLoading()
                                view?.loadDataWithBaseURL(
                                    YOUTUBE_EMBED_REFERER_ORIGIN,
                                    "<html><body style='margin:0;background:#000000;'></body></html>",
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                            mainHandler.post { latestOnError(status) }
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        WebViewRuntimeGuard.rendererUnstable = true
                        dismissCustomFullscreenView()
                        if (isWebViewDestroyed.compareAndSet(false, true)) {
                            runCatching {
                                (view?.parent as? ViewGroup)?.removeView(view)
                                view?.destroy()
                            }
                        }
                        if (webViewHolder.value === view) {
                            webViewHolder.value = null
                        }
                        mainHandler.post { latestOnRendererGone() }
                        return true
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onTimeUpdate(sec: Int) {
                            mainHandler.post { latestOnTimeUpdate(sec) }
                        }

                        @JavascriptInterface
                        fun onPlayStateChanged(playing: Boolean) {
                            mainHandler.post { latestOnPlayStateChanged(playing) }
                        }

                        @JavascriptInterface
                        fun onPlayerEnded() {
                            mainHandler.post { latestOnEnded() }
                        }

                        @JavascriptInterface
                        fun onEmbedRestricted(code: Int) {
                            mainHandler.post {
                                if (isWebViewDestroyed.get()) return@post
                                val wv = webViewHolder.value
                                // Stage C: Automatic Clean Mobile Watch Fallback (bypasses owner embed Error 101/150/152/153 with zero login!)
                                if (wv != null && safeVideoId.isNotEmpty() && isWatchFallbackMode.compareAndSet(false, true)) {
                                    val tParam = if (startPositionSec > 0) "&t=${startPositionSec}s" else ""
                                    runCatching {
                                        wv.loadUrl("https://m.youtube.com/watch?v=$safeVideoId&app=m$tParam")
                                    }.onFailure {
                                        latestOnError(code)
                                    }
                                } else {
                                    latestOnError(code)
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onPlayerError(code: Int) {
                            mainHandler.post { latestOnError(code) }
                        }

                        @JavascriptInterface
                        fun onVideoDimensions(width: Int, height: Int) {
                            if (width > 0 && height > 0) {
                                mainHandler.post { latestOnVideoDimensions(width, height) }
                            }
                        }
                    },
                    "VenomAndroidBridge"
                )
                tag = tagKey
                webViewHolder.value = this
                loadDataWithBaseURL(
                    YOUTUBE_EMBED_REFERER_ORIGIN,
                    embedHtml,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { wv ->
            if (isWebViewDestroyed.get()) return@AndroidView
            wv.visibility = View.VISIBLE
            if (wv.tag != tagKey) {
                wv.tag = tagKey
                isWatchFallbackMode.set(false)
                runCatching {
                    wv.loadDataWithBaseURL(
                        YOUTUBE_EMBED_REFERER_ORIGIN,
                        embedHtml,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        },
        onRelease = { wv ->
            dismissCustomFullscreenView()
            if (isWebViewDestroyed.compareAndSet(false, true)) {
                runCatching {
                    wv.evaluateJavascript(
                        "window.safeDestroyYtPlayer && window.safeDestroyYtPlayer();",
                        null
                    )
                    wv.onPause()
                    wv.stopLoading()
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                }
            }
            if (webViewHolder.value === wv) {
                webViewHolder.value = null
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun buildCleanMobileWatchOverlayJs(
    playbackSpeed: Float,
    abLoopA: Int,
    abLoopB: Int,
    volumePercent: Int,
    startPositionSec: Int,
    videoFillCrop: Boolean = false
): String {
    val safeSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
    val safeVol = volumePercent.coerceIn(0, 100)
    val initialFitMode = if (videoFillCrop) "cover" else "contain"
    return """
        (function() {
          if (window.__tricka4ifWatchInjected) return;
          window.__tricka4ifWatchInjected = true;
          var targetSpeed = $safeSpeed, loopA = $abLoopA, loopB = $abLoopB, targetVol = $safeVol;
          var initialStartSec = $startPositionSec, didInitialSeek = false;
          var fitCover = $videoFillCrop;
          var reportedW = 0, reportedH = 0;
          var isDisposed = false, hasPlayed = false, loginBlockedTicks = 0;

          function injectShieldStyle() {
            if (document.getElementById('tricka4if-watch-shield')) return;
            var style = document.createElement('style');
            style.id = 'tricka4if-watch-shield';
            style.textContent = [
              'html, body { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; width: 100% !important; height: 100% !important; }',
              'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-pivot-bar-renderer, ytm-watch-below-the-player, ytm-single-column-watch-next-results-renderer, ytm-item-section-renderer, ytm-engagement-panel-section-list-renderer, ytm-mealbar-promo-renderer, tp-yt-paper-dialog, .ytm-autonav-bar, .open-in-app-banner, .ytp-pause-overlay, .ytp-endscreen-content, .ytp-ce-element, .ytp-watermark, .ytp-youtube-button, .ytp-chrome-top, .ytm-upsell-dialog-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
              '#player-container-id, #movie_player, .html5-video-player { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; max-height: 100vh !important; z-index: 2147483647 !important; background: #000 !important; margin: 0 !important; padding: 0 !important; }',
              'video.html5-main-video, #movie_player video { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; object-fit: $initialFitMode !important; background: #000 !important; }'
            ].join('\n');
            (document.head || document.documentElement).appendChild(style);
          }

          function findVideo() {
            return document.querySelector('#movie_player video') || document.querySelector('video.html5-main-video') || document.querySelector('video');
          }

          function applyFitModeToVideo(v) {
            if (!v) return;
            try {
              v.style.setProperty('object-fit', fitCover ? 'cover' : 'contain', 'important');
              v.style.setProperty('width', '100vw', 'important');
              v.style.setProperty('height', '100vh', 'important');
            } catch (e) {}
          }

          function emitVideoDimensions(v) {
            if (!v || !v.videoWidth || !v.videoHeight) return;
            if (v.videoWidth !== reportedW || v.videoHeight !== reportedH) {
              reportedW = v.videoWidth;
              reportedH = v.videoHeight;
              if (window.VenomAndroidBridge && window.VenomAndroidBridge.onVideoDimensions) {
                window.VenomAndroidBridge.onVideoDimensions(reportedW, reportedH);
              }
            }
          }

          function dismissPopupsAndSkipAds(vid) {
            try {
              var skipBtns = document.querySelectorAll('.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, .videoAdUiSkipButton');
              for (var i = 0; i < skipBtns.length; i++) { skipBtns[i].click(); }
              var playerEl = document.querySelector('#movie_player, .html5-video-player');
              if (playerEl && (playerEl.classList.contains('ad-showing') || playerEl.classList.contains('ad-interrupting'))) {
                if (vid) {
                  vid.muted = true;
                  if (isFinite(vid.duration) && vid.duration > 0.5 && vid.currentTime < vid.duration - 0.3) {
                    vid.currentTime = vid.duration - 0.1;
                  }
                }
                return true;
              }
            } catch (e) {}
            return false;
          }

          function applyAudioAndSpeed(vid, isAd) {
            if (!vid || isAd) return;
            try {
              if (Math.abs(vid.playbackRate - targetSpeed) > 0.01) vid.playbackRate = targetSpeed;
              if (targetVol <= 0) {
                vid.muted = true;
              } else {
                vid.muted = false;
                vid.volume = Math.max(0, Math.min(1, targetVol / 100));
              }
            } catch (e) {}
          }

          window.__setPlaybackParams = function(speed, a, b) {
            targetSpeed = speed; loopA = a; loopB = b;
            var v = findVideo();
            if (v) { try { v.playbackRate = speed; } catch (e) {} }
          };
          window.__setVideoFitMode = function(fillCrop) {
            fitCover = !!fillCrop;
            applyFitModeToVideo(findVideo());
          };
          window.__setAudioDuck = function(vol) {
            targetVol = vol;
            applyAudioAndSpeed(findVideo(), false);
          };
          window.__seekTo = function(sec) {
            var v = findVideo();
            if (v) { try { v.currentTime = sec; } catch (e) {} }
          };
          window.__setPaused = function(paused) {
            var v = findVideo();
            if (v) { try { if (paused) v.pause(); else v.play(); } catch (e) {} }
          };

          var boundVideo = null;
          function bindVideoEvents(v) {
            if (!v || boundVideo === v) return;
            boundVideo = v;
            v.setAttribute('playsinline', '');
            v.setAttribute('webkit-playsinline', '');
            applyFitModeToVideo(v);
            emitVideoDimensions(v);
            v.addEventListener('loadedmetadata', function() { emitVideoDimensions(v); });
            v.addEventListener('resize', function() { emitVideoDimensions(v); });
            v.addEventListener('playing', function() {
              hasPlayed = true;
              applyFitModeToVideo(v);
              emitVideoDimensions(v);
              if (!didInitialSeek && initialStartSec > 1 && isFinite(v.duration) && initialStartSec < v.duration - 1) {
                didInitialSeek = true;
                try { v.currentTime = initialStartSec; } catch (e) {}
              }
              if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayStateChanged) {
                window.VenomAndroidBridge.onPlayStateChanged(true);
              }
            });
            v.addEventListener('pause', function() {
              if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayStateChanged) {
                window.VenomAndroidBridge.onPlayStateChanged(false);
              }
            });
            v.addEventListener('ended', function() {
              if (!dismissPopupsAndSkipAds(v) && window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayerEnded) {
                window.VenomAndroidBridge.onPlayerEnded();
              }
            });
          }

          var watchStallTimer = setTimeout(function() {
            if (!isDisposed && !hasPlayed) {
              var v = findVideo();
              if (!v || (v.readyState < 2 && v.paused)) {
                if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayerError) {
                  window.VenomAndroidBridge.onPlayerError(150);
                }
              }
            }
          }, 12000);

          var tickTimer = setInterval(function() {
            if (isDisposed) return;
            injectShieldStyle();
            var v = findVideo();
            if (v) {
              bindVideoEvents(v);
              var isAd = dismissPopupsAndSkipAds(v);
              applyAudioAndSpeed(v, isAd);
              if (!hasPlayed && v.paused && v.readyState >= 1) {
                try {
                  var p = v.play();
                  if (p && typeof p.catch === 'function') {
                    p.catch(function() {
                      v.muted = true;
                      v.play().catch(function() {});
                    });
                  }
                } catch (e) {}
              }
              if (!v.paused && !isAd && isFinite(v.currentTime)) {
                hasPlayed = true;
                if (window.VenomAndroidBridge && window.VenomAndroidBridge.onTimeUpdate) {
                  window.VenomAndroidBridge.onTimeUpdate(Math.floor(v.currentTime));
                }
                if (loopA >= 0 && loopB > loopA && v.currentTime >= loopB) {
                  try { v.currentTime = loopA; } catch (e) {}
                }
              }
            } else {
              var bodyText = (document.body && document.body.innerText || '').toLowerCase();
              if (
                bodyText.indexOf('sign in to confirm') !== -1 ||
                bodyText.indexOf('not a bot') !== -1 ||
                bodyText.indexOf('confirm your age') !== -1 ||
                bodyText.indexOf('video unavailable') !== -1
              ) {
                loginBlockedTicks++;
                if (loginBlockedTicks >= 3 && window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayerError) {
                  clearInterval(tickTimer);
                  window.VenomAndroidBridge.onPlayerError(150);
                }
              }
            }
          }, 400);

          window.safeDestroyYtPlayer = function() {
            isDisposed = true;
            clearTimeout(watchStallTimer);
            clearInterval(tickTimer);
            try { var v = findVideo(); if (v) v.pause(); } catch (e) {}
          };

          injectShieldStyle();
        })();
    """.trimIndent()
}

private fun buildAdShieldedYouTubeHtml(
    videoId: String,
    hdClarity: Boolean,
    playbackSpeed: Float,
    startPositionSec: Int = 0,
    videoFillCrop: Boolean = false
): String {
    val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "")
    val startParam = if (startPositionSec > 0) "&start=$startPositionSec" else ""
    val encodedOrigin = "https%3A%2F%2Fwww.youtube.com"
    val bodyClassAttr = if (videoFillCrop) " class=\"fill-crop\"" else ""
    val iframeSrc =
        "https://www.youtube.com/embed/$safeId?autoplay=1&playsinline=1&enablejsapi=1&rel=0&modestbranding=1&iv_load_policy=3$startParam&origin=$encodedOrigin&widget_referrer=$encodedOrigin"
    return """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
          <meta name="referrer" content="strict-origin-when-cross-origin"/>
          <style>
            * { box-sizing: border-box; }
            html, body, #tricka4if-yt-iframe-host {
              margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden;
              position: relative;
            }
            #yt-embed-frame, #tricka4if-yt-iframe-host iframe {
              position: absolute;
              inset: 0;
              width: 100% !important;
              height: 100% !important;
              border: 0;
              display: block;
              background: #000;
              transform-origin: center center;
              transition: transform 0.2s ease-out;
            }
            body.fill-crop #yt-embed-frame, body.fill-crop #tricka4if-yt-iframe-host iframe {
              transform: scale(1.16);
            }
          </style>
        </head>
        <body$bodyClassAttr>
          <div id="tricka4if-yt-iframe-host">
            <iframe
              id="yt-embed-frame"
              src="$iframeSrc"
              allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen; web-share"
              allowfullscreen
              referrerpolicy="strict-origin-when-cross-origin"
            ></iframe>
          </div>
          <script>
            var ytPlayer = null;
            var loopA = -1, loopB = -1, targetSpeed = $playbackSpeed, initialStartSec = $startPositionSec;
            var preferHd = ${if (hdClarity) "true" else "false"};
            var isDisposed = false;
            var hasStartedPlaying = false;
            var pollTimerId = null;
            var stallWatchdogId = null;
            function armStallWatchdog(ms) {
              if (stallWatchdogId !== null) clearTimeout(stallWatchdogId);
              stallWatchdogId = setTimeout(function() {
                if (!isDisposed && !hasStartedPlaying && window.VenomAndroidBridge) {
                  if (window.VenomAndroidBridge.onEmbedRestricted) {
                    window.VenomAndroidBridge.onEmbedRestricted(150);
                  } else if (window.VenomAndroidBridge.onPlayerError) {
                    window.VenomAndroidBridge.onPlayerError(150);
                  }
                }
              }, ms);
            }
            armStallWatchdog(7500);
            window.safeDestroyYtPlayer = function() {
              isDisposed = true;
              if (stallWatchdogId !== null) {
                clearTimeout(stallWatchdogId);
                stallWatchdogId = null;
              }
              if (pollTimerId !== null) {
                clearInterval(pollTimerId);
                pollTimerId = null;
              }
              try {
                if (ytPlayer) {
                  var iframe = typeof ytPlayer.getIframe === 'function' ? ytPlayer.getIframe() : null;
                  if (typeof ytPlayer.destroy === 'function') {
                    if (!iframe || (iframe.parentNode && iframe.parentNode.contains(iframe))) {
                      ytPlayer.destroy();
                    }
                  }
                  ytPlayer = null;
                }
              } catch (e) { ytPlayer = null; }
            };
            window.__setVideoFitMode = function(fillCrop) {
              try {
                if (document.body) {
                  if (fillCrop) document.body.classList.add('fill-crop');
                  else document.body.classList.remove('fill-crop');
                }
                if (ytPlayer && typeof ytPlayer.setSize === 'function') {
                  ytPlayer.setSize(window.innerWidth || 640, window.innerHeight || 360);
                }
              } catch (e) {}
            };
            window.addEventListener('resize', function() {
              try {
                if (ytPlayer && typeof ytPlayer.setSize === 'function') {
                  ytPlayer.setSize(window.innerWidth || 640, window.innerHeight || 360);
                }
              } catch (e) {}
            });
            window.__setPlaybackParams = function(speed, a, b) {
              targetSpeed = speed; loopA = a; loopB = b;
              try { if (ytPlayer && ytPlayer.setPlaybackRate) ytPlayer.setPlaybackRate(speed); } catch (e) {}
            };
            window.__setHdClarity = function(hd) {
              preferHd = !!hd;
              if (preferHd && ytPlayer) {
                try {
                  if (ytPlayer.setPlaybackQualityRange) ytPlayer.setPlaybackQualityRange('hd720', 'hd1080');
                  if (ytPlayer.setPlaybackQuality) ytPlayer.setPlaybackQuality('hd1080');
                } catch (e) {}
              }
            };
            window.__setAudioDuck = function(vol) {
              try {
                if (ytPlayer) {
                  if (vol <= 0 && ytPlayer.mute) {
                    ytPlayer.mute();
                  } else {
                    if (ytPlayer.unMute) ytPlayer.unMute();
                    if (ytPlayer.setVolume) ytPlayer.setVolume(vol);
                  }
                }
              } catch (e) {}
            };
            window.__seekTo = function(sec) {
              try { if (ytPlayer && ytPlayer.seekTo) ytPlayer.seekTo(sec, true); } catch (e) {}
            };
            window.__setPaused = function(paused) {
              try {
                if (ytPlayer) {
                  if (paused && ytPlayer.pauseVideo) ytPlayer.pauseVideo();
                  else if (!paused && ytPlayer.playVideo) ytPlayer.playVideo();
                }
              } catch (e) {}
            };
            pollTimerId = setInterval(function() {
              if (!isDisposed && ytPlayer && ytPlayer.getCurrentTime) {
                var state = typeof ytPlayer.getPlayerState === 'function' ? ytPlayer.getPlayerState() : 1;
                if (state !== 1) return;
                hasStartedPlaying = true;
                var t = ytPlayer.getCurrentTime();
                if (!isNaN(t) && window.VenomAndroidBridge && window.VenomAndroidBridge.onTimeUpdate) {
                  window.VenomAndroidBridge.onTimeUpdate(Math.floor(t));
                }
                if (loopA >= 0 && loopB > loopA && t >= loopB) {
                  ytPlayer.seekTo(loopA, true);
                }
              }
            }, 350);
            var triedNoCookieFallback = false;
            var tag = document.createElement('script');
            tag.src = 'https://www.youtube.com/iframe_api';
            document.head.appendChild(tag);
            function bindPlayer(frameId, ytHost) {
              try {
                ytPlayer = new YT.Player(frameId, {
                  width: '100%',
                  height: '100%',
                  host: ytHost,
                  events: {
                    onReady: function(e) {
                      try {
                        if (typeof e.target.setSize === 'function') {
                          e.target.setSize(window.innerWidth || 640, window.innerHeight || 360);
                        }
                        if (preferHd) {
                          if (typeof e.target.setPlaybackQualityRange === 'function') {
                            e.target.setPlaybackQualityRange('hd720', 'hd1080');
                          }
                          if (typeof e.target.setPlaybackQuality === 'function') {
                            e.target.setPlaybackQuality('hd1080');
                          }
                        }
                        e.target.setPlaybackRate(targetSpeed);
                        if (initialStartSec > 0 && e.target.seekTo) {
                          e.target.seekTo(initialStartSec, true);
                        }
                        e.target.playVideo();
                      } catch (err) {}
                    },
                    onStateChange: function(e) {
                      if (e.data === 1 || e.data === 3) {
                        if (preferHd) {
                          try {
                            if (typeof e.target.setPlaybackQualityRange === 'function') {
                              e.target.setPlaybackQualityRange('hd720', 'hd1080');
                            }
                            if (typeof e.target.setPlaybackQuality === 'function') {
                              e.target.setPlaybackQuality('hd1080');
                            }
                          } catch (err) {}
                        }
                      }
                      if (e.data === 1) {
                        hasStartedPlaying = true;
                        if (stallWatchdogId !== null) {
                          clearTimeout(stallWatchdogId);
                          stallWatchdogId = null;
                        }
                      } else if ((e.data === 3 || e.data === 5) && !hasStartedPlaying) {
                        armStallWatchdog(6500);
                      }
                      if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayStateChanged) {
                        window.VenomAndroidBridge.onPlayStateChanged(e.data === 1);
                      }
                      if (e.data === 0 && window.VenomAndroidBridge) {
                        window.VenomAndroidBridge.onPlayerEnded();
                      }
                    },
                    onError: function(e) {
                      var code = Number(e.data || 0);
                      if (!triedNoCookieFallback && (code === 152 || code === 153)) {
                        triedNoCookieFallback = true;
                        armStallWatchdog(5000);
                        try {
                          if (ytPlayer && ytPlayer.destroy) ytPlayer.destroy();
                        } catch (err) {}
                        var hostDiv = document.getElementById('tricka4if-yt-iframe-host');
                        if (hostDiv) {
                          hostDiv.innerHTML = '<iframe id="yt-embed-frame" src="https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&playsinline=1&enablejsapi=1&rel=0&modestbranding=1&iv_load_policy=3$startParam&origin=$encodedOrigin&widget_referrer=$encodedOrigin" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen; web-share" allowfullscreen referrerpolicy="strict-origin-when-cross-origin"></iframe>';
                          bindPlayer('yt-embed-frame', 'https://www.youtube-nocookie.com');
                          return;
                        }
                      }
                      if (window.VenomAndroidBridge) {
                        if ((code === 101 || code === 150 || code === 152 || code === 153) && window.VenomAndroidBridge.onEmbedRestricted) {
                          window.VenomAndroidBridge.onEmbedRestricted(code);
                        } else if (window.VenomAndroidBridge.onPlayerError) {
                          window.VenomAndroidBridge.onPlayerError(code);
                        }
                      }
                    }
                  }
                });
              } catch (e) {}
            }
            function onYouTubeIframeAPIReady() {
              bindPlayer('yt-embed-frame', 'https://www.youtube.com');
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}

@Composable
private fun NativeDspMediaPlayer(
    media: MediaItem,
    safety: SafetySettings,
    thermalGuard: ThermalGuardSnapshot = ThermalGuardSnapshot(),
    audioVolumePercent: Int,
    seekCommand: Pair<Long, Int>?,
    hideHud: Boolean = false,
    isStreamLoading: Boolean = false,
    streamStateFeedback: String = "",
    externalPlayPauseToggleTick: Long = 0L,
    onToggleVideoFillCrop: () -> Unit = {},
    onTimeUpdate: (Int) -> Unit,
    onPlayStateChanged: (Boolean) -> Unit,
    onPreparedChanged: (Boolean) -> Unit = {},
    onVideoSizeChanged: (Int, Int) -> Unit = { _, _ -> },
    onFaceScanResult: (FaceScanResult) -> Unit = {},
    onEnded: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val latestOnTimeUpdate by rememberUpdatedState(onTimeUpdate)
    val latestOnPlayStateChanged by rememberUpdatedState(onPlayStateChanged)
    val latestOnPreparedChanged by rememberUpdatedState(onPreparedChanged)
    val latestOnVideoSizeChanged by rememberUpdatedState(onVideoSizeChanged)
    val latestOnFaceScanResult by rememberUpdatedState(onFaceScanResult)
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnError by rememberUpdatedState(onError)
    val latestSafety by rememberUpdatedState(safety)
    val latestThermalGuard by rememberUpdatedState(thermalGuard)
    val isAudioOnly = media.mimeType?.startsWith("audio/") == true
    var isImmersiveLandscape by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (isImmersiveLandscape) {
                (context as? Activity)?.let { act ->
                    runCatching {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        WindowCompat.getInsetsController(act.window, act.window.decorView)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
    }

    val candidateEntries = remember(
        media.id,
        media.localFilePath,
        media.streamUrl,
        media.audioUrl,
        media.streamCandidates,
        media.streamUserAgents
    ) {
        val list = mutableListOf<Pair<String, String>>()
        val seen = HashSet<String>()
        fun addCandidate(url: String?, ua: String?) {
            val u = url?.trim().orEmpty()
            if (u.isNotEmpty() && seen.add(u)) {
                list.add(u to ua.orEmpty())
            }
        }
        addCandidate(media.localFilePath, "")
        addCandidate(media.streamUrl, media.streamUserAgents.firstOrNull())
        media.streamCandidates.forEachIndexed { idx, url ->
            addCandidate(url, media.streamUserAgents.getOrNull(idx))
        }
        addCandidate(media.audioUrl, media.streamUserAgents.firstOrNull())
        list
    }
    var candidateIdx by remember(media.id, candidateEntries) { mutableIntStateOf(0) }
    val activeCandidate = candidateEntries.getOrNull(candidateIdx)
    val dataSource = activeCandidate?.first.orEmpty()
    val candidateUserAgent = activeCandidate?.second.orEmpty().ifBlank {
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    }

    var player by remember(media.id, dataSource) { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember { mutableStateOf<Surface?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var equalizer by remember(media.id, dataSource) { mutableStateOf<Equalizer?>(null) }
    var enhancer by remember(media.id, dataSource) { mutableStateOf<LoudnessEnhancer?>(null) }
    var noiseSuppressor by remember(media.id, dataSource) { mutableStateOf<NoiseSuppressor?>(null) }
    var isPrepared by remember(media.id, dataSource) { mutableStateOf(false) }
    var isPlaying by remember(media.id, dataSource) { mutableStateOf(false) }
    var desiredPlayWhenReady by remember(media.id, dataSource) { mutableStateOf(true) }
    var isBuffering by remember(media.id, dataSource) { mutableStateOf(false) }
    var durationMs by remember(media.id, dataSource) { mutableIntStateOf(0) }
    var positionMs by remember(media.id, dataSource) { mutableIntStateOf(0) }
    var sliderProgress by remember(media.id, dataSource) { mutableFloatStateOf(0f) }
    var isUserScrubbing by remember(media.id, dataSource) { mutableStateOf(false) }
    var seekGuardUntilMs by remember(media.id, dataSource) { mutableLongStateOf(0L) }
    var videoAspectRatio by remember(media.id, dataSource) { mutableFloatStateOf(0f) }
    var videoWidthPx by remember(media.id, dataSource) { mutableIntStateOf(0) }
    var videoHeightPx by remember(media.id, dataSource) { mutableIntStateOf(0) }
    var appliedInitialSeek by remember(media.id, dataSource) { mutableStateOf(false) }
    // Preserves playback position seamlessly across mid-video mirror failovers
    var resumePositionMs by remember(media.id) { mutableStateOf(media.startPositionMs.coerceAtLeast(0L)) }

    fun seekMediaPlayerAccurate(mp: MediaPlayer, targetMs: Int) {
        val clamped = targetMs.coerceAtLeast(0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mp.seekTo(clamped.toLong(), MediaPlayer.SEEK_CLOSEST)
        } else {
            mp.seekTo(clamped)
        }
    }

    fun performAccurateSeek(mp: MediaPlayer, targetMs: Int) {
        val maxMs = if (durationMs > 0) durationMs else targetMs.coerceAtLeast(0)
        val clamped = targetMs.coerceIn(0, maxMs)
        seekGuardUntilMs = SystemClock.elapsedRealtime() + 900L
        runCatching { seekMediaPlayerAccurate(mp, clamped) }
        positionMs = clamped
        resumePositionMs = clamped.toLong()
        if (durationMs > 0) {
            sliderProgress = (clamped.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
        latestOnTimeUpdate(clamped / 1000)
    }

    fun toggleNativePlayPause() {
        val nextDesired = !desiredPlayWhenReady
        desiredPlayWhenReady = nextDesired
        val mp = player ?: return
        if (!isPrepared) return
        isPlaying = nextDesired
        runCatching {
            if (!nextDesired) {
                mp.pause()
            } else {
                mp.start()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val targetSpeed = latestSafety.playbackSpeed.coerceIn(0.5f, 2.0f)
                    if (abs(targetSpeed - 1.0f) > 0.01f) {
                        runCatching {
                            if (abs(mp.playbackParams.speed - targetSpeed) > 0.01f) {
                                mp.playbackParams = PlaybackParams().setSpeed(targetSpeed)
                            }
                        }
                    }
                }
            }
        }
    }

    val appContext = LocalContext.current.applicationContext
    val faceBlurEngine = remember(appContext) { FaceGenderBlurEngine(appContext) }
    DisposableEffect(faceBlurEngine) {
        onDispose { faceBlurEngine.close() }
    }

    LaunchedEffect(
        media.id,
        isPrepared,
        isAudioOnly,
        safety.faceBlurMode.isWomenBlurEnabled,
        safety.faceBlurMode.isMenBlurEnabled
    ) {
        val isWomenEnabled = safety.faceBlurMode.isWomenBlurEnabled
        val isMenEnabled = safety.faceBlurMode.isMenBlurEnabled
        if (isAudioOnly || !isPrepared || (!isWomenEnabled && !isMenEnabled)) {
            faceBlurEngine.reset()
            onFaceScanResult(FaceScanResult())
            return@LaunchedEffect
        }
        while (true) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable && tv.width > 32 && tv.height > 32) {
                val (sampleW, sampleH) = FaceGenderBlurEngine.computeAspectPreservingSampleSize(
                    viewWidth = tv.width,
                    viewHeight = tv.height
                )
                val frame = runCatching { tv.getBitmap(sampleW, sampleH) }.getOrNull()
                if (frame != null) {
                    val scanResult = try {
                        withContext(Dispatchers.Default) {
                            faceBlurEngine.analyzeFrame(
                                frame = frame,
                                isWomenBlurEnabled = isWomenEnabled,
                                isMenBlurEnabled = isMenEnabled
                            )
                        }
                    } finally {
                        if (!frame.isRecycled) frame.recycle()
                    }
                    onFaceScanResult(scanResult)
                }
            }
            delay(latestThermalGuard.recommendedFaceScanIntervalMs)
        }
    }

    LaunchedEffect(isPlaying) {
        onPlayStateChanged(isPlaying)
    }

    LaunchedEffect(player, activeSurface, isAudioOnly) {
        if (!isAudioOnly) {
            val surface = activeSurface
            if (surface != null && surface.isValid) {
                runCatching { player?.setSurface(surface) }
            }
        }
    }

    LaunchedEffect(player, audioVolumePercent) {
        val vol = (audioVolumePercent / 100f).coerceIn(0f, 1f)
        runCatching { player?.setVolume(vol, vol) }
    }

    LaunchedEffect(seekCommand) {
        val target = seekCommand?.second ?: return@LaunchedEffect
        val mp = player ?: return@LaunchedEffect
        if (isPrepared) {
            performAccurateSeek(mp, target * 1000)
        }
    }

    LaunchedEffect(externalPlayPauseToggleTick) {
        if (externalPlayPauseToggleTick <= 0L) return@LaunchedEffect
        toggleNativePlayPause()
    }

    LaunchedEffect(
        player,
        isPrepared,
        equalizer,
        enhancer,
        noiseSuppressor,
        safety.eqPreset,
        safety.noiseFilter,
        safety.audioBoost,
        safety.playbackSpeed
    ) {
        val mp = player ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        applyNativeDsp(equalizer, enhancer, noiseSuppressor, safety)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && isPlaying) {
            runCatching {
                val targetSpeed = safety.playbackSpeed.coerceIn(0.5f, 2.0f)
                if (abs(mp.playbackParams.speed - targetSpeed) > 0.01f) {
                    mp.playbackParams = PlaybackParams().setSpeed(targetSpeed)
                }
            }
        }
    }

    val preloadHttpClient = remember { AudioStreamPreloader.createFastVideoPreloadClient() }
    val streamingHttpClient = remember { AudioStreamPreloader.createStreamingClient() }
    var activePrebufferedSource by remember(media.id, dataSource) {
        mutableStateOf<PrebufferedHttpMediaDataSource?>(null)
    }
    val attemptedCandidateIndices = remember(media.id, candidateEntries) { mutableSetOf<Int>() }
    var candidateRetryNonce by remember(media.id, candidateEntries) { mutableIntStateOf(0) }
    var completedBatchCount by remember(media.id, candidateEntries) { mutableIntStateOf(0) }
    var usedPrewarmedHead by remember(media.id, candidateEntries) { mutableStateOf(false) }

    fun advanceToNextUntestedCandidate(fallbackError: String) {
        val nextIdx = candidateEntries.indices.firstOrNull { it > candidateIdx && it !in attemptedCandidateIndices }
            ?: candidateEntries.indices.firstOrNull { it !in attemptedCandidateIndices }
        if (nextIdx != null && completedBatchCount < 3) {
            candidateIdx = nextIdx
            candidateRetryNonce += 1
        } else {
            latestOnError(fallbackError)
        }
    }

    LaunchedEffect(player, isPrepared, isPlaying, safety.abLoopA, safety.abLoopB) {
        if (!isPrepared || !isPlaying) return@LaunchedEffect
        var lastObservedPosMs = -1
        var stalledTicks = 0
        while (true) {
            val mp = player
            val nowMs = SystemClock.elapsedRealtime()
            if (mp != null && !isUserScrubbing && nowMs >= seekGuardUntilMs) {
                val pos = runCatching { mp.currentPosition }.getOrDefault(positionMs)
                val dur = runCatching { mp.duration }.getOrDefault(durationMs)
                positionMs = pos
                if (pos > 0) {
                    resumePositionMs = pos.toLong()
                }
                latestOnTimeUpdate(pos / 1000)
                if (dur > 0) {
                    durationMs = dur
                    sliderProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
                // Mid-playback stall watchdog: only trigger when genuinely stalled while actively playing (not buffering/paused)
                val actuallyPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
                if (actuallyPlaying && !isBuffering && lastObservedPosMs >= 0 && pos == lastObservedPosMs && (dur <= 0 || pos < dur - 1500)) {
                    stalledTicks += 1
                    if (stalledTicks >= 34) {
                        stalledTicks = 0
                        PrewarmedVideoHeadCache.invalidate(media.id)
                        val nextUntested = candidateEntries.indices.firstOrNull { it > candidateIdx && it !in attemptedCandidateIndices }
                            ?: candidateEntries.indices.firstOrNull { it !in attemptedCandidateIndices }
                        if (nextUntested != null) {
                            isBuffering = false
                            isPrepared = false
                            isPlaying = false
                            candidateIdx = nextUntested
                            candidateRetryNonce += 1
                            return@LaunchedEffect
                        }
                    }
                } else {
                    stalledTicks = 0
                    lastObservedPosMs = pos
                }
                val a = safety.abLoopA
                val b = safety.abLoopB
                if (a != null && b != null && b > a && pos >= b * 1000) {
                    performAccurateSeek(mp, a * 1000)
                }
            }
            delay(350)
        }
    }

    // Prepare timeout watchdog: never let MediaPlayer.prepareAsync() hang on a slow/dead mirror
    LaunchedEffect(media.id, dataSource, candidateIdx, candidateRetryNonce, isPrepared) {
        if (isPrepared || dataSource.isBlank()) return@LaunchedEffect
        delay(3600L)
        if (!isPrepared) {
            PrewarmedVideoHeadCache.invalidate(media.id)
            latestOnPreparedChanged(false)
            advanceToNextUntestedCandidate("Stream timed out. Tap Retry Stream or MP3 Audio.")
        }
    }

    LaunchedEffect(media.id, dataSource, candidateIdx, candidateRetryNonce) {
        latestOnPreparedChanged(false)
        if (dataSource.isBlank()) {
            latestOnError("No playable direct stream candidates available.")
            return@LaunchedEffect
        }

        val localFile = File(dataSource)
        val isLocal = localFile.exists() && localFile.isFile
        var resolvedUrl = dataSource
        var resolvedUa = candidateUserAgent
        val isRemoteHttp = !isLocal && (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))
        var preparedPrebuffered: PrebufferedHttpMediaDataSource? = null

        if (isRemoteHttp) {
            data class RaceWin(
                val idx: Int,
                val url: String,
                val ua: String,
                val isHls: Boolean,
                val preload: com.example.service.AudioHeadPreloadResult?
            )

            val preloadCap = if (isAudioOnly) 192 * 1024 else 64 * 1024
            fun needsChunkedProxyFor(candidateUrl: String): Boolean = isAudioOnly || (
                candidateUrl.contains("/api/yt?action=proxy", ignoreCase = true) &&
                    !candidateUrl.contains("workers.dev", ignoreCase = true)
                )

            // 0ms fast path: consume verified head from background PrewarmedVideoHeadCache only if it matches active candidates
            var winner: RaceWin? = null
            if (!isAudioOnly && !usedPrewarmedHead) {
                val cachedHead = PrewarmedVideoHeadCache.get(media.id)
                val matchesActiveCandidates = cachedHead != null && (
                    candidateEntries.isEmpty() || candidateEntries.any { it.first == cachedHead.url }
                )
                if (cachedHead != null && matchesActiveCandidates) {
                    usedPrewarmedHead = true
                    val matchedIdx = candidateEntries.indexOfFirst { it.first == cachedHead.url }
                    if (matchedIdx >= 0) {
                        attemptedCandidateIndices.add(matchedIdx)
                    }
                    winner = RaceWin(
                        idx = matchedIdx.coerceAtLeast(0),
                        url = cachedHead.url,
                        ua = cachedHead.userAgent.ifBlank { candidateUserAgent },
                        isHls = cachedHead.isHls,
                        preload = cachedHead.preload
                    )
                }
            }

            if (winner == null) {
                if (completedBatchCount >= 3) {
                    latestOnError("Direct video stream unavailable (no login needed). Tap Retry Stream or MP3 Audio.")
                    return@LaunchedEffect
                }
                // Always race up to 4 untested remote candidates in parallel batches so failover never crawls 1-by-1
                val remainingHttpIndices = candidateEntries.indices
                    .filter { it !in attemptedCandidateIndices }
                    .filter {
                        val u = candidateEntries[it].first
                        u.startsWith("http://") || u.startsWith("https://")
                    }
                val batchIndices = when {
                    remainingHttpIndices.isEmpty() -> emptyList()
                    candidateIdx in remainingHttpIndices ->
                        (listOf(candidateIdx) + remainingHttpIndices.filter { it != candidateIdx }).take(4)
                    else -> remainingHttpIndices.take(4)
                }
                if (batchIndices.isEmpty()) {
                    latestOnError("Direct video stream unavailable (no login needed). Tap Retry Stream or MP3 Audio.")
                    return@LaunchedEffect
                }
                completedBatchCount += 1
                batchIndices.forEach { attemptedCandidateIndices.add(it) }

                winner = withContext(Dispatchers.IO) {
                    withTimeoutOrNull(1800L) {
                        if (batchIndices.size == 1) {
                            val idx = batchIndices.first()
                            val entry = candidateEntries[idx]
                            val u = entry.first
                            val ua = entry.second.ifBlank { candidateUserAgent }
                            val isHls = u.contains(".m3u8", ignoreCase = true) || u.contains("mpegurl", ignoreCase = true)
                            if (isHls) {
                                val ok = runCatching {
                                    val req = Request.Builder()
                                        .url(u)
                                        .header("User-Agent", ua)
                                        .header("Accept", "*/*")
                                        .build()
                                    preloadHttpClient.newCall(req).execute().use { res ->
                                        if (!res.isSuccessful) return@use false
                                        val snippet = res.body?.string()?.take(256)?.trimStart().orEmpty()
                                        snippet.startsWith("#EXTM3U", ignoreCase = true)
                                    }
                                }.getOrDefault(false)
                                if (ok) RaceWin(idx, u, ua, true, null) else null
                            } else {
                                val probeBytes = if (needsChunkedProxyFor(u)) {
                                    preloadCap
                                } else {
                                    maxOf(
                                        AudioStreamPreloader.VIDEO_FAST_PROBE_BYTES,
                                        AudioStreamPreloader.VIDEO_INSTANT_PROBE_BYTES
                                    )
                                }
                                val preload = AudioStreamPreloader.preloadHeadCancellable(
                                    client = preloadHttpClient,
                                    url = u,
                                    userAgent = ua,
                                    preloadBytes = probeBytes,
                                    mediaId = media.id
                                )
                                if (preload.ok) RaceWin(idx, u, ua, false, preload) else null
                            }
                        } else {
                            coroutineScope {
                                val deferredWinner = CompletableDeferred<RaceWin?>()
                                val remaining = AtomicInteger(batchIndices.size)
                                val jobs = batchIndices.map { idx ->
                                    launch(Dispatchers.IO) {
                                        val entry = candidateEntries[idx]
                                        val u = entry.first
                                        val ua = entry.second.ifBlank { candidateUserAgent }
                                        val isHls = u.contains(".m3u8", ignoreCase = true) || u.contains("mpegurl", ignoreCase = true)
                                        val hit: RaceWin? = if (isHls) {
                                            val ok = runCatching {
                                                val req = Request.Builder()
                                                    .url(u)
                                                    .header("User-Agent", ua)
                                                    .header("Accept", "*/*")
                                                    .build()
                                                preloadHttpClient.newCall(req).execute().use { res ->
                                                    if (!res.isSuccessful) return@use false
                                                    val snippet = res.body?.string()?.take(256)?.trimStart().orEmpty()
                                                    snippet.startsWith("#EXTM3U", ignoreCase = true)
                                                }
                                            }.getOrDefault(false)
                                            if (ok) RaceWin(idx, u, ua, true, null) else null
                                        } else {
                                            val probeBytes = if (needsChunkedProxyFor(u)) {
                                                preloadCap
                                            } else {
                                                maxOf(
                                                    AudioStreamPreloader.VIDEO_FAST_PROBE_BYTES,
                                                    AudioStreamPreloader.VIDEO_INSTANT_PROBE_BYTES
                                                )
                                            }
                                            val preload = AudioStreamPreloader.preloadHeadCancellable(
                                                client = preloadHttpClient,
                                                url = u,
                                                userAgent = ua,
                                                preloadBytes = probeBytes,
                                                mediaId = media.id
                                            )
                                            if (preload.ok) RaceWin(idx, u, ua, false, preload) else null
                                        }
                                        if (hit != null) {
                                            deferredWinner.complete(hit)
                                        } else if (remaining.decrementAndGet() <= 0) {
                                            deferredWinner.complete(null)
                                        }
                                    }
                                }
                                try {
                                    deferredWinner.await()
                                } finally {
                                    jobs.forEach { it.cancel() }
                                }
                            }
                        }
                    }
                }
                if (winner != null && !isAudioOnly) {
                    PrewarmedVideoHeadCache.put(
                        PrewarmedVideoHeadEntry(
                            videoId = media.id,
                            url = winner.url,
                            userAgent = winner.ua,
                            isHls = winner.isHls,
                            preload = winner.preload
                        )
                    )
                }
            }

            if (winner == null) {
                advanceToNextUntestedCandidate(
                    "Direct video stream unavailable (no login needed). Tap Retry Stream or MP3 Audio."
                )
                return@LaunchedEffect
            }
            resolvedUrl = winner.url
            resolvedUa = winner.ua
            val preload = winner.preload
            // Serve ALL Range-capable pre-buffered HTTP MP4/audio streams through our RAM-backed OkHttp
            // PrebufferedHttpMediaDataSource so MediaPlayer.prepareAsync() reads ftyp/moov at 0ms from RAM,
            // streams sliding 1.5MB read-ahead windows in background, and avoids Stagefright HTTP (1/-1004) errors.
            val needsChunkedProxyDataSource = isAudioOnly || (
                resolvedUrl.contains("/api/yt?action=proxy", ignoreCase = true) &&
                    !resolvedUrl.contains("workers.dev", ignoreCase = true)
                )
            val canUsePrebufferedMp4 = !winner.isHls &&
                preload != null &&
                preload.headBytes.isNotEmpty() &&
                preload.totalSize > 0L &&
                preload.supportsRanges &&
                (needsChunkedProxyDataSource || preload.headBytes.size >= 32 * 1024)
            if (canUsePrebufferedMp4) {
                preparedPrebuffered = PrebufferedHttpMediaDataSource(
                    client = preloadHttpClient,
                    url = resolvedUrl,
                    userAgent = resolvedUa,
                    headBytes = preload.headBytes,
                    totalLength = preload.totalSize,
                    windowBytes = if (isAudioOnly) {
                        AudioStreamPreloader.WINDOW_CHUNK_BYTES
                    } else {
                        AudioStreamPreloader.VIDEO_WINDOW_CHUNK_BYTES
                    },
                    mediaId = media.id,
                    streamClient = streamingHttpClient
                )
            }
        } else {
            attemptedCandidateIndices.add(candidateIdx)
        }

        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(
                        if (isAudioOnly) AudioAttributes.CONTENT_TYPE_MUSIC
                        else AudioAttributes.CONTENT_TYPE_MOVIE
                    )
                    .build()
            )
            setOnInfoListener { _, what, _ ->
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        isBuffering = true
                        true
                    }
                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                        isBuffering = false
                        true
                    }
                    else -> false
                }
            }
            setOnVideoSizeChangedListener { _, vw, vh ->
                if (vw > 0 && vh > 0) {
                    videoWidthPx = vw
                    videoHeightPx = vh
                    videoAspectRatio = vw.toFloat() / vh.toFloat()
                    latestOnVideoSizeChanged(vw, vh)
                }
            }
            setOnPreparedListener { readyPlayer ->
                isPrepared = true
                isBuffering = false
                latestOnPreparedChanged(true)
                if (!isAudioOnly) {
                    activeSurface?.takeIf { it.isValid }?.let { s ->
                        runCatching { readyPlayer.setSurface(s) }
                    }
                }
                durationMs = readyPlayer.duration.coerceAtLeast(0)
                val vol = (audioVolumePercent / 100f).coerceIn(0f, 1f)
                runCatching { readyPlayer.setVolume(vol, vol) }
                runCatching {
                    val eq = Equalizer(0, readyPlayer.audioSessionId).apply { enabled = true }
                    val boost = LoudnessEnhancer(readyPlayer.audioSessionId).apply {
                        enabled = true
                    }
                    val ns = if (NoiseSuppressor.isAvailable()) {
                        runCatching {
                            NoiseSuppressor.create(readyPlayer.audioSessionId)?.apply {
                                enabled = latestSafety.noiseFilter
                            }
                        }.getOrNull()
                    } else {
                        null
                    }
                    equalizer = eq
                    enhancer = boost
                    noiseSuppressor = ns
                    applyNativeDsp(eq, boost, ns, latestSafety)
                }
                val targetResumeMs = maxOf(media.startPositionMs, resumePositionMs)
                if (
                    !appliedInitialSeek &&
                    targetResumeMs > 1500L &&
                    (durationMs <= 0 || targetResumeMs < durationMs)
                ) {
                    appliedInitialSeek = true
                    performAccurateSeek(readyPlayer, targetResumeMs.toInt())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val targetSpeed = latestSafety.playbackSpeed.coerceIn(0.5f, 2.0f)
                    if (abs(targetSpeed - 1.0f) > 0.01f) {
                        runCatching {
                            readyPlayer.playbackParams = PlaybackParams().setSpeed(targetSpeed)
                        }
                    }
                }
                readyPlayer.setScreenOnWhilePlaying(!isAudioOnly)
                if (desiredPlayWhenReady) {
                    readyPlayer.start()
                    isPlaying = true
                } else {
                    isPlaying = false
                }
            }
            setOnCompletionListener {
                isPlaying = false
                isBuffering = false
                latestOnEnded()
            }
            setOnErrorListener { _, what, extra ->
                isPrepared = false
                isPlaying = false
                isBuffering = false
                PrewarmedVideoHeadCache.invalidate(media.id)
                latestOnPreparedChanged(false)
                advanceToNextUntestedCandidate(
                    "Stream playback error ($what/$extra). Tap Retry Stream or MP3 Audio."
                )
                true
            }
        }
        if (!isAudioOnly) {
            activeSurface?.takeIf { it.isValid }?.let { s ->
                runCatching { mp.setSurface(s) }
            }
        }
        activePrebufferedSource = preparedPrebuffered
        player = mp

        runCatching {
            when {
                isLocal -> {
                    FileInputStream(localFile).use { fis ->
                        mp.setDataSource(fis.fd)
                    }
                }
                preparedPrebuffered != null -> {
                    mp.setDataSource(preparedPrebuffered)
                    preparedPrebuffered.startInitialPrefetch()
                }
                isRemoteHttp -> {
                    val lowerUrl = resolvedUrl.lowercase()
                    val lowerUa = resolvedUa.lowercase()
                    val isBrowserUa = lowerUa.contains("mozilla/5.0") &&
                        !lowerUa.contains("com.google.android.apps.youtube") &&
                        !lowerUa.contains("com.google.android.youtube") &&
                        !lowerUa.contains("com.google.ios.youtube")
                    val isGoogleHost = lowerUrl.contains("googlevideo.com") || lowerUrl.contains("youtube.com")
                    val headers = buildMap<String, String> {
                        if (resolvedUa.isNotBlank()) put("User-Agent", resolvedUa)
                        put("Accept", "*/*")
                        if (isBrowserUa && isGoogleHost) {
                            put("Origin", "https://www.youtube.com")
                            put("Referer", "https://www.youtube.com/")
                        }
                    }
                    mp.setDataSource(context, Uri.parse(resolvedUrl), headers)
                }
                else -> {
                    mp.setDataSource(resolvedUrl)
                }
            }
            mp.prepareAsync()
        }.onFailure { err ->
            PrewarmedVideoHeadCache.invalidate(media.id)
            latestOnPreparedChanged(false)
            runCatching { preparedPrebuffered?.close() }
            if (activePrebufferedSource === preparedPrebuffered) activePrebufferedSource = null
            advanceToNextUntestedCandidate(
                "Could not open media: ${err.message ?: "Unsupported format"}"
            )
        }
    }

    DisposableEffect(media.id, dataSource, candidateIdx, candidateRetryNonce) {
        onDispose {
            latestOnPreparedChanged(false)
            val mpToRelease = player
            val eqToRelease = equalizer
            val enhToRelease = enhancer
            val nsToRelease = noiseSuppressor
            val dsToClose = activePrebufferedSource
            equalizer = null
            enhancer = null
            noiseSuppressor = null
            player = null
            activePrebufferedSource = null
            // Instant 0ms UI mute & detach on main thread, then release native Stagefright codecs on background IO
            runCatching {
                mpToRelease?.setVolume(0f, 0f)
                mpToRelease?.setSurface(null)
            }
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                runCatching { dsToClose?.close() }
                runCatching { eqToRelease?.release() }
                runCatching { enhToRelease?.release() }
                runCatching { nsToRelease?.release() }
                runCatching {
                    if (mpToRelease?.isPlaying == true) mpToRelease.stop()
                    mpToRelease?.release()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        var pinchZoomScale by remember(media.id) { mutableFloatStateOf(1f) }
        var pinchZoomBadge by remember(media.id) { mutableStateOf<String?>(null) }

        LaunchedEffect(pinchZoomBadge) {
            if (pinchZoomBadge != null) {
                delay(900L)
                pinchZoomBadge = null
            }
        }

        if (isAudioOnly) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                Color(0xFF121212),
                                Color.Black
                            )
                        )
                    )
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val transform = com.example.util.PlayerLayoutUtils.computeTextureViewportScale(
                    containerWidth = maxWidth.value,
                    containerHeight = maxHeight.value,
                    videoWidth = videoWidthPx,
                    videoHeight = videoHeightPx,
                    fillCrop = safety.videoFillCrop
                )
                val vidModifier = (if (transform.contentWidth > 0f && transform.contentHeight > 0f) {
                    Modifier.requiredSize(
                        width = transform.contentWidth.dp,
                        height = transform.contentHeight.dp
                    )
                } else {
                    Modifier.fillMaxSize()
                }).graphicsLayer {
                    scaleX = pinchZoomScale
                    scaleY = pinchZoomScale
                }
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            isOpaque = true
                            textureViewRef = this
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surface: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    activeSurface?.release()
                                    val newSurface = Surface(surface)
                                    activeSurface = newSurface
                                    runCatching { player?.setSurface(newSurface) }
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surface: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) = Unit

                                override fun onSurfaceTextureDestroyed(
                                    surface: SurfaceTexture
                                ): Boolean {
                                    runCatching { player?.setSurface(null) }
                                    activeSurface?.release()
                                    activeSurface = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                            }
                        }
                    },
                    update = { tv ->
                        textureViewRef = tv
                        if (tv.isAvailable && activeSurface == null) {
                            tv.surfaceTexture?.let { st ->
                                val newSurface = Surface(st)
                                activeSurface = newSurface
                                runCatching { player?.setSurface(newSurface) }
                            }
                        }
                    },
                    onRelease = { tv ->
                        runCatching { player?.setSurface(null) }
                        activeSurface?.release()
                        activeSurface = null
                        if (textureViewRef === tv) {
                            textureViewRef = null
                        }
                    },
                    modifier = vidModifier.then(
                        if (
                            safety.faceBlurMode.isFullFrameBlurEnabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ) {
                            Modifier.blur(22.dp)
                        } else {
                            Modifier
                        }
                    )
                )
            }
            if (!isPrepared || isBuffering) {
                if (!isPrepared && media.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = media.thumbnailUrl,
                        contentDescription = media.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.42f
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.8.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // YouTube Vanced / ReVanced Gesture-Driven Overlay:
        // - Single tap: toggle HUD (auto-hides after 3.2s while playing)
        // - Double tap Left / Right: rewind / forward ±10s (accumulates)
        // - Vertical swipe Left: Brightness | Vertical swipe Right: Media Volume
        var showHud by remember(media.id) { mutableStateOf(true) }
        var hudInteractionTick by remember(media.id) { mutableIntStateOf(0) }
        var showQualityMenu by remember(media.id) { mutableStateOf(false) }
        var doubleTapSeekDelta by remember(media.id) { mutableIntStateOf(0) }
        var doubleTapSide by remember(media.id) { mutableIntStateOf(0) } // -1 = left, 1 = right
        var gesturePillLabel by remember(media.id) { mutableStateOf<String?>(null) }
        var gesturePillIsBrightness by remember(media.id) { mutableStateOf(true) }
        var gestureBrightness by remember {
            val initVal = runCatching {
                (context as? Activity)?.window?.attributes?.screenBrightness?.takeIf { it in 0.05f..1f } ?: 0.55f
            }.getOrDefault(0.55f)
            mutableFloatStateOf(initVal)
        }

        LaunchedEffect(showHud, isPlaying, isBuffering, showQualityMenu, hudInteractionTick) {
            if (showHud && isPlaying && !isBuffering && !showQualityMenu && !isAudioOnly) {
                delay(3200L)
                showHud = false
            }
        }

        LaunchedEffect(doubleTapSeekDelta) {
            if (doubleTapSeekDelta != 0) {
                delay(950L)
                doubleTapSeekDelta = 0
                doubleTapSide = 0
            }
        }

        LaunchedEffect(gesturePillLabel) {
            if (gesturePillLabel != null) {
                delay(900L)
                gesturePillLabel = null
            }
        }

        if (!isAudioOnly && !hideHud) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(media.id, durationMs, isPrepared) {
                        detectTapGestures(
                            onTap = {
                                showHud = !showHud
                                hudInteractionTick += 1
                            },
                            onDoubleTap = { offset ->
                                val mp = player ?: return@detectTapGestures
                                if (!isPrepared) return@detectTapGestures
                                val isLeft = offset.x < size.width / 2f
                                val stepMs = if (isLeft) -10_000 else 10_000
                                val maxMs = if (durationMs > 0) durationMs else positionMs + 10_000
                                val target = (positionMs + stepMs).coerceIn(0, maxMs)
                                performAccurateSeek(mp, target)
                                val newSide = if (isLeft) -1 else 1
                                doubleTapSeekDelta = if (doubleTapSide == newSide) {
                                    doubleTapSeekDelta + (if (isLeft) -10 else 10)
                                } else {
                                    if (isLeft) -10 else 10
                                }
                                doubleTapSide = newSide
                                hudInteractionTick += 1
                            }
                        )
                    }
                    .pointerInput(media.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var didPinch = false
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f) {
                                        didPinch = true
                                        val nextScale = (pinchZoomScale * zoomChange).coerceIn(1f, 2.2f)
                                        pinchZoomScale = nextScale
                                        pinchZoomBadge = if (nextScale <= 1.05f) {
                                            "Fit to screen"
                                        } else {
                                            "Zoom ${String.format(java.util.Locale.US, "%.1fx", nextScale)}"
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (didPinch && pinchZoomScale < 1.08f) {
                                pinchZoomScale = 1f
                                pinchZoomBadge = "Fit to screen"
                            }
                        }
                    }
                    .pointerInput(media.id) {
                        var dragIsLeft = true
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                dragIsLeft = startOffset.x < size.width / 2f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (abs(dragAmount) < 0.5f) return@detectVerticalDragGestures
                                change.consume()
                                val deltaNorm = (-dragAmount) / (size.height.coerceAtLeast(240).toFloat() * 0.75f)
                                if (dragIsLeft) {
                                    val act = context as? Activity
                                    gestureBrightness = (gestureBrightness + deltaNorm).coerceIn(0.05f, 1.0f)
                                    act?.window?.let { win ->
                                        runCatching {
                                            val lp = win.attributes
                                            lp.screenBrightness = gestureBrightness
                                            win.attributes = lp
                                        }
                                    }
                                    gesturePillIsBrightness = true
                                    gesturePillLabel = "${(gestureBrightness * 100).toInt()}%"
                                } else {
                                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                    if (am != null) {
                                        runCatching {
                                            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            val nextFrac = ((curVol.toFloat() / maxVol.toFloat()) + deltaNorm).coerceIn(0f, 1f)
                                            val targetVol = (nextFrac * maxVol).toInt().coerceIn(0, maxVol)
                                            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                            gesturePillIsBrightness = false
                                            gesturePillLabel = "${((targetVol.toFloat() / maxVol.toFloat()) * 100).toInt()}%"
                                        }
                                    }
                                }
                            }
                        )
                    }
            )
        }

        // Pinch-to-Zoom Status Pill
        if (pinchZoomBadge != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xD9161616),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 52.dp)
                    .testTag("player_pinch_zoom_pill")
            ) {
                Text(
                    text = pinchZoomBadge.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Vanced Double-Tap ±10s Ripple Indicator
        if (doubleTapSeekDelta != 0) {
            Box(
                modifier = Modifier
                    .align(if (doubleTapSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xD9161616)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (doubleTapSide < 0) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (doubleTapSeekDelta < 0) "${doubleTapSeekDelta}s" else "+${doubleTapSeekDelta}s",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Vanced Vertical Swipe Brightness / Volume Pill
        if (gesturePillLabel != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xD9161616),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .testTag("vanced_gesture_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (gesturePillIsBrightness) Icons.Filled.BrightnessHigh else Icons.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${if (gesturePillIsBrightness) "Brightness" else "Volume"} $gesturePillLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Auto-hiding YouTube Vanced HUD (hidden in compact mini-player and PiP modes)
        AnimatedVisibility(
            visible = !hideHud && (showHud || isAudioOnly || !isPlaying),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .then(
                        if (!isAudioOnly && isPrepared) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (isPlaying) {
                                    showHud = false
                                } else {
                                    toggleNativePlayPause()
                                    hudInteractionTick += 1
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                // Stream routing, ad-blocking, and multi-layer source failover stay 100% silent in the background
                @Suppress("UNUSED_EXPRESSION")
                showQualityMenu

                val isPlayButtonInFlight = !isPrepared || isBuffering || isStreamLoading
                @Suppress("UNUSED_EXPRESSION")
                streamStateFeedback

                // Vanced Center Transport Row (Rewind 10s • Play/Pause with live spinner • Forward 10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    IconButton(
                        onClick = {
                            val mp = player ?: return@IconButton
                            if (!isPrepared) return@IconButton
                            val target = (positionMs - 10_000).coerceAtLeast(0)
                            performAccurateSeek(mp, target)
                            hudInteractionTick += 1
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .testTag("native_player_back_10s_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    val showPauseIcon = if (isPrepared) {
                        isPlaying && !isPlayButtonInFlight
                    } else {
                        desiredPlayWhenReady && !isPlayButtonInFlight
                    }
                    IconButton(
                        onClick = {
                            toggleNativePlayPause()
                            hudInteractionTick += 1
                        },
                        enabled = true,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC0D0E14))
                            .border(
                                width = if (isPlayButtonInFlight) 1.dp else 0.dp,
                                color = if (isPlayButtonInFlight) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    Color.Transparent
                                },
                                shape = CircleShape
                            )
                            .testTag("native_player_play_pause_btn")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlayButtonInFlight) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(50.dp),
                                    strokeWidth = 2.8.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                            }
                            Icon(
                                imageVector = if (showPauseIcon) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription = if (isPlayButtonInFlight) {
                                    stringResource(R.string.cd_loading_video_stream)
                                } else {
                                    stringResource(
                                        if (showPauseIcon) R.string.cd_pause else R.string.cd_play
                                    )
                                },
                                tint = if (isPlayButtonInFlight) {
                                    Color.White.copy(alpha = 0.88f)
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.size(if (isPlayButtonInFlight) 26.dp else 34.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val mp = player ?: return@IconButton
                            if (!isPrepared) return@IconButton
                            val maxMs = if (durationMs > 0) durationMs else positionMs + 10_000
                            val target = (positionMs + 10_000).coerceAtMost(maxMs)
                            performAccurateSeek(mp, target)
                            hudInteractionTick += 1
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .testTag("native_player_fwd_10s_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Vanced Bottom Scrubber Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .clipToBounds(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = MediaApiClient.formatDuration(positionMs / 1000L).ifBlank { "0:00" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )

                    Slider(
                        value = sliderProgress,
                        onValueChange = { frac ->
                            isUserScrubbing = true
                            sliderProgress = frac
                            hudInteractionTick += 1
                            if (durationMs > 0) {
                                positionMs = (frac * durationMs).toInt()
                            }
                        },
                        onValueChangeFinished = {
                            val mp = player
                            if (mp != null && isPrepared && durationMs > 0) {
                                val target = (sliderProgress * durationMs).toInt()
                                performAccurateSeek(mp, target)
                            }
                            isUserScrubbing = false
                            hudInteractionTick += 1
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 0.dp)
                            .heightIn(min = 44.dp)
                            .testTag("native_player_seek_slider")
                    )

                    Text(
                        text = MediaApiClient.formatDuration(durationMs / 1000L).ifBlank { "0:00" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )

                    if (!isAudioOnly) {
                        IconButton(
                            onClick = onToggleVideoFillCrop,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("native_player_fit_fill_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AspectRatio,
                                contentDescription = stringResource(R.string.cd_toggle_video_fit_fill),
                                tint = if (safety.videoFillCrop) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White
                                }
                            )
                        }
                        IconButton(
                            onClick = {
                                val act = context as? Activity ?: return@IconButton
                                val nextFull = !isImmersiveLandscape
                                isImmersiveLandscape = nextFull
                                runCatching {
                                    val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                                    if (nextFull) {
                                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        controller.systemBarsBehavior =
                                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                        controller.hide(WindowInsetsCompat.Type.systemBars())
                                    } else {
                                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                        controller.show(WindowInsetsCompat.Type.systemBars())
                                    }
                                }
                                hudInteractionTick += 1
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("native_player_fullscreen_btn")
                        ) {
                            Icon(
                                imageVector = if (isImmersiveLandscape) {
                                    Icons.Filled.FullscreenExit
                                } else {
                                    Icons.Filled.Fullscreen
                                },
                                contentDescription = if (isImmersiveLandscape) {
                                    "Exit fullscreen"
                                } else {
                                    "Enter fullscreen"
                                },
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Signature YouTube Vanced 2dp bottom red progress hairline when HUD is hidden
        if (!showHud && !isAudioOnly && isPlaying && durationMs > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(sliderProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

private fun applyNativeDsp(
    equalizer: Equalizer?,
    enhancer: LoudnessEnhancer?,
    noiseSuppressor: NoiseSuppressor?,
    safety: SafetySettings
) {
    runCatching {
        if (noiseSuppressor != null) {
            noiseSuppressor.enabled = safety.noiseFilter
        }
    }
    runCatching {
        if (equalizer != null) {
            val bands = equalizer.numberOfBands.toInt()
            val range = equalizer.bandLevelRange
            val minLv = range[0].toInt()
            val maxLv = range[1].toInt()
            val span = (maxLv - minLv) / 2

            for (b in 0 until bands) {
                val ratio = if (bands > 1) b.toFloat() / (bands - 1).toFloat() else 0.5f
                var targetFactor = when (safety.eqPreset) {
                    EqPreset.FLAT -> 0f
                    EqPreset.CINEMA -> if (ratio < 0.35f) {
                        0.45f
                    } else if (ratio > 0.7f) {
                        0.35f
                    } else {
                        -0.1f
                    }
                    EqPreset.VOCAL -> if (ratio in 0.3f..0.75f) 0.55f else -0.25f
                    EqPreset.BASS -> if (ratio < 0.35f) 0.75f else 0.05f
                    EqPreset.NIGHT -> if (ratio < 0.3f || ratio > 0.75f) -0.35f else 0.2f
                }
                if (safety.noiseFilter) {
                    // Speech-clarity bandpass shaping (300Hz-3.4kHz emphasis + sub-bass rumble & high-frequency hiss attenuation)
                    val centerHz = runCatching { equalizer.getCenterFreq(b.toShort()) / 1000 }.getOrDefault(-1)
                    when {
                        centerHz in 0..260 -> targetFactor -= 0.65f
                        centerHz in 600..3400 -> targetFactor += 0.28f
                        centerHz > 5000 -> targetFactor -= 0.35f
                        ratio < 0.25f -> targetFactor -= 0.55f
                        ratio > 0.80f -> targetFactor -= 0.30f
                        else -> targetFactor += 0.20f
                    }
                }
                val level = (targetFactor.coerceIn(-1f, 1f) * span).toInt()
                    .coerceIn(minLv, maxLv)
                    .toShort()
                equalizer.setBandLevel(b.toShort(), level)
            }
        }
    }
    runCatching {
        if (enhancer != null) {
            val boostMb = ((safety.audioBoost - 1.0f).coerceIn(0f, 1.5f) * 1000f).toInt()
            enhancer.setTargetGain(boostMb)
        }
    }
}
