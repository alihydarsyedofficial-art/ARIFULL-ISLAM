package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
import android.widget.Toast
import android.media.PlaybackParams
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.NoiseSuppressor
import android.media.audiofx.PresetReverb
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.example.model.VideoQualityMode
import com.example.model.VideoSummaryState
import com.example.util.ShieldBlockCategory
import com.example.service.AudioStreamPreloader
import com.example.service.BackgroundAudioController
import com.example.service.PrebufferedHttpMediaDataSource
import com.example.service.PrewarmedVideoHeadCache
import com.example.service.PrewarmedVideoHeadEntry
import com.example.firebase.CloudUserSyncRepository
import com.example.security.PinBiometricLockHelper
import com.example.util.AppStrings
import com.example.util.Batch1AspectMode
import com.example.util.Batch1PlayerSettings
import com.example.util.Batch1PlayerStore
import com.example.util.Batch2AudioSettings
import com.example.util.Batch2AudioStore
import com.example.util.Batch3PlayerSettings
import com.example.util.Batch3StudioStore
import com.example.util.AbClipBookmark
import com.example.util.Batch6PlayerManager
import com.example.util.Batch6PlayerSettings
import com.example.util.Batch7AudioManager
import com.example.util.Batch7AudioSettings
import com.example.util.CustomEqPreset
import com.example.util.TrackTrim
import com.example.util.VideoChapter
import com.example.util.VideoChaptersParser
import com.example.util.SubtitleVerticalPos
import com.example.util.DetectedGender
import com.example.util.FaceGenderBlurEngine
import com.example.util.FaceScanResult
import com.example.util.NetworkDataSaver
import com.example.util.RepeatEndAction
import com.example.util.TimestampBookmark
import com.example.util.VideoDubbingSpeaker
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    onPlayLocalMedia: ((MediaItem) -> Unit)? = null,
    onShuffleLikedMix: ((List<MediaItem>) -> Unit)? = null,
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
    onSelectDubVoiceSpeed: (Float) -> Unit = {},
    onToggleDubMuteOriginal: (Boolean) -> Unit = {},
    onToggleDubSubtitles: (Boolean) -> Unit = {},
    onToggleDubVoice: (Boolean) -> Unit = {},
    onToggleBilingualCaptions: () -> Unit = {},
    onOpenLiveTranslate: (DubbingLanguage, String) -> Unit = { _, _ -> },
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
    onUpdateVideoQuality: (VideoQualityMode, Boolean, Boolean) -> Unit = { _, _, _ -> },
    shieldBlockReason: Pair<ShieldBlockCategory, String>? = null,
    onCaptureShieldFrame: ((MediaItem, android.graphics.Bitmap?) -> Unit)? = null,
    onShieldAllowOnce: () -> Unit = {},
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
    var showQualitySheet by remember { mutableStateOf(false) }
    var activeVideoHeightPx by remember(currentMedia.id) { mutableIntStateOf(0) }
    var qualityUpgradeToast by remember(currentMedia.id) { mutableStateOf<String?>(null) }
    val playerScope = rememberCoroutineScope()
    LaunchedEffect(qualityUpgradeToast) {
        if (!qualityUpgradeToast.isNullOrBlank()) {
            delay(3_200L)
            qualityUpgradeToast = null
        }
    }
    LaunchedEffect(currentMedia.id, currentMedia.source, safety.blockExplainClickbait, safety.blockFakeVideos) {
        if (currentMedia.source == MediaSource.YOUTUBE && (safety.blockExplainClickbait || safety.blockFakeVideos) && shieldBlockReason == null) {
            delay(4_000L)
            onCaptureShieldFrame?.invoke(currentMedia, null)
        }
    }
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
    var seekMsCommand by remember(currentMedia.id, currentMedia.source) {
        mutableStateOf<Pair<Long, Long>?>(null)
    }
    var batch1Settings by remember {
        mutableStateOf(Batch1PlayerStore.loadSettings(context))
    }
    var batch2Settings by remember {
        mutableStateOf(Batch2AudioStore.loadSettings(context))
    }
    var batch6Settings by remember {
        mutableStateOf(Batch6PlayerManager.loadSettings(context))
    }
    var batch7Settings by remember {
        mutableStateOf(Batch7AudioManager.loadSettings(context))
    }
    var isCurrentLiked by remember(currentMedia.id) {
        mutableStateOf(Batch7AudioManager.isTrackLiked(context, currentMedia.id))
    }
    var likedTracksCount by remember(currentMedia.id) {
        mutableIntStateOf(Batch7AudioManager.loadLikedTracks(context).size)
    }
    var customEqPresets by remember {
        mutableStateOf(Batch7AudioManager.loadCustomEqPresets(context))
    }
    var lyricsNote by remember(currentMedia.id) {
        mutableStateOf(Batch7AudioManager.loadLyricsNote(context, currentMedia.id))
    }
    var savedChannelSpeed by remember(currentMedia.channel) {
        mutableStateOf(Batch7AudioManager.getSavedSpeedForChannel(context, currentMedia.channel))
    }
    fun updateBatch7Settings(next: Batch7AudioSettings) {
        batch7Settings = Batch7AudioManager.saveSettings(context, next)
    }
    var batch6SpeedOverride by remember(safety.playbackSpeed) { mutableStateOf<Float?>(null) }
    LaunchedEffect(currentMedia.channel, batch7Settings.perChannelSpeedMemory) {
        val chSpd = Batch7AudioManager.getSavedSpeedForChannel(context, currentMedia.channel)
        savedChannelSpeed = chSpd
        if (batch7Settings.perChannelSpeedMemory && chSpd != null) {
            batch6SpeedOverride = chSpd
        }
    }
    var isHold2xActive by remember { mutableStateOf(false) }
    var batch6VolumeOverridePct by remember { mutableStateOf<Int?>(null) }
    var trackTrim by remember(currentMedia.id) {
        mutableStateOf(Batch6PlayerManager.loadTrackTrim(context, currentMedia.id))
    }
    var appliedIntroTrim by remember(currentMedia.id) { mutableStateOf(false) }
    var appliedOutroTrim by remember(currentMedia.id) { mutableStateOf(false) }
    var chaptersText by remember(currentMedia.id) {
        mutableStateOf(Batch6PlayerManager.loadChaptersText(context, currentMedia.id))
    }
    val videoChapters = remember(chaptersText) { VideoChaptersParser.parse(chaptersText) }
    var abClips by remember(currentMedia.id) {
        mutableStateOf(Batch6PlayerManager.loadAbClips(context, currentMedia.id))
    }
    var ambientColorArgb by remember(currentMedia.id) { mutableStateOf<Int?>(null) }
    var showDrivingMode by remember { mutableStateOf(false) }
    val effectivePlaybackSpeed = when {
        isHold2xActive -> 2.0f
        batch2Settings.slowedReverb -> 0.85f
        else -> batch6SpeedOverride ?: safety.playbackSpeed
    }
    fun updateBatch2Settings(next: Batch2AudioSettings) {
        batch2Settings = next
        Batch2AudioStore.saveSettings(context, next)
    }
    fun updateBatch6Settings(next: Batch6PlayerSettings) {
        val saved = Batch6PlayerManager.saveSettings(context, next)
        batch6Settings = saved
    }
    LaunchedEffect(batch6Settings.rotationLock, isFullscreenLandscape) {
        Batch6PlayerManager.applyRotationLock(
            activity = context as? Activity,
            lock = batch6Settings.rotationLock,
            fullscreenOverride = isFullscreenLandscape
        )
    }
    LaunchedEffect(batch6Settings.ambientGlowEnabled, currentMedia.id, currentMedia.thumbnailUrl) {
        if (!batch6Settings.ambientGlowEnabled) {
            ambientColorArgb = null
            return@LaunchedEffect
        }
        ambientColorArgb = Batch6PlayerManager.sampleAmbientColorArgb(currentMedia.thumbnailUrl)
    }
    var batch3Settings by remember {
        mutableStateOf(Batch3StudioStore.loadPlayerSettings(context))
    }
    fun updateBatch3Settings(next: Batch3PlayerSettings) {
        batch3Settings = next
        Batch3StudioStore.savePlayerSettings(context, next)
    }
    var subtitleExportFeedback by remember(currentMedia.id) { mutableStateOf<String?>(null) }
    var pendingSubtitleExport by remember(currentMedia.id) { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(pendingSubtitleExport) {
        val req = pendingSubtitleExport ?: return@LaunchedEffect
        val format = req.second
        val cuesSnapshot = autoDubState.cues
        val titleSnapshot = currentMedia.title
        val bilingualSnapshot = safety.bilingualCaptions
        val res = withContext(Dispatchers.IO) {
            Batch3StudioStore.exportSubtitlesToDownloads(
                context = context,
                videoTitle = titleSnapshot,
                cues = cuesSnapshot,
                format = format,
                bilingual = bilingualSnapshot
            )
        }
        subtitleExportFeedback = res.fold(
            onSuccess = { it },
            onFailure = { it.message ?: "Subtitle export failed." }
        )
    }
    LaunchedEffect(subtitleExportFeedback) {
        if (subtitleExportFeedback != null) {
            delay(4000L)
            subtitleExportFeedback = null
        }
    }
    val continueWatchingBucket = currentPlaybackSec / 5
    LaunchedEffect(currentMedia.id, continueWatchingBucket) {
        if (currentPlaybackSec >= 10) {
            val durSec = currentMedia.durationSec.toInt().coerceAtLeast(0)
            val snapshotMedia = currentMedia
            val snapshotPos = currentPlaybackSec
            withContext(Dispatchers.IO) {
                if (!com.example.util.Batch5PrivacyManager.loadSettings(context).incognitoMode) {
                    Batch3StudioStore.recordContinueWatching(
                        context = context,
                        media = snapshotMedia,
                        positionSec = snapshotPos,
                        durationSec = durSec
                    )
                }
            }
        }
    }
    var allBookmarks by remember {
        mutableStateOf(Batch1PlayerStore.loadBookmarks(context))
    }
    val currentVideoBookmarks = remember(allBookmarks, currentMedia.id) {
        allBookmarks.filter { it.videoId == currentMedia.id }.sortedBy { it.timeSec }
    }
    var touchLocked by remember(currentMedia.id) { mutableStateOf(false) }
    var isUnlockPressing by remember(currentMedia.id) { mutableStateOf(false) }
    var holdUnlockProgress by remember(currentMedia.id) { mutableFloatStateOf(0f) }
    var repeatCompletedCount by remember(currentMedia.id, currentMedia.source) { mutableIntStateOf(0) }
    var autoplayCountdownSec by remember(currentMedia.id, currentMedia.source) { mutableStateOf<Int?>(null) }
    var activeSurfaceHostView by remember(currentMedia.id, currentMedia.source) { mutableStateOf<View?>(null) }
    var snapshotFeedback by remember(currentMedia.id) { mutableStateOf<String?>(null) }
    var isCapturingSnapshot by remember(currentMedia.id) { mutableStateOf(false) }
    var stagePinchZoomScale by remember(currentMedia.id, currentMedia.source) { mutableFloatStateOf(1f) }
    var stageGestureHud by remember(currentMedia.id, currentMedia.source) { mutableStateOf<String?>(null) }
    var stageBrightnessLevel by remember {
        val initB = runCatching {
            (context as? Activity)?.window?.attributes?.screenBrightness?.takeIf { it in 0.05f..1f } ?: 0.55f
        }.getOrDefault(0.55f)
        mutableFloatStateOf(initB)
    }

    LaunchedEffect(batch1Settings.repeatTargetCount) {
        repeatCompletedCount = 0
    }

    LaunchedEffect(autoplayCountdownSec) {
        val sec = autoplayCountdownSec ?: return@LaunchedEffect
        if (sec <= 0) {
            autoplayCountdownSec = null
            onNext()
        } else {
            delay(1000L)
            if (autoplayCountdownSec == sec) {
                autoplayCountdownSec = sec - 1
            }
        }
    }

    LaunchedEffect(isUnlockPressing, touchLocked) {
        if (!touchLocked || !isUnlockPressing) {
            holdUnlockProgress = 0f
            return@LaunchedEffect
        }
        val stepCount = 13
        val stepDelayMs = 50L
        for (i in 1..stepCount) {
            holdUnlockProgress = i.toFloat() / stepCount.toFloat()
            delay(stepDelayMs)
            if (!isUnlockPressing) {
                holdUnlockProgress = 0f
                return@LaunchedEffect
            }
        }
        touchLocked = false
        isUnlockPressing = false
        holdUnlockProgress = 0f
        playerHudFeedback = System.nanoTime() to "Unlocked"
    }

    LaunchedEffect(stageGestureHud) {
        if (stageGestureHud != null) {
            delay(950L)
            stageGestureHud = null
        }
    }

    LaunchedEffect(snapshotFeedback) {
        if (snapshotFeedback != null) {
            delay(3200L)
            snapshotFeedback = null
        }
    }

    fun updateBatch1Settings(next: Batch1PlayerSettings) {
        batch1Settings = next
        Batch1PlayerStore.saveSettings(context, next)
    }

    fun triggerStepSeekMs(deltaMs: Long) {
        if (playbackMode == PlaybackMode.MP3) {
            val targetMs = (backgroundPlayback.positionMs + deltaMs).coerceAtLeast(0L)
            BackgroundAudioController.seekTo(context, targetMs)
            currentPlaybackSec = (targetMs / 1000L).toInt()
        } else if (currentMedia.source == MediaSource.DIRECT_STREAM) {
            val baseMs = (currentPlaybackSec.toLong() * 1000L).coerceAtLeast(0L)
            val targetMs = (baseMs + deltaMs).coerceAtLeast(0L)
            seekMsCommand = System.nanoTime() to targetMs
            currentPlaybackSec = (targetMs / 1000L).toInt()
        } else {
            // YouTube WebView iframe API exposes integer-second seekTo
            val deltaSec = if (kotlin.math.abs(deltaMs) < 1000L) {
                if (deltaMs > 0) 1 else -1
            } else {
                (deltaMs / 1000L).toInt()
            }
            val targetSec = (currentPlaybackSec + deltaSec).coerceAtLeast(0)
            currentPlaybackSec = targetSec
            seekCommand = System.nanoTime() to targetSec
        }
        val label = when {
            deltaMs == 1000L -> "+1s"
            deltaMs == -1000L -> "-1s"
            deltaMs > 0L -> "+1f"
            else -> "-1f"
        }
        playerHudFeedback = System.nanoTime() to label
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

    // Batch 2 (#16): Real headphone disconnect (ACTION_AUDIO_BECOMING_NOISY) & incoming call AudioFocus pause/auto-resume
    val latestIsPlayingForFocus by rememberUpdatedState(isVideoPlaying)
    val latestMediaSourceForFocus by rememberUpdatedState(currentMedia.source)
    val latestPlaybackModeForFocus by rememberUpdatedState(playbackMode)
    DisposableEffect(context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var resumeAfterTransientLoss = false

        fun pauseVideoFromSystem() {
            if (latestPlaybackModeForFocus != PlaybackMode.MP4) return
            if (latestMediaSourceForFocus == MediaSource.YOUTUBE) {
                webPauseCommand = System.nanoTime() to true
                isVideoPlaying = false
            } else if (latestIsPlayingForFocus) {
                nativePlayPauseToggleTick += 1L
                isVideoPlaying = false
            }
        }

        fun resumeVideoFromSystem() {
            if (latestPlaybackModeForFocus != PlaybackMode.MP4) return
            if (latestMediaSourceForFocus == MediaSource.YOUTUBE) {
                webPauseCommand = System.nanoTime() to false
                isVideoPlaying = true
            } else if (!latestIsPlayingForFocus) {
                nativePlayPauseToggleTick += 1L
                isVideoPlaying = true
            }
        }

        val noisyReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && latestIsPlayingForFocus) {
                    resumeAfterTransientLoss = false
                    pauseVideoFromSystem()
                }
            }
        }

        val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    resumeAfterTransientLoss = false
                    if (latestIsPlayingForFocus) pauseVideoFromSystem()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (latestIsPlayingForFocus) {
                        resumeAfterTransientLoss = true
                        pauseVideoFromSystem()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (resumeAfterTransientLoss) {
                        resumeAfterTransientLoss = false
                        resumeVideoFromSystem()
                    }
                }
            }
        }

        runCatching {
            ContextCompat.registerReceiver(
                context,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        val focusReq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && am != null) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
                .also { runCatching { am.requestAudioFocus(it) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am?.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
            null
        }

        onDispose {
            runCatching { context.unregisterReceiver(noisyReceiver) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null && am != null) {
                runCatching { am.abandonAudioFocusRequest(focusReq) }
            } else {
                @Suppress("DEPRECATION")
                runCatching { am?.abandonAudioFocus(focusListener) }
            }
        }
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
            // Settle grace prevents transient embed/fallback handoff from flashing an error overlay prematurely
            delay(3500L)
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
        delay(9000L)
        if (
            !isVideoPlaying &&
            !hasEverStartedPlaying &&
            !isDirectStreamLoading &&
            currentMedia.source == MediaSource.YOUTUBE &&
            playbackMode == PlaybackMode.MP4
        ) {
            if (!directStreamFailed) {
                onSilentRetryStream(currentMedia.copy(startPositionMs = currentPlaybackSec * 1000L))
                delay(6500L)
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

    LaunchedEffect(showOnVideoControls, isVideoPlaying, onVideoControlsInteractionTick, batch3Settings.autoHideDelaySec) {
        val delaySec = batch3Settings.autoHideDelaySec
        if (showOnVideoControls && isVideoPlaying && delaySec > 0) {
            delay(delaySec * 1000L)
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

    LaunchedEffect(autoDubState.voiceSpeed, safety.playbackSpeed, activeDubCue?.speakerGender) {
        dubSpeaker.updateSpeechRate(
            playbackSpeed = safety.playbackSpeed,
            dubVoiceSpeed = autoDubState.voiceSpeed,
            speakerGender = activeDubCue?.speakerGender ?: "male"
        )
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
                dubVoiceSpeed = autoDubState.voiceSpeed,
                speakerGender = cue.speakerGender
            )
        }
    }

    val isAbLoopActive =
        safety.abLoopA != null && safety.abLoopB != null && safety.abLoopB > safety.abLoopA

    var isVideoEndedOverlay by remember(currentMedia.id, currentMedia.source) { mutableStateOf(false) }
    val baseVolForFade = batch6VolumeOverridePct ?: audioVolumePercent
    val sleepFadeMult = Batch7AudioManager.computeSleepFadeMultiplier(
        enabled = batch7Settings.sleepFadeOutEnabled,
        remainingSec = sleepTimerRemainingSec
    )
    val latestAudioVolumePercent by rememberUpdatedState(
        (baseVolForFade * sleepFadeMult).toInt().coerceIn(0, 100)
    )
    LaunchedEffect(currentPlaybackSec, isVideoPlaying, trackTrim, playbackMode) {
        if (playbackMode != PlaybackMode.MP4 || !isVideoPlaying) return@LaunchedEffect
        val durSec = currentMedia.durationSec.toInt().coerceAtLeast(0)
        if (trackTrim.introSec > 0 && !appliedIntroTrim && currentPlaybackSec < trackTrim.introSec) {
            appliedIntroTrim = true
            currentPlaybackSec = trackTrim.introSec
            seekCommand = System.nanoTime() to trackTrim.introSec
            seekMsCommand = System.nanoTime() to (trackTrim.introSec * 1000L)
            playerHudFeedback = System.nanoTime() to "Skipped intro (${VideoChapter.formatTimestamp(trackTrim.introSec)})"
        } else if (
            trackTrim.outroSec > 0 &&
            !appliedOutroTrim &&
            durSec > trackTrim.introSec + trackTrim.outroSec + 2 &&
            currentPlaybackSec >= durSec - trackTrim.outroSec
        ) {
            appliedOutroTrim = true
            onVideoEnded()
        }
    }
    val latestOnVideoEnded by rememberUpdatedState<() -> Unit> {
        val nextCompleted = repeatCompletedCount + 1
        when (Batch1PlayerStore.resolveEndedRepeatAction(nextCompleted, batch1Settings.repeatTargetCount)) {
            RepeatEndAction.REPEAT -> {
                repeatCompletedCount = nextCompleted
                isVideoEndedOverlay = false
                autoplayCountdownSec = null
                currentPlaybackSec = 0
                seekCommand = System.nanoTime() to 0
                seekMsCommand = System.nanoTime() to 0L
                webPauseCommand = System.nanoTime() to false
                playerHudFeedback = System.nanoTime() to (
                    if (batch1Settings.repeatTargetCount == 0) "Looping ∞"
                    else "Repeat $nextCompleted/${batch1Settings.repeatTargetCount}"
                )
            }
            RepeatEndAction.STOP -> {
                repeatCompletedCount = batch1Settings.repeatTargetCount
                autoplayCountdownSec = null
                isVideoEndedOverlay = true
            }
            RepeatEndAction.NEXT -> {
                repeatCompletedCount = 0
                if (batch1Settings.autoplayCountdownEnabled) {
                    isVideoEndedOverlay = false
                    autoplayCountdownSec = 5
                } else {
                    isVideoEndedOverlay = true
                    onVideoEnded()
                }
            }
        }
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
                            mutableStateOf(!allowWebViewFallback)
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
                                else -> showInitialDirectShield = false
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
                            var webPosterDismissed by remember(currentMedia.id, webReloadNonce) {
                                mutableStateOf(false)
                            }
                            LaunchedEffect(currentMedia.id, webReloadNonce, isVideoPlaying) {
                                if (isVideoPlaying) {
                                    webPosterDismissed = true
                                } else {
                                    delay(7000L)
                                    webPosterDismissed = true
                                }
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                                YouTubeWebPlayer(
                                    videoId = currentMedia.id,
                                    reloadNonce = webReloadNonce,
                                    safety = latestSafetyState.copy(playbackSpeed = effectivePlaybackSpeed),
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
                                            webPosterDismissed = true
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
                                            // Mark error softly so settle grace waits for active fallback handoff before showing UI error
                                            hasIframeError = true
                                        }
                                    }
                                )
                                if (!isVideoPlaying && !hasEverStartedPlaying && !webPosterDismissed) {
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
                                                alpha = 0.6f
                                            )
                                        }
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(if (compactSurface) 26.dp else 40.dp),
                                            strokeWidth = if (compactSurface) 2.dp else 2.6.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = Color.White.copy(alpha = 0.16f)
                                        )
                                    }
                                }
                            }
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
                            var recoveryPosterDismissed by remember(currentMedia.id, webReloadNonce) {
                                mutableStateOf(false)
                            }
                            LaunchedEffect(currentMedia.id, webReloadNonce, isVideoPlaying) {
                                if (isVideoPlaying) {
                                    recoveryPosterDismissed = true
                                } else {
                                    delay(7000L)
                                    recoveryPosterDismissed = true
                                }
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                                YouTubeWebPlayer(
                                    videoId = currentMedia.id,
                                    reloadNonce = webReloadNonce,
                                    safety = latestSafetyState.copy(playbackSpeed = effectivePlaybackSpeed),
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
                                            recoveryPosterDismissed = true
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
                                        hasIframeError = true
                                    }
                                )
                                if (!isVideoPlaying && !hasEverStartedPlaying && !recoveryPosterDismissed) {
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
                                                alpha = 0.6f
                                            )
                                        }
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(if (compactSurface) 26.dp else 40.dp),
                                            strokeWidth = if (compactSurface) 2.dp else 2.6.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = Color.White.copy(alpha = 0.16f)
                                        )
                                    }
                                }
                            }
                        } else {
                            val activeDirectUrl = currentMedia.streamUrl.orEmpty()
                            val useMedia3Engine = currentMedia.source == MediaSource.DIRECT_STREAM &&
                                activeDirectUrl.startsWith("https://") &&
                                isMedia3PreferredStream(activeDirectUrl, currentMedia.mimeType)
                            if (useMedia3Engine) {
                                Media3StreamPlayer(
                                    media = currentMedia,
                                    streamUrl = activeDirectUrl,
                                    fallbackStreamUrls = currentMedia.streamCandidates.filter {
                                        it.startsWith("https://") && it != activeDirectUrl
                                    }.distinct().take(4),
                                    adaptiveAudioUrl = currentMedia.audioUrl?.takeIf {
                                        it.startsWith("https://") &&
                                            it != activeDirectUrl &&
                                            currentMedia.mimeType?.contains("mpegurl", ignoreCase = true) != true
                                    },
                                    userAgent = currentMedia.streamUserAgents.firstOrNull().orEmpty(),
                                    playbackSpeed = effectivePlaybackSpeed,
                                    volumeFraction = (latestAudioVolumePercent / 100f).coerceIn(0f, 1f),
                                    vocalFilterEnabled = vocalFilterActive,
                                    loudnessNormalize = batch2Settings.loudnessNormalize,
                                    slowedReverb = batch2Settings.slowedReverb,
                                    manualBassStrength = batch2Settings.manualBassStrength,
                                    manualVocalBoostMb = batch2Settings.manualVocalBoostMb,
                                    smoothFade = batch2Settings.smoothFade,
                                    stereoBalance = batch2Settings.stereoBalance,
                                    monoOutput = batch2Settings.monoOutput,
                                    pitchLockEnabled = batch7Settings.pitchLockEnabled,
                                    rumbleCutHz = if (batch7Settings.rumbleCutEnabled) batch7Settings.rumbleCutHz else 0,
                                    hideHud = compactSurface || latestIsInPipMode,
                                    fillCrop = latestSafetyState.videoFillCrop,
                                    aspectMode = batch1Settings.aspectMode,
                                    skipSilenceEnabled = batch1Settings.autoSkipSilence,
                                    videoBrightness = batch1Settings.videoBrightness,
                                    videoContrast = batch1Settings.videoContrast,
                                    videoSaturation = batch1Settings.videoSaturation,
                                    startPositionMs = currentMedia.startPositionMs,
                                    seekCommand = seekCommand,
                                    seekMsCommand = seekMsCommand,
                                    externalPlayPauseToggleTick = nativePlayPauseToggleTick,
                                    enableFaceBlurScan = latestSafetyState.faceBlurMode.needsFaceDetection,
                                    blurWomenEnabled = latestSafetyState.faceBlurMode.isWomenBlurEnabled,
                                    blurMenEnabled = latestSafetyState.faceBlurMode.isMenBlurEnabled,
                                    faceScanIntervalMs = latestThermalGuard.recommendedFaceScanIntervalMs,
                                    videoQualityMode = latestSafetyState.videoQualityMode,
                                    autoRecoverResolution = latestSafetyState.autoRecoverResolution,
                                    isResolutionLocked = latestSafetyState.isResolutionLocked,
                                    forcePausedByShield = shieldBlockReason != null,
                                    onActiveVideoHeightChanged = { h -> activeVideoHeightPx = h },
                                    onQualityUpgraded = { msg -> qualityUpgradeToast = msg },
                                    onCaptureAiFrame = { bmp -> onCaptureShieldFrame?.invoke(currentMedia, bmp) },
                                    onFaceScanResult = { result -> faceScanResult = result },
                                    onSurfaceHostViewChanged = { view -> activeSurfaceHostView = view },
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
                                    safety = latestSafetyState.copy(playbackSpeed = effectivePlaybackSpeed),
                                    thermalGuard = latestThermalGuard,
                                    audioVolumePercent = latestAudioVolumePercent,
                                    seekCommand = seekCommand,
                                    seekMsCommand = seekMsCommand,
                                    aspectMode = batch1Settings.aspectMode,
                                    videoBrightness = batch1Settings.videoBrightness,
                                    videoContrast = batch1Settings.videoContrast,
                                    videoSaturation = batch1Settings.videoSaturation,
                                    batch2Settings = batch2Settings,
                                    storyboardPreviewEnabled = batch6Settings.storyboardPreviewEnabled,
                                    chapters = videoChapters,
                                    hideHud = compactSurface || latestIsInPipMode,
                                    isStreamLoading = latestIsDirectStreamLoading,
                                    streamStateFeedback = latestStreamStateFeedback,
                                    externalPlayPauseToggleTick = nativePlayPauseToggleTick,
                                    onToggleVideoFillCrop = onToggleVideoFillCrop,
                                    onSurfaceHostViewChanged = { view -> activeSurfaceHostView = view },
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (batch6Settings.ambientGlowEnabled && ambientColorArgb != null && !isInPipMode) {
                                    Modifier.background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color(ambientColorArgb!!).copy(alpha = 0.28f),
                                                Color.Black
                                            )
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clipToBounds()
                            .graphicsLayer {
                                scaleX = stagePinchZoomScale
                                scaleY = stagePinchZoomScale
                            }
                    ) {
                        liveMp4MediaSurface(false)
                    }
                }

                // Live Smart Quality Badge (top-end) & Upgrade Toast Pill
                if (playbackMode == PlaybackMode.MP4 && embedError == null && !isMiniPlayer && !isInPipMode) {
                    val qualityBadgeText = buildString {
                        if (activeVideoHeightPx > 0) {
                            append("${activeVideoHeightPx}p")
                        } else if (safety.videoQualityMode == VideoQualityMode.AUTO_SMART) {
                            append("Auto")
                        } else {
                            append(safety.videoQualityMode.label)
                        }
                        append(if (safety.isResolutionLocked) " • Lock" else " • Auto")
                    }
                    Surface(
                        onClick = { showQualitySheet = true },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .heightIn(min = 48.dp)
                            .testTag("player_quality_badge")
                            .semantics { contentDescription = "Video quality $qualityBadgeText. Tap to change." }
                    ) {
                        Text(
                            text = qualityBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !qualityUpgradeToast.isNullOrBlank(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                            modifier = Modifier.testTag("quality_upgrade_toast")
                        ) {
                            Text(
                                text = qualityUpgradeToast.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Shield Block Overlay (Play-Time AI Explain / Clickbait / Fake)
                if (shieldBlockReason != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.94f))
                            .clickable(enabled = true) {}
                            .testTag("shield_block_overlay")
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "TRICK A4IF Smart Shield",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = shieldBlockReason.first.labelBn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = shieldBlockReason.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onNext() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("shield_skip_next_btn")
                                        .semantics { contentDescription = "পরবর্তী আসল ভিডিও চালান" }
                                ) {
                                    Text("পরবর্তী আসল ভিডিও চালান", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onShieldAllowOnce() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("shield_allow_once_btn")
                                        .semantics { contentDescription = "শুধু এইবার দেখুন" }
                                ) {
                                    Text("শুধু এইবার দেখুন", color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (showQualitySheet) {
                    @OptIn(ExperimentalMaterial3Api::class)
                    ModalBottomSheet(
                        onDismissRequest = { showQualitySheet = false },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Video Quality & Auto Recovery",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VideoQualityMode.values().forEach { mode ->
                                    val selected = safety.videoQualityMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onUpdateVideoQuality(
                                                mode,
                                                safety.autoRecoverResolution,
                                                if (mode == VideoQualityMode.AUTO_SMART) false else safety.isResolutionLocked
                                            )
                                        },
                                        label = { Text(mode.label) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("quality_option_${mode.name}")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto Recover Quality", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("নেট ঠিক হলে অটোমেটিক HD-তে আপগ্রেড হবে", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                androidx.compose.material3.Switch(
                                    checked = safety.autoRecoverResolution,
                                    onCheckedChange = { enabled ->
                                        onUpdateVideoQuality(safety.videoQualityMode, enabled, safety.isResolutionLocked)
                                    },
                                    modifier = Modifier.testTag("quality_auto_recover_switch")
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lock Resolution", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("সিলেক্ট করা রেজোলিউশন ডাউন হতে দেবে না", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                androidx.compose.material3.Switch(
                                    checked = safety.isResolutionLocked,
                                    onCheckedChange = { locked ->
                                        onUpdateVideoQuality(safety.videoQualityMode, safety.autoRecoverResolution, locked)
                                    },
                                    modifier = Modifier.testTag("quality_lock_switch")
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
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
                            safety.faceBlurMode == FaceBlurMode.FULL_BLUR -> "Full Blur"
                            !isDirectVideoReady && latestIsDirectStreamLoading ->
                                "${safety.faceBlurMode.label} • Loading…"
                            !isDirectVideoReady && directStreamFailed ->
                                "${safety.faceBlurMode.label} • Retry"
                            !isDirectVideoReady && currentMedia.source == MediaSource.YOUTUBE ->
                                "${safety.faceBlurMode.label} • Tap to scan"
                            !isDirectVideoReady -> "${safety.faceBlurMode.label} • Preparing…"
                            activeMasks.isNotEmpty() ->
                                "${safety.faceBlurMode.label} • ${activeMasks.size}"
                            else -> "${safety.faceBlurMode.label} • Scanning"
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


                // #24 Non-blocking Extra Night Dimmer & Warm Eye-Care Tint overlay
                if (batch3Settings.nightDimmerPct > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = (batch3Settings.nightDimmerPct / 100f).coerceIn(0f, 0.75f)))
                    )
                }
                if (batch3Settings.warmTintPct > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFFF8C1A).copy(alpha = (batch3Settings.warmTintPct / 100f * 0.5f).coerceIn(0f, 0.25f)))
                    )
                }

                if (
                    isDubActive &&
                    autoDubState.showSubtitles &&
                    activeDubCue != null &&
                    embedError == null
                ) {
                    val subAlign = when (batch3Settings.subtitlePosition) {
                        SubtitleVerticalPos.TOP -> Alignment.TopCenter
                        SubtitleVerticalPos.LOWER_MID -> Alignment.Center
                        SubtitleVerticalPos.BOTTOM -> Alignment.BottomCenter
                    }
                    val subTextColor = Color(batch3Settings.subtitleColorHex)
                    val subBgAlpha = batch3Settings.subtitleBgOpacity.coerceIn(0f, 0.95f)
                    val subFontSp = batch3Settings.subtitleFontSizeSp.coerceIn(12f, 26f)
                    Surface(
                        color = Color.Black.copy(alpha = subBgAlpha),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(subAlign)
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
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = androidx.compose.ui.unit.TextUnit(
                                            (subFontSp - 2f).coerceAtLeast(10f),
                                            androidx.compose.ui.unit.TextUnitType.Sp
                                        )
                                    ),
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
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = androidx.compose.ui.unit.TextUnit(
                                            subFontSp,
                                            androidx.compose.ui.unit.TextUnitType.Sp
                                        ),
                                        lineHeight = androidx.compose.ui.unit.TextUnit(
                                            subFontSp * 1.32f,
                                            androidx.compose.ui.unit.TextUnitType.Sp
                                        )
                                    ),
                                    color = subTextColor,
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
                            .pointerInput(currentMedia.id, currentMedia.source, batch1Settings.doubleTapSeekSec) {
                                detectTapGestures(
                                    onTap = {
                                        showOnVideoControls = !showOnVideoControls
                                        if (showOnVideoControls) {
                                            onVideoControlsInteractionTick += 1
                                        }
                                    },
                                    onDoubleTap = { offset ->
                                        val third = size.width / 3f
                                        val dtSec = batch1Settings.doubleTapSeekSec
                                        when {
                                            offset.x < third -> {
                                                triggerQuickSeek(-dtSec)
                                            }
                                            offset.x > third * 2f -> {
                                                triggerQuickSeek(dtSec)
                                            }
                                            else -> {
                                                togglePlayPauseAction()
                                            }
                                        }
                                    }
                                )
                            }
                            .pointerInput(currentMedia.id, currentMedia.source) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var didPinch = false
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.count { it.pressed }
                                        if (pressed >= 2) {
                                            val zoom = event.calculateZoom()
                                            if (kotlin.math.abs(zoom - 1f) > 0.005f) {
                                                didPinch = true
                                                val nextScale = (stagePinchZoomScale * zoom).coerceIn(1f, 2.5f)
                                                stagePinchZoomScale = nextScale
                                                stageGestureHud = if (nextScale <= 1.05f) {
                                                    "Fit"
                                                } else {
                                                    "Zoom ${String.format(java.util.Locale.US, "%.1fx", nextScale)}"
                                                }
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                    if (didPinch && stagePinchZoomScale < 1.08f) {
                                        stagePinchZoomScale = 1f
                                    }
                                }
                            }
                            .pointerInput(currentMedia.id, currentMedia.source) {
                                var dragIsLeft = true
                                detectVerticalDragGestures(
                                    onDragStart = { startOffset ->
                                        dragIsLeft = startOffset.x < size.width / 2f
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        if (kotlin.math.abs(dragAmount) < 1f) return@detectVerticalDragGestures
                                        change.consume()
                                        val deltaNorm = (-dragAmount) / (size.height.coerceAtLeast(220).toFloat() * 0.85f)
                                        if (dragIsLeft) {
                                            stageBrightnessLevel = (stageBrightnessLevel + deltaNorm).coerceIn(0.05f, 1.0f)
                                            (context as? Activity)?.window?.let { win ->
                                                runCatching {
                                                    val lp = win.attributes
                                                    lp.screenBrightness = stageBrightnessLevel
                                                    win.attributes = lp
                                                }
                                            }
                                            stageGestureHud = "Brightness ${(stageBrightnessLevel * 100).toInt()}%"
                                        } else {
                                            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                            if (am != null) {
                                                runCatching {
                                                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                    val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                    val nextFrac = ((curVol.toFloat() / maxVol.toFloat()) + deltaNorm).coerceIn(0f, 1f)
                                                    val targetVol = (nextFrac * maxVol).toInt().coerceIn(0, maxVol)
                                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                                    stageGestureHud = "Volume ${((targetVol.toFloat() / maxVol.toFloat()) * 100).toInt()}%"
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            .pointerInput(currentMedia.id, currentMedia.source, currentPlaybackSec) {
                                var startSec = 0
                                var accumPx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        startSec = currentPlaybackSec
                                        accumPx = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        accumPx += dragAmount
                                        val deltaSec = ((accumPx / size.width.coerceAtLeast(240).toFloat()) * 90f).toInt()
                                        val targetSec = (startSec + deltaSec).coerceAtLeast(0)
                                        val sign = if (deltaSec >= 0) "+" else ""
                                        stageGestureHud = "${Batch1PlayerStore.formatTimestamp(targetSec)} (${sign}${deltaSec}s)"
                                    },
                                    onDragEnd = {
                                        val deltaSec = ((accumPx / size.width.coerceAtLeast(240).toFloat()) * 90f).toInt()
                                        if (kotlin.math.abs(deltaSec) >= 2) {
                                            val targetSec = (startSec + deltaSec).coerceAtLeast(0)
                                            currentPlaybackSec = targetSec
                                            seekCommand = System.nanoTime() to targetSec
                                        }
                                    }
                                )
                            }
                            .pointerInput(currentMedia.id, currentMedia.source, batch6Settings.holdTo2xEnabled) {
                                if (!batch6Settings.holdTo2xEnabled) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startPos = down.position
                                    var cancelledEarly = false
                                    val held = withTimeoutOrNull(380L) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val p = event.changes.firstOrNull { it.id == down.id }
                                            if (p == null || !p.pressed || event.changes.count { it.pressed } > 1) {
                                                cancelledEarly = true
                                                return@withTimeoutOrNull false
                                            }
                                            if ((p.position - startPos).getDistance() > 16f) {
                                                cancelledEarly = true
                                                return@withTimeoutOrNull false
                                            }
                                        }
                                    }
                                    if (!cancelledEarly && held == null) {
                                        isHold2xActive = true
                                        try {
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                if (ev.changes.none { it.pressed }) break
                                            }
                                        } finally {
                                            isHold2xActive = false
                                        }
                                    }
                                }
                            }
                            .testTag("player_video_gesture_layer")
                    )

                    if (isHold2xActive) {
                        Surface(
                            color = Color(0xE00B0F18),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                                .testTag("b6_hold2x_pill")
                        ) {
                            Text(
                                text = "2.0× Hold",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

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

                // Batch 1 minimal gesture HUD pill (brightness / volume / swipe seek / zoom)
                if (!isInPipMode && stageGestureHud != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC090910),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .testTag("b1_gesture_hud")
                    ) {
                        Text(
                            text = stageGestureHud.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                // Batch 1 (#12) Cancelable 5-second Autoplay Countdown Overlay
                if (!isInPipMode && autoplayCountdownSec != null && embedError == null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color(0xD80A0C12))
                            .testTag("b1_autoplay_countdown_overlay"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Next video in ${autoplayCountdownSec}s",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        autoplayCountdownSec = null
                                        latestOnNext()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b1_autoplay_play_now_btn")
                                ) {
                                    Text("Play Now")
                                }
                                OutlinedButton(
                                    onClick = {
                                        autoplayCountdownSec = null
                                        isVideoEndedOverlay = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b1_autoplay_cancel_btn")
                                ) {
                                    Text("Cancel", color = Color.White)
                                }
                            }
                        }
                    }
                }

                // Batch 1 (#1) Touch / Pocket Lock Overlay (hold continuously to unlock)
                if (!isInPipMode && touchLocked) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color(0x2E000000))
                            .pointerInput(currentMedia.id) {
                                detectTapGestures(
                                    onPress = {
                                        isUnlockPressing = true
                                        tryAwaitRelease()
                                        isUnlockPressing = false
                                    }
                                )
                            }
                            .testTag("b1_touch_lock_overlay"),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xD90A0C12),
                            modifier = Modifier
                                .padding(bottom = 18.dp)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    RoundedCornerShape(999.dp)
                                )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Screen locked",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Locked • Hold to unlock",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                                if (holdUnlockProgress > 0f) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { holdUnlockProgress },
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(4.dp)
                                    )
                                }
                            }
                        }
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
                                    placeholder = { Text("Worker URL") },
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                Batch1ControlsSection(
                                    settings = batch1Settings,
                                    isDirectVideoStream = currentMedia.source == MediaSource.DIRECT_STREAM && playbackMode == PlaybackMode.MP4,
                                    isVideoMode = playbackMode == PlaybackMode.MP4,
                                    currentPlaybackSec = currentPlaybackSec,
                                    repeatCompletedCount = repeatCompletedCount,
                                    bookmarks = currentVideoBookmarks,
                                    captionCues = autoDubState.cues,
                                    snapshotFeedback = snapshotFeedback,
                                    isCapturingSnapshot = isCapturingSnapshot,
                                    onUpdateSettings = { next -> updateBatch1Settings(next) },
                                    onEnableTouchLock = {
                                        showMoreOptionsMenu = false
                                        showOnVideoControls = false
                                        touchLocked = true
                                    },
                                    onStepSeekMs = { deltaMs -> triggerStepSeekMs(deltaMs) },
                                    onCaptureSnapshot = {
                                        if (isCapturingSnapshot) return@Batch1ControlsSection
                                        playerScope.launch {
                                            isCapturingSnapshot = true
                                            val result = Batch1PlayerStore.captureAndSaveFrame(
                                                context = context,
                                                surfaceHostView = activeSurfaceHostView,
                                                videoTitle = currentMedia.title
                                            )
                                            snapshotFeedback = result.fold(
                                                onSuccess = { msg -> msg },
                                                onFailure = { err -> err.message ?: "Snapshot unavailable on this stream." }
                                            )
                                            isCapturingSnapshot = false
                                        }
                                    },
                                    onAddBookmark = { note ->
                                        allBookmarks = Batch1PlayerStore.addBookmark(
                                            context = context,
                                            videoId = currentMedia.id,
                                            videoTitle = currentMedia.title,
                                            timeSec = currentPlaybackSec,
                                            note = note
                                        )
                                    },
                                    onDeleteBookmark = { id ->
                                        allBookmarks = Batch1PlayerStore.deleteBookmark(context, id)
                                    },
                                    onJumpToSec = { targetSec ->
                                        currentPlaybackSec = targetSec
                                        seekCommand = System.nanoTime() to targetSec
                                        showMoreOptionsMenu = false
                                    }
                                )
                                val activeDirectUrlForMenu = currentMedia.streamUrl.orEmpty()
                                val isMedia3ForMenu = currentMedia.source == MediaSource.DIRECT_STREAM &&
                                    activeDirectUrlForMenu.startsWith("https://") &&
                                    isMedia3PreferredStream(activeDirectUrlForMenu, currentMedia.mimeType)
                                Batch2AudioSection(
                                    settings = batch2Settings,
                                    isDirectMediaStream = currentMedia.source == MediaSource.DIRECT_STREAM && playbackMode == PlaybackMode.MP4,
                                    isMedia3Engine = isMedia3ForMenu,
                                    onUpdateSettings = { next -> updateBatch2Settings(next) },
                                    onOpenDrivingMode = {
                                        showMoreOptionsMenu = false
                                        showDrivingMode = true
                                    }
                                )
                                Batch3PlayerSection(
                                    settings = batch3Settings,
                                    bilingualCaptions = safety.bilingualCaptions,
                                    hasSubtitleCues = autoDubState.cues.isNotEmpty(),
                                    exportFeedback = subtitleExportFeedback,
                                    onUpdateSettings = { next -> updateBatch3Settings(next) },
                                    onToggleBilingualCaptions = onToggleBilingualCaptions,
                                    onExportSubtitles = { fmt ->
                                        pendingSubtitleExport = System.nanoTime() to fmt
                                    }
                                )
                                Batch6PlayerSection(
                                    settings = batch6Settings,
                                    activeSpeed = effectivePlaybackSpeed,
                                    volumePct = latestAudioVolumePercent,
                                    currentSec = currentPlaybackSec,
                                    durationSec = currentMedia.durationSec.toInt().coerceAtLeast(0),
                                    isDirectMediaStream = currentMedia.source == MediaSource.DIRECT_STREAM && playbackMode == PlaybackMode.MP4,
                                    trim = trackTrim,
                                    chaptersText = chaptersText,
                                    chapters = videoChapters,
                                    abLoopA = safety.abLoopA,
                                    abLoopB = safety.abLoopB,
                                    abClips = abClips,
                                    onUpdateSettings = { next -> updateBatch6Settings(next) },
                                    onSelectSpeed = { spd ->
                                        batch6SpeedOverride = spd
                                        playerHudFeedback = System.nanoTime() to "${spd}×"
                                    },
                                    onStepVolume = { delta ->
                                        val next = (latestAudioVolumePercent + delta).coerceIn(0, 100)
                                        batch6VolumeOverridePct = next
                                        playerHudFeedback = System.nanoTime() to "Volume $next%"
                                    },
                                    onUpdateTrim = { next ->
                                        trackTrim = Batch6PlayerManager.saveTrackTrim(context, currentMedia.id, next)
                                    },
                                    onSaveChaptersText = { text ->
                                        Batch6PlayerManager.saveChaptersText(context, currentMedia.id, text)
                                        chaptersText = text
                                    },
                                    onJumpToSec = { sec ->
                                        currentPlaybackSec = sec
                                        seekCommand = System.nanoTime() to sec
                                        seekMsCommand = System.nanoTime() to (sec * 1000L)
                                        showMoreOptionsMenu = false
                                    },
                                    onSaveAbClip = { label ->
                                        val a = safety.abLoopA ?: return@Batch6PlayerSection
                                        val b = safety.abLoopB ?: return@Batch6PlayerSection
                                        if (b <= a) return@Batch6PlayerSection
                                        Batch6PlayerManager.addAbClip(
                                            context = context,
                                            videoId = currentMedia.id,
                                            videoTitle = currentMedia.title,
                                            channel = currentMedia.channel,
                                            thumbnailUrl = currentMedia.thumbnailUrl,
                                            startSec = a,
                                            endSec = b,
                                            label = label
                                        )
                                        abClips = Batch6PlayerManager.loadAbClips(context, currentMedia.id)
                                    },
                                    onApplyAbClip = { clip ->
                                        onUpdateAbLoop(clip.startSec, clip.endSec)
                                        currentPlaybackSec = clip.startSec
                                        seekCommand = System.nanoTime() to clip.startSec
                                        seekMsCommand = System.nanoTime() to (clip.startSec * 1000L)
                                        showMoreOptionsMenu = false
                                    },
                                    onDeleteAbClip = { clipId ->
                                        Batch6PlayerManager.removeAbClip(context, clipId)
                                        abClips = Batch6PlayerManager.loadAbClips(context, currentMedia.id)
                                    }
                                )
                                Batch7AudioSection(
                                    settings = batch7Settings,
                                    isDirectMediaStream = currentMedia.source == MediaSource.DIRECT_STREAM && playbackMode == PlaybackMode.MP4,
                                    isMedia3Engine = isMedia3ForMenu,
                                    isLiked = isCurrentLiked,
                                    likedCount = likedTracksCount,
                                    customEqPresets = customEqPresets,
                                    lyricsNote = lyricsNote,
                                    channelName = currentMedia.channel,
                                    savedChannelSpeed = savedChannelSpeed,
                                    activeSpeed = effectivePlaybackSpeed,
                                    onUpdateSettings = { next -> updateBatch7Settings(next) },
                                    onPlayLocalMedia = { localItem ->
                                        showMoreOptionsMenu = false
                                        onPlayLocalMedia?.invoke(localItem)
                                    },
                                    onToggleLike = {
                                        val (liked, list) = Batch7AudioManager.toggleLikedTrack(context, currentMedia)
                                        isCurrentLiked = liked
                                        likedTracksCount = list.size
                                    },
                                    onShuffleLiked = {
                                        val list = Batch7AudioManager.loadLikedTracks(context)
                                        if (list.isNotEmpty()) {
                                            showMoreOptionsMenu = false
                                            onShuffleLikedMix?.invoke(list)
                                        }
                                    },
                                    onSaveEqPreset = { name ->
                                        customEqPresets = Batch7AudioManager.saveCustomEqPreset(
                                            context = context,
                                            preset = CustomEqPreset(
                                                id = "",
                                                name = name,
                                                manualBassStrength = batch2Settings.manualBassStrength,
                                                manualVocalBoostMb = batch2Settings.manualVocalBoostMb,
                                                loudnessNormalize = batch2Settings.loudnessNormalize,
                                                slowedReverb = batch2Settings.slowedReverb,
                                                rumbleCutEnabled = batch7Settings.rumbleCutEnabled,
                                                rumbleCutHz = batch7Settings.rumbleCutHz
                                            )
                                        )
                                    },
                                    onApplyEqPreset = { p ->
                                        updateBatch2Settings(
                                            batch2Settings.copy(
                                                manualBassStrength = p.manualBassStrength,
                                                manualVocalBoostMb = p.manualVocalBoostMb,
                                                loudnessNormalize = p.loudnessNormalize,
                                                slowedReverb = p.slowedReverb
                                            )
                                        )
                                        updateBatch7Settings(
                                            batch7Settings.copy(
                                                rumbleCutEnabled = p.rumbleCutEnabled,
                                                rumbleCutHz = p.rumbleCutHz
                                            )
                                        )
                                    },
                                    onDeleteEqPreset = { id ->
                                        customEqPresets = Batch7AudioManager.deleteCustomEqPreset(context, id)
                                    },
                                    onSaveLyricsNote = { text ->
                                        Batch7AudioManager.saveLyricsNote(context, currentMedia.id, text)
                                        lyricsNote = text
                                    },
                                    onSaveChannelSpeed = { spd ->
                                        Batch7AudioManager.saveSpeedForChannel(context, currentMedia.channel, spd)
                                        savedChannelSpeed = spd
                                    }
                                )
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

                if (showDrivingMode) {
                    Dialog(
                        onDismissRequest = { showDrivingMode = false },
                        properties = DialogProperties(
                            usePlatformDefaultWidth = false,
                            decorFitsSystemWindows = false
                        )
                    ) {
                        DrivingModeOverlay(
                            title = currentMedia.title,
                            isPlaying = if (playbackMode == PlaybackMode.MP3) backgroundPlayback.isPlaying else isVideoPlaying,
                            onPrevious = onPrevious,
                            onTogglePlayPause = {
                                if (playbackMode == PlaybackMode.MP3) {
                                    BackgroundAudioController.togglePlayPause(context)
                                } else if (currentMedia.source == MediaSource.YOUTUBE) {
                                    val nextPaused = isVideoPlaying
                                    webPauseCommand = System.nanoTime() to nextPaused
                                    isVideoPlaying = !nextPaused
                                } else {
                                    nativePlayPauseToggleTick += 1L
                                }
                            },
                            onNext = onNext,
                            onSeekForward15 = { triggerQuickSeek(15) },
                            onClose = { showDrivingMode = false }
                        )
                    }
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

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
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
                            }
                            item {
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
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onOpenLiveTranslate(autoDubState.language, currentMedia.title)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Mic,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(R.string.dub_live_translate_btn),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        iconColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("dub_panel_live_translate_chip")
                                )
                            }
                        }

                        if (!autoDubState.isSyncedCaptions) {
                            Text(
                                text = androidx.compose.ui.res.stringResource(R.string.dub_live_translate_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

                        val dubSpeedPresets = remember { listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 1.75f) }
                        val currentDubSpeed = autoDubState.voiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
                        val dubSpeedLabel = remember(currentDubSpeed) {
                            val formatted = String.format(java.util.Locale.US, "%.2fx", currentDubSpeed)
                            formatted.replace(Regex("0+x$"), "x").replace(".x", ".0x")
                        }
                        val dubSpeedSliderDesc = androidx.compose.ui.res.stringResource(R.string.cd_dub_voice_speed_slider)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = androidx.compose.ui.res.stringResource(R.string.dub_voice_speed_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = dubSpeedLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (abs(currentDubSpeed - 1.0f) >= 0.01f) {
                                    TextButton(
                                        onClick = { onSelectDubVoiceSpeed(1.0f) },
                                        modifier = Modifier.testTag("dub_voice_speed_reset")
                                    ) {
                                        Text(
                                            text = androidx.compose.ui.res.stringResource(R.string.dub_voice_speed_reset),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(dubSpeedPresets) { preset ->
                                    val presetLabel = remember(preset) {
                                        String.format(java.util.Locale.US, "%.2fx", preset)
                                            .replace(Regex("0+x$"), "x")
                                            .replace(".x", ".0x")
                                    }
                                    val presetTag = remember(preset) {
                                        "dub_speed_${(preset * 100).toInt()}"
                                    }
                                    FilterChip(
                                        selected = abs(currentDubSpeed - preset) < 0.02f,
                                        onClick = { onSelectDubVoiceSpeed(preset) },
                                        label = {
                                            Text(presetLabel, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onTertiary
                                        ),
                                        modifier = Modifier.testTag(presetTag)
                                    )
                                }
                            }
                            Slider(
                                value = currentDubSpeed,
                                onValueChange = { raw ->
                                    val stepped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.5f, 2.0f)
                                    onSelectDubVoiceSpeed(stepped)
                                },
                                valueRange = 0.5f..2.0f,
                                steps = 29,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dub_voice_speed_slider")
                                    .semantics {
                                        contentDescription = dubSpeedSliderDesc
                                    }
                            )
                            Text(
                                text = androidx.compose.ui.res.stringResource(R.string.dub_voice_speed_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

    val adaptiveProfile = remember(context, safeVideoId, reloadNonce) {
        resolveAdaptiveNetworkProfile(context)
    }
    val effectiveHdClarity = safety.hdClarity && (
        adaptiveProfile.tier == AdaptiveNetworkTier.FAST_WIFI ||
            adaptiveProfile.tier == AdaptiveNetworkTier.GOOD_4G
        )
    val embedHtml = remember(safeVideoId, reloadNonce, effectiveHdClarity) {
        buildAdShieldedYouTubeHtml(
            videoId = safeVideoId,
            hdClarity = effectiveHdClarity,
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
                setBackgroundColor(AndroidColor.TRANSPARENT)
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
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.setGeolocationEnabled(false)
                settings.setSupportMultipleWindows(false)
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
                        val uri = request?.url ?: return true
                        val scheme = uri.scheme?.lowercase().orEmpty()
                        if (scheme != "https") {
                            return true
                        }
                        val rawUrl = uri.toString().lowercase()
                        val host = uri.host?.lowercase().orEmpty()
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
                            if (safeVideoId.isNotEmpty() && isWatchFallbackMode.compareAndSet(false, true)) {
                                val tParam = if (startPositionSec > 0) "&t=${startPositionSec}s" else ""
                                runCatching {
                                    view?.loadUrl("https://m.youtube.com/watch?v=$safeVideoId&app=m$tParam")
                                }.onFailure {
                                    mainHandler.post { latestOnError(-1) }
                                }
                                return
                            }
                            runCatching {
                                view?.stopLoading()
                                view?.loadDataWithBaseURL(
                                    YOUTUBE_EMBED_REFERER_ORIGIN,
                                    "<html><body style='margin:0;background:#05050a;'></body></html>",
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
                            if (safeVideoId.isNotEmpty() && isWatchFallbackMode.compareAndSet(false, true)) {
                                val tParam = if (startPositionSec > 0) "&t=${startPositionSec}s" else ""
                                runCatching {
                                    view?.loadUrl("https://m.youtube.com/watch?v=$safeVideoId&app=m$tParam")
                                }.onFailure {
                                    mainHandler.post { latestOnError(status) }
                                }
                                return
                            }
                            runCatching {
                                view?.stopLoading()
                                view?.loadDataWithBaseURL(
                                    YOUTUBE_EMBED_REFERER_ORIGIN,
                                    "<html><body style='margin:0;background:#05050a;'></body></html>",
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
                            if (isWebViewDestroyed.get()) return
                            val safeSec = sec.coerceIn(0, 86400)
                            mainHandler.post { latestOnTimeUpdate(safeSec) }
                        }

                        @JavascriptInterface
                        fun onPlayStateChanged(playing: Boolean) {
                            if (isWebViewDestroyed.get()) return
                            mainHandler.post { latestOnPlayStateChanged(playing) }
                        }

                        @JavascriptInterface
                        fun onPlayerEnded() {
                            if (isWebViewDestroyed.get()) return
                            mainHandler.post { latestOnEnded() }
                        }

                        @JavascriptInterface
                        fun onEmbedRestricted(code: Int) {
                            mainHandler.post {
                                if (isWebViewDestroyed.get()) return@post
                                val wv = webViewHolder.value
                                // Stage C: Automatic Clean Mobile Watch Fallback (bypasses owner embed Error 101/150/152/153 with zero login!)
                                if (wv != null && Regex("^[a-zA-Z0-9_-]{11}$").matches(safeVideoId) && isWatchFallbackMode.compareAndSet(false, true)) {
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
          var isDisposed = false, hasPlayed = false, loginBlockedTicks = 0, unmuteAttempts = 0;

          function injectShieldStyle() {
            if (document.getElementById('tricka4if-watch-shield')) return;
            var style = document.createElement('style');
            style.id = 'tricka4if-watch-shield';
            style.textContent = [
              'html, body { background: #05050a !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; width: 100% !important; height: 100% !important; }',
              'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-pivot-bar-renderer, ytm-watch-below-the-player, ytm-single-column-watch-next-results-renderer, ytm-item-section-renderer, ytm-engagement-panel-section-list-renderer, ytm-mealbar-promo-renderer, tp-yt-paper-dialog, .ytm-autonav-bar, .open-in-app-banner, .ytp-pause-overlay, .ytp-endscreen-content, .ytp-ce-element, .ytp-watermark, .ytp-youtube-button, .ytp-chrome-top, .ytm-upsell-dialog-renderer { display: none !important; opacity: 0 !important; pointer-events: none !important; }',
              '#player-container-id, #movie_player, .html5-video-player { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; max-height: 100vh !important; z-index: 2147483647 !important; background: #05050a !important; margin: 0 !important; padding: 0 !important; }',
              'video.html5-main-video, #movie_player video { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; object-fit: $initialFitMode !important; background: transparent !important; }'
            ].join('\n');
            (document.head || document.documentElement).appendChild(style);
          }

          function tryUnmuteUi(v) {
            if (targetVol <= 0) return;
            try {
              var unmuteBtns = document.querySelectorAll('.ytp-unmute, .ytp-unmute-inner, .ytm-mute-button, button[aria-label*="Unmute" i], button[aria-label*="unmute" i]');
              for (var ui = 0; ui < unmuteBtns.length; ui++) { unmuteBtns[ui].click(); }
              if (v) {
                v.muted = false;
                v.volume = Math.max(0, Math.min(1, targetVol / 100));
              }
            } catch (e) { void e; }
          }

          document.addEventListener('touchstart', function() { tryUnmuteUi(findVideo()); }, { passive: true, capture: true });
          document.addEventListener('click', function() { tryUnmuteUi(findVideo()); }, { passive: true, capture: true });

          function findVideo() {
            return document.querySelector('#movie_player video') || document.querySelector('video.html5-main-video') || document.querySelector('video');
          }

          function applyFitModeToVideo(v) {
            if (!v) return;
            try {
              v.style.setProperty('object-fit', fitCover ? 'cover' : 'contain', 'important');
              v.style.setProperty('width', '100vw', 'important');
              v.style.setProperty('height', '100vh', 'important');
            } catch (e) { void e; }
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
            } catch (e) { void e; }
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
            } catch (e) { void e; }
          }

          window.__setPlaybackParams = function(speed, a, b) {
            targetSpeed = speed; loopA = a; loopB = b;
            var v = findVideo();
            if (v) { try { v.playbackRate = speed; } catch (e) { void e; } }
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
            if (v) { try { v.currentTime = sec; } catch (e) { void e; } }
          };
          window.__setPaused = function(paused) {
            var v = findVideo();
            if (v) { try { if (paused) v.pause(); else v.play(); } catch (e) { void e; } }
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
              applyFitModeToVideo(v);
              applyAudioAndSpeed(v, false);
              emitVideoDimensions(v);
              if (targetVol > 0) {
                tryUnmuteUi(v);
              }
              if (!didInitialSeek && initialStartSec > 1 && isFinite(v.duration) && initialStartSec < v.duration - 1) {
                didInitialSeek = true;
                try { v.currentTime = initialStartSec; } catch (e) { void e; }
              }
              if (v.readyState >= 2 && v.videoWidth > 0) {
                hasPlayed = true;
                if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayStateChanged) {
                  window.VenomAndroidBridge.onPlayStateChanged(true);
                }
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
          }, 18000);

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
                      v.play().catch(function(_e) { void _e; });
                    });
                  }
                } catch (e) { void e; }
              }
              if (!v.paused && !isAd && isFinite(v.currentTime)) {
                if (!hasPlayed && v.readyState >= 2 && (v.videoWidth > 0 || v.currentTime > 0.05)) {
                  hasPlayed = true;
                  if (window.VenomAndroidBridge && window.VenomAndroidBridge.onPlayStateChanged) {
                    window.VenomAndroidBridge.onPlayStateChanged(true);
                  }
                }
                if (targetVol > 0 && (v.muted || document.querySelector('.ytp-unmute')) && unmuteAttempts < 8) {
                  unmuteAttempts++;
                  tryUnmuteUi(v);
                }
                if (window.VenomAndroidBridge && window.VenomAndroidBridge.onTimeUpdate) {
                  window.VenomAndroidBridge.onTimeUpdate(Math.floor(v.currentTime));
                }
                if (loopA >= 0 && loopB > loopA && v.currentTime >= loopB) {
                  try { v.currentTime = loopA; } catch (e) { void e; }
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
            try { var v = findVideo(); if (v) v.pause(); } catch (e) { void e; }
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
    val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(11)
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
          <link rel="preconnect" href="https://www.youtube.com" crossorigin/>
          <link rel="preconnect" href="https://www.youtube-nocookie.com" crossorigin/>
          <link rel="preconnect" href="https://m.youtube.com" crossorigin/>
          <link rel="preconnect" href="https://i.ytimg.com" crossorigin/>
          <link rel="preconnect" href="https://s.ytimg.com" crossorigin/>
          <link rel="preconnect" href="https://manifest.googlevideo.com" crossorigin/>
          <link rel="dns-prefetch" href="https://www.youtube.com"/>
          <link rel="dns-prefetch" href="https://www.youtube-nocookie.com"/>
          <link rel="dns-prefetch" href="https://m.youtube.com"/>
          <link rel="dns-prefetch" href="https://i.ytimg.com"/>
          <link rel="dns-prefetch" href="https://s.ytimg.com"/>
          <link rel="dns-prefetch" href="https://manifest.googlevideo.com"/>
          <style>
            * { box-sizing: border-box; }
            html, body, #tricka4if-yt-iframe-host {
              margin: 0; padding: 0; width: 100%; height: 100%;
              background: #05050a url('https://i.ytimg.com/vi/$safeId/hqdefault.jpg') center/cover no-repeat;
              overflow: hidden;
              position: relative;
            }
            #yt-embed-frame, #tricka4if-yt-iframe-host iframe {
              position: absolute;
              inset: 0;
              width: 100% !important;
              height: 100% !important;
              border: 0;
              display: block;
              background: transparent;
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
            armStallWatchdog(9500);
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
              } catch (e) { void e; }
            };
            window.addEventListener('resize', function() {
              try {
                if (ytPlayer && typeof ytPlayer.setSize === 'function') {
                  ytPlayer.setSize(window.innerWidth || 640, window.innerHeight || 360);
                }
              } catch (e) { void e; }
            });
            window.__setPlaybackParams = function(speed, a, b) {
              targetSpeed = speed; loopA = a; loopB = b;
              try { if (ytPlayer && ytPlayer.setPlaybackRate) ytPlayer.setPlaybackRate(speed); } catch (e) { void e; }
            };
            window.__setHdClarity = function(hd) {
              preferHd = !!hd;
              if (preferHd && ytPlayer) {
                try {
                  if (ytPlayer.setPlaybackQualityRange) ytPlayer.setPlaybackQualityRange('hd720', 'hd1080');
                  if (ytPlayer.setPlaybackQuality) ytPlayer.setPlaybackQuality('hd1080');
                } catch (e) { void e; }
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
              } catch (e) { void e; }
            };
            window.__seekTo = function(sec) {
              try { if (ytPlayer && ytPlayer.seekTo) ytPlayer.seekTo(sec, true); } catch (e) { void e; }
            };
            window.__setPaused = function(paused) {
              try {
                if (ytPlayer) {
                  if (paused && ytPlayer.pauseVideo) ytPlayer.pauseVideo();
                  else if (!paused && ytPlayer.playVideo) ytPlayer.playVideo();
                }
              } catch (e) { void e; }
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
                        if (typeof e.target.unMute === 'function') {
                          e.target.unMute();
                        }
                        if (typeof e.target.setVolume === 'function') {
                          e.target.setVolume(100);
                        }
                        e.target.playVideo();
                      } catch (err) { void err; }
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
                          } catch (err) { void err; }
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
                        armStallWatchdog(4500);
                        try {
                          if (ytPlayer && ytPlayer.destroy) ytPlayer.destroy();
                        } catch (err) { void err; }
                        var hostDiv = document.getElementById('tricka4if-yt-iframe-host');
                        if (hostDiv) {
                          var fallbackFrame = document.createElement('iframe');
                          fallbackFrame.id = 'yt-embed-frame';
                          fallbackFrame.setAttribute('src', 'https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&playsinline=1&enablejsapi=1&rel=0&modestbranding=1&iv_load_policy=3$startParam&origin=$encodedOrigin&widget_referrer=$encodedOrigin');
                          fallbackFrame.setAttribute('allow', 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen; web-share');
                          fallbackFrame.setAttribute('allowfullscreen', '');
                          fallbackFrame.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                          hostDiv.textContent = '';
                          hostDiv.appendChild(fallbackFrame);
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
              } catch (e) { void e; }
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
    seekMsCommand: Pair<Long, Long>? = null,
    aspectMode: Batch1AspectMode = Batch1AspectMode.FIT,
    videoBrightness: Float = 1f,
    videoContrast: Float = 1f,
    videoSaturation: Float = 1f,
    batch2Settings: Batch2AudioSettings = Batch2AudioSettings(),
    storyboardPreviewEnabled: Boolean = true,
    chapters: List<VideoChapter> = emptyList(),
    hideHud: Boolean = false,
    isStreamLoading: Boolean = false,
    streamStateFeedback: String = "",
    externalPlayPauseToggleTick: Long = 0L,
    onToggleVideoFillCrop: () -> Unit = {},
    onSurfaceHostViewChanged: (View?) -> Unit = {},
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
    val latestOnSurfaceHostViewChanged by rememberUpdatedState(onSurfaceHostViewChanged)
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
    var hasRenderedFirstFrame by remember(media.id, dataSource) { mutableStateOf(false) }
    var isPlaying by remember(media.id, dataSource) { mutableStateOf(false) }
    var desiredPlayWhenReady by remember(media.id, dataSource) { mutableStateOf(true) }
    var isBuffering by remember(media.id, dataSource) { mutableStateOf(false) }

    LaunchedEffect(media.id, dataSource, isPlaying, hasRenderedFirstFrame) {
        if (isPlaying && !hasRenderedFirstFrame && !isAudioOnly) {
            delay(1500L)
            hasRenderedFirstFrame = true
        }
    }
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

    LaunchedEffect(player, audioVolumePercent, batch2Settings.stereoBalance, batch2Settings.smoothFade, isPrepared) {
        val baseVol = (audioVolumePercent / 100f).coerceIn(0f, 1f)
        val (leftTarget, rightTarget) = Batch2AudioStore.computeChannelGains(baseVol, batch2Settings.stereoBalance)
        if (batch2Settings.smoothFade && isPrepared && baseVol > 0.05f) {
            val steps = 10
            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                runCatching { player?.setVolume(leftTarget * frac, rightTarget * frac) }
                delay(50L)
            }
        } else {
            runCatching { player?.setVolume(leftTarget, rightTarget) }
        }
    }

    // Real Batch 2 hardware audio effects on Native MediaPlayer session
    DisposableEffect(
        player,
        isPrepared,
        batch2Settings.loudnessNormalize,
        batch2Settings.slowedReverb,
        batch2Settings.manualBassStrength,
        batch2Settings.manualVocalBoostMb
    ) {
        val mp = player
        var dp: DynamicsProcessing? = null
        var bass: BassBoost? = null
        var reverb: PresetReverb? = null
        var vocalEq: Equalizer? = null
        if (mp != null && isPrepared) {
            val sid = runCatching { mp.audioSessionId }.getOrDefault(0)
            if (sid > 0) {
                if (batch2Settings.loudnessNormalize && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching {
                        val cfg = DynamicsProcessing.Config.Builder(
                            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                            2, false, 0, true, 1, false, 0, true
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
                }
                if (batch2Settings.manualBassStrength > 0) {
                    runCatching {
                        bass = BassBoost(0, sid).apply {
                            setStrength(batch2Settings.manualBassStrength.coerceIn(0, 1000).toShort())
                            enabled = true
                        }
                    }
                }
                if (batch2Settings.slowedReverb) {
                    runCatching {
                        reverb = PresetReverb(0, sid).apply {
                            preset = PresetReverb.PRESET_LARGEHALL
                            enabled = true
                        }
                    }
                }
                if (batch2Settings.manualVocalBoostMb != 0) {
                    runCatching {
                        vocalEq = Equalizer(0, sid).apply {
                            val minMb = bandLevelRange[0].toInt()
                            val maxMb = bandLevelRange[1].toInt()
                            for (b in 0 until numberOfBands.toInt()) {
                                val freqHz = getCenterFreq(b.toShort()) / 1000
                                if (freqHz in 1000..3600) {
                                    setBandLevel(
                                        b.toShort(),
                                        batch2Settings.manualVocalBoostMb.coerceIn(minMb, maxMb).toShort()
                                    )
                                }
                            }
                            enabled = true
                        }
                    }
                }
            }
        }
        onDispose {
            runCatching { dp?.release() }
            runCatching { bass?.release() }
            runCatching { reverb?.release() }
            runCatching { vocalEq?.release() }
        }
    }

    LaunchedEffect(seekCommand) {
        val target = seekCommand?.second ?: return@LaunchedEffect
        val mp = player ?: return@LaunchedEffect
        if (isPrepared) {
            performAccurateSeek(mp, target * 1000)
        }
    }

    LaunchedEffect(seekMsCommand) {
        val targetMs = seekMsCommand?.second ?: return@LaunchedEffect
        val mp = player ?: return@LaunchedEffect
        if (isPrepared) {
            performAccurateSeek(mp, targetMs.toInt().coerceAtLeast(0))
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
        safety.playbackSpeed,
        batch2Settings.slowedReverb
    ) {
        val mp = player ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        applyNativeDsp(equalizer, enhancer, noiseSuppressor, safety)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && isPlaying) {
            runCatching {
                val targetSpeed = (if (batch2Settings.slowedReverb) 0.85f else safety.playbackSpeed).coerceIn(0.5f, 2.0f)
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
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        isBuffering = false
                        true
                    }
                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                        isBuffering = false
                        hasRenderedFirstFrame = true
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
                val effW = if (aspectMode == Batch1AspectMode.RATIO_16_9) 16 else videoWidthPx
                val effH = if (aspectMode == Batch1AspectMode.RATIO_16_9) 9 else videoHeightPx
                val effFill = safety.videoFillCrop ||
                    aspectMode == Batch1AspectMode.FILL ||
                    aspectMode == Batch1AspectMode.ZOOM
                val transform = com.example.util.PlayerLayoutUtils.computeTextureViewportScale(
                    containerWidth = maxWidth.value,
                    containerHeight = maxHeight.value,
                    videoWidth = effW,
                    videoHeight = effH,
                    fillCrop = effFill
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
                        latestOnSurfaceHostViewChanged(tv)
                        Batch1PlayerStore.applyColorFilterToView(
                            view = tv,
                            brightness = videoBrightness,
                            contrast = videoContrast,
                            saturation = videoSaturation
                        )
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
                            latestOnSurfaceHostViewChanged(null)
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
            if (!isPrepared || (!isAudioOnly && !hasRenderedFirstFrame) || isBuffering) {
                if ((!isPrepared || (!isAudioOnly && !hasRenderedFirstFrame)) && media.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = media.thumbnailUrl,
                        contentDescription = media.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.72f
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

                // #54 Storyboard Frame Preview & #58 Chapter Tooltip while scrubbing
                if (isUserScrubbing && durationMs > 0 && (storyboardPreviewEnabled || chapters.isNotEmpty())) {
                    val scrubSec = ((sliderProgress * durationMs).toLong() / 1000L).toInt().coerceAtLeast(0)
                    val bucketSec = (scrubSec / 5) * 5
                    var scrubBitmap by remember(dataSource, bucketSec) {
                        mutableStateOf<android.graphics.Bitmap?>(null)
                    }
                    LaunchedEffect(storyboardPreviewEnabled, dataSource, bucketSec) {
                        if (storyboardPreviewEnabled) {
                            scrubBitmap = Batch6PlayerManager.grabStoryboardFrame(
                                context = context,
                                streamUrl = dataSource,
                                positionMs = bucketSec * 1000L
                            )
                        }
                    }
                    val activeChIdx = VideoChaptersParser.activeChapterIndex(chapters, scrubSec)
                    val activeCh = chapters.getOrNull(activeChIdx)
                    Surface(
                        color = Color(0xEB0B0F18),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 58.dp)
                            .border(1.dp, Color(0xFF2B324A), RoundedCornerShape(10.dp))
                            .testTag("b6_native_scrub_tooltip")
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (storyboardPreviewEnabled) {
                                val bmp = scrubBitmap
                                if (bmp != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Scrub frame preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(136.dp)
                                            .height(76.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                } else if (media.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = media.thumbnailUrl,
                                        contentDescription = "Scrub thumbnail fallback",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(136.dp)
                                            .height(76.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                }
                            }
                            Text(
                                text = VideoChapter.formatTimestamp(scrubSec) +
                                    if (storyboardPreviewEnabled && scrubBitmap == null) " • Thumb" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (activeCh != null) {
                                Text(
                                    text = activeCh.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
