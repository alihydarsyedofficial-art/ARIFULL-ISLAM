package com.example

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppUpdateService
import com.example.firebase.ActivationAccessState
import com.example.firebase.ActivationRepository
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AppControllerConfig
import com.example.firebase.ClientBanStatus
import com.example.firebase.configureAppCheck
import com.example.model.AppLanguage
import com.example.model.AppUpdateState
import com.example.model.BackgroundPlaybackState
import com.example.model.CountryFilter
import com.example.model.DurationFilter
import com.example.model.MainTab
import com.example.model.MediaItem
import com.example.model.PlaybackMode
import com.example.model.SearchSortOption
import com.example.model.ThemeMode
import com.example.firebase.toLiveTranslateLanguage
import com.example.security.AntiTamperGuard
import com.example.util.AppStrings
import com.example.ui.components.ActivationGateScreen
import com.example.ui.components.ActiveDownloadMiniBar
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AppBrandLogoBadge
import com.example.ui.components.CommunityFakeReportDialog
import com.example.ui.components.CountryRegionFilterDropdown
import com.example.ui.components.FullScreenAiBotModal
import com.example.ui.components.HiddenAdminControllerDialog
import com.example.ui.components.LiveTranslationDialog
import com.example.ui.components.OfflineLibraryPane
import com.example.ui.components.PlayerStage
import com.example.ui.components.SlideDrawerContent
import com.example.ui.components.UpNextQueuePane
import com.example.ui.components.VideoFeedGrid
import com.example.ui.components.Batch3HomeToolsBar
import com.example.ui.components.Batch4HomeControls
import com.example.ui.components.Batch5PrivacySection
import com.example.ui.components.Batch8DiscoverySection
import com.example.ui.components.Batch9OfflineIntegrityBar
import com.example.ui.components.Batch9PinnedChannelsBar
import com.example.ui.components.Batch9QueueAndHistoryTools
import com.example.ui.components.Batch10SystemSection
import com.example.ui.components.ChannelQuickPreviewSheet
import com.example.ui.theme.EyeWarmthTint
import com.example.ui.theme.TrickA4ifTubeTheme
import com.example.util.Batch3FeedSettings
import com.example.util.Batch3StudioStore
import com.example.util.Batch4Manager
import com.example.util.Batch4Settings
import com.example.util.Batch5PrivacyManager
import com.example.util.Batch5PrivacySettings
import com.example.util.Batch8DiscoveryManager
import com.example.util.Batch8DiscoverySettings
import com.example.util.Batch9LibraryManager
import com.example.util.Batch9LibrarySettings
import com.example.util.Batch10SystemManager
import com.example.util.Batch10SystemSettings
import com.example.util.SystemProfileId
import com.example.util.MoodPreset
import com.example.util.ProfileSnapshot
import com.example.util.WorkerLatencySample
import com.example.util.WatchedDisplayMode
import com.example.util.HomeSectionId
import com.example.util.ZoneCatalog
import android.view.MotionEvent
import androidx.compose.runtime.mutableLongStateOf
import com.example.widget.TubeQuickWidgetProvider
import com.example.viewmodel.CloudAiViewModel
import com.example.viewmodel.TubeViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_PIP_TOGGLE_PLAY = "com.example.action.PIP_TOGGLE_PLAY"
        private const val ACTION_PIP_NEXT = "com.example.action.PIP_NEXT"
    }

    private val isInPipModeState = mutableStateOf(false)
    private val pipPlayPauseToggleTickState = mutableStateOf(0L)
    private val pendingSharedVideoIdState = mutableStateOf<String?>(null)
    private val pendingWidgetTabState = mutableStateOf<String?>(null)
    private var activeTubeViewModel: TubeViewModel? = null
    private var receiversRegistered = false
    private var lastPipPlayingState: Boolean? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                // Smoothly hand off active MP4/PiP video to MP3 BackgroundAudioService when screen turns off
                // so only ONE audio engine plays (zero dual audio) with full lock-screen controls.
                activeTubeViewModel?.handoffCurrentVideoToMp3ForScreenOff()
            }
        }
    }

    private val pipControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_TOGGLE_PLAY -> {
                    pipPlayPauseToggleTickState.value += 1L
                }
                ACTION_PIP_NEXT -> {
                    activeTubeViewModel?.playNext()
                }
            }
        }
    }

    private val lastUserInteractionMsState = mutableLongStateOf(System.currentTimeMillis())

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null) {
            lastUserInteractionMsState.longValue = System.currentTimeMillis()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 0: Initialize dynamic endpoint resolver + Anti-Tamper Runtime Shield (non-blocking)
        runCatching { com.example.config.EndpointsConfig.init(this) }
        runCatching { AntiTamperGuard.enforceIntegrity(this) }
        val integrityBase = BuildConfig.CLOUDFLARE_WORKER_URL.trim()
            .ifBlank { runCatching { com.example.config.EndpointsConfig.getActiveWorkerUrl(this) }.getOrDefault("") }
        if (integrityBase.isNotBlank()) {
            runCatching { AntiTamperGuard.verifyIntegrityWithBackendAsync(this, integrityBase) }
        }

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations
        runCatching { configureAppCheck(this, intent) }
        runCatching { consumeExternalIntent(intent) }

        registerLifecycleReceivers()

        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            )
        }
        setContent {
            val tubeViewModel: TubeViewModel = viewModel()
            val cloudAiViewModel: CloudAiViewModel = viewModel()
            activeTubeViewModel = tubeViewModel
            val safety by tubeViewModel.safetySettings.collectAsStateWithLifecycle()
            var batch10SettingsState by remember {
                mutableStateOf(Batch10SystemManager.loadSettings(this@MainActivity))
            }
            val b10AccentColor = remember(batch10SettingsState.accentColorHex) {
                if (batch10SettingsState.accentColorHex.isNotEmpty()) {
                    runCatching {
                        androidx.compose.ui.graphics.Color(
                            android.graphics.Color.parseColor(batch10SettingsState.accentColorHex)
                        )
                    }.getOrNull()
                } else {
                    null
                }
            }

            LaunchedEffect(safety.sleepGuard) {
                if (safety.sleepGuard) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            TrickA4ifTubeTheme(
                themeMode = safety.themeMode,
                accentColorOverride = b10AccentColor,
                highContrastMode = batch10SettingsState.highContrastMode,
                fontScaleMultiplier = batch10SettingsState.fontScale
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (safety.appLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    TrickA4ifTubeApp(
                        viewModel = tubeViewModel,
                        cloudAiViewModel = cloudAiViewModel,
                        isInPipMode = isInPipModeState.value,
                        pipPlayPauseToggleTick = pipPlayPauseToggleTickState.value,
                        pendingSharedVideoId = pendingSharedVideoIdState.value,
                        onConsumeSharedVideoId = { pendingSharedVideoIdState.value = null },
                        pendingWidgetTab = pendingWidgetTabState.value,
                        onConsumeWidgetTab = { pendingWidgetTabState.value = null },
                        onSyncPipPlayingState = { playing -> syncPipActions(playing) },
                        onEnterSystemPip = { launchSystemPip() },
                        batch10Settings = batch10SettingsState,
                        onUpdateBatch10Settings = { next ->
                            batch10SettingsState = next
                            Batch10SystemManager.saveSettings(this@MainActivity, next)
                        },
                        lastUserInteractionMs = lastUserInteractionMsState.longValue,
                        onMarkUserInteraction = { lastUserInteractionMsState.longValue = System.currentTimeMillis() }
                    )
                }
            }
        }
    }

    private fun registerLifecycleReceivers() {
        if (receiversRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            val pipFilter = IntentFilter().apply {
                addAction(ACTION_PIP_TOGGLE_PLAY)
                addAction(ACTION_PIP_NEXT)
            }
            ContextCompat.registerReceiver(
                this,
                pipControlReceiver,
                pipFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiversRegistered = true
        }
    }

    private fun consumeExternalIntent(incoming: Intent?) {
        Batch5PrivacyManager.extractSharedYouTubeId(incoming)?.let { id ->
            pendingSharedVideoIdState.value = id
        }
        incoming?.getStringExtra(TubeQuickWidgetProvider.EXTRA_WIDGET_TAB)?.let { tab ->
            pendingWidgetTabState.value = tab
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeExternalIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        runCatching { AntiTamperGuard.enforceIntegrity(this) }
    }

    override fun onDestroy() {
        if (receiversRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            runCatching { unregisterReceiver(pipControlReceiver) }
            receiversRegistered = false
        }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInPipModeState.value) {
            val vm = activeTubeViewModel ?: return
            val ui = vm.uiState.value
            // Auto-enter PiP on Home press when actively playing expanded media in either MP4 or MP3 mode.
            if (ui.currentMedia != null && !ui.isMiniPlayer && vm.isCurrentlyPlayingAnyEngine()) {
                launchSystemPip()
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
        lastPipPlayingState = null
        if (isInPictureInPictureMode) {
            syncPipActions(activeTubeViewModel?.isCurrentlyPlayingAnyEngine() == true)
        }
    }

    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            flags
        )
        val nextIntent = PendingIntent.getBroadcast(
            this,
            102,
            Intent(ACTION_PIP_NEXT).setPackage(packageName),
            flags
        )
        val playPauseAction = RemoteAction(
            AndroidIcon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) "Pause" else "Play",
            if (isPlaying) "Pause playback" else "Resume playback",
            toggleIntent
        )
        val nextAction = RemoteAction(
            AndroidIcon.createWithResource(this, android.R.drawable.ic_media_next),
            "Next",
            "Play next track",
            nextIntent
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(playPauseAction, nextAction))
            .build()
    }

    private fun syncPipActions(isPlaying: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPipModeState.value) {
            if (lastPipPlayingState == isPlaying) return
            lastPipPlayingState = isPlaying
            runCatching {
                buildPipParams(isPlaying)?.let { setPictureInPictureParams(it) }
            }
        }
    }

    private fun launchSystemPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val isPlaying = activeTubeViewModel?.isCurrentlyPlayingAnyEngine() ?: true
                buildPipParams(isPlaying)?.let { enterPictureInPictureMode(it) }
            }
        }
    }
}

@Composable
private fun TrickA4ifTubeApp(
    viewModel: TubeViewModel,
    cloudAiViewModel: CloudAiViewModel,
    isInPipMode: Boolean,
    pipPlayPauseToggleTick: Long,
    pendingSharedVideoId: String? = null,
    onConsumeSharedVideoId: () -> Unit = {},
    pendingWidgetTab: String? = null,
    onConsumeWidgetTab: () -> Unit = {},
    onSyncPipPlayingState: (Boolean) -> Unit,
    onEnterSystemPip: () -> Unit,
    batch10Settings: Batch10SystemSettings,
    onUpdateBatch10Settings: (Batch10SystemSettings) -> Unit,
    lastUserInteractionMs: Long,
    onMarkUserInteraction: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val safety by viewModel.safetySettings.collectAsStateWithLifecycle()
    val shieldBlockedStats by viewModel.shieldBlockedStats.collectAsStateWithLifecycle()
    val activeShieldBlock by viewModel.activeShieldBlock.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val customTopicLock by viewModel.customTopicLock.collectAsStateWithLifecycle()
    val offlineMedia by viewModel.offlineMedia.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val backgroundPlayback by viewModel.backgroundPlayback.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val userAiMemory by viewModel.userAiMemory.collectAsStateWithLifecycle()
    val isFullScreenAiOpen by viewModel.isFullScreenAiOpen.collectAsStateWithLifecycle()
    val aiPrefillDraft by viewModel.aiPrefillDraft.collectAsStateWithLifecycle()
    val dailyAiChatLimit by viewModel.dailyAiChatLimit.collectAsStateWithLifecycle()
    val dailyAiUsedCount by viewModel.dailyAiUsedCount.collectAsStateWithLifecycle()
    val thermalGuard by viewModel.thermalGuard.collectAsStateWithLifecycle()
    val adminLiveDebugReport by viewModel.adminLiveDebugReport.collectAsStateWithLifecycle()
    val isAdminDebugRunning by viewModel.isAdminDebugRunning.collectAsStateWithLifecycle()
    val cloudflareRelayState by viewModel.cloudflareRelayState.collectAsStateWithLifecycle()
    val studioState by cloudAiViewModel.studioState.collectAsStateWithLifecycle()
    val cloudChatState by cloudAiViewModel.chatMessagesState.collectAsStateWithLifecycle()
    val cloudCreationsState by cloudAiViewModel.creationsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var batch3FeedSettings by remember {
        mutableStateOf(Batch3StudioStore.loadFeedSettings(context))
    }
    var batch4Settings by remember {
        mutableStateOf(Batch4Manager.loadSettings(context))
    }
    fun updateBatch4Settings(next: Batch4Settings) {
        val prevLimit = batch4Settings.maxConcurrentDownloads
        batch4Settings = next
        Batch4Manager.saveSettings(context, next)
        if (next.maxConcurrentDownloads != prevLimit) {
            viewModel.refreshDownloadQueueConcurrency()
        }
    }
    var batch8Settings by remember {
        mutableStateOf(Batch8DiscoveryManager.loadSettings(context))
    }
    var channelPreviewTarget by remember { mutableStateOf<String?>(null) }
    var showLiveTranslate by remember { mutableStateOf(false) }
    fun updateBatch8Settings(next: Batch8DiscoverySettings) {
        batch8Settings = next
        Batch8DiscoveryManager.saveSettings(context, next)
    }
    var batch9Settings by remember {
        mutableStateOf(Batch9LibraryManager.loadSettings(context))
    }
    LaunchedEffect(uiState.upNextQueue) {
        batch9Settings = Batch9LibraryManager.syncQueueTimestamps(context, batch9Settings, uiState.upNextQueue)
    }
    var batch5Settings by remember {
        mutableStateOf(Batch5PrivacyManager.loadSettings(context))
    }
    var biometricUnlocked by remember {
        mutableStateOf(!Batch5PrivacyManager.loadSettings(context).biometricLockEnabled)
    }
    var biometricError by remember { mutableStateOf<String?>(null) }
    var b10Locked by remember { mutableStateOf(false) }
    var b10UnlockPinInput by remember { mutableStateOf("") }
    var b10UnlockError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(batch10Settings.autoLockMinutes, batch10Settings.pinHashHex) {
        if (batch10Settings.autoLockMinutes <= 0 || !Batch10SystemManager.hasPinConfigured(batch10Settings)) {
            b10Locked = false
            return@LaunchedEffect
        }
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            val idleMs = System.currentTimeMillis() - lastUserInteractionMs
            if (idleMs >= batch10Settings.autoLockMinutes * 60_000L) {
                b10Locked = true
            }
        }
    }
    var todayScreenTimeSec by remember {
        mutableStateOf(Batch5PrivacyManager.loadTodayScreenTimeSec(context))
    }
    var sessionElapsedSec by remember { mutableStateOf(0) }
    var breakDialogMessage by remember { mutableStateOf<String?>(null) }
    var nextBreakThresholdSec by remember { mutableStateOf(0) }
    var nextDailyThresholdSec by remember { mutableStateOf(0) }
    fun updateBatch5Settings(next: Batch5PrivacySettings) {
        batch5Settings = next
        Batch5PrivacyManager.saveSettings(context, next)
        Batch5PrivacyManager.applyFlagSecure(context as? Activity, next.flagSecureEnabled)
        if (!next.biometricLockEnabled) biometricUnlocked = true
        nextBreakThresholdSec = if (next.breakReminderMinutes > 0) sessionElapsedSec + next.breakReminderMinutes * 60 else 0
        nextDailyThresholdSec = if (next.dailyLimitMinutes > 0) maxOf(todayScreenTimeSec, next.dailyLimitMinutes * 60) else 0
    }
    LaunchedEffect(batch5Settings.flagSecureEnabled) {
        Batch5PrivacyManager.applyFlagSecure(context as? Activity, batch5Settings.flagSecureEnabled)
    }
    LaunchedEffect(Unit) {
        nextBreakThresholdSec = if (batch5Settings.breakReminderMinutes > 0) batch5Settings.breakReminderMinutes * 60 else 0
        nextDailyThresholdSec = if (batch5Settings.dailyLimitMinutes > 0) batch5Settings.dailyLimitMinutes * 60 else 0
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            sessionElapsedSec += 15
            todayScreenTimeSec = Batch5PrivacyManager.addTodayScreenTimeSec(context, 15)
            if (batch5Settings.dailyLimitMinutes > 0 && nextDailyThresholdSec > 0 && todayScreenTimeSec >= nextDailyThresholdSec) {
                breakDialogMessage = "Daily screen-time limit (${batch5Settings.dailyLimitMinutes}m) reached. Take a rest or continue for 10 more minutes."
                nextDailyThresholdSec = 0
            } else if (batch5Settings.breakReminderMinutes > 0 && nextBreakThresholdSec > 0 && sessionElapsedSec >= nextBreakThresholdSec) {
                breakDialogMessage = "You have been watching for ${batch5Settings.breakReminderMinutes} minutes. Consider resting your eyes briefly."
                nextBreakThresholdSec = 0
            }
        }
    }
    LaunchedEffect(pendingSharedVideoId) {
        val vid = pendingSharedVideoId ?: return@LaunchedEffect
        viewModel.playMedia(
            MediaItem(
                id = vid,
                title = "Shared YouTube Video",
                channel = "YouTube",
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                source = com.example.model.MediaSource.YOUTUBE
            ),
            PlaybackMode.MP4
        )
        onConsumeSharedVideoId()
    }
    LaunchedEffect(pendingWidgetTab) {
        val tabName = pendingWidgetTab ?: return@LaunchedEffect
        runCatching { MainTab.valueOf(tabName) }.getOrNull()?.let { target ->
            viewModel.selectTab(target)
        }
        onConsumeWidgetTab()
    }
    var activeSmartCategoryId by remember { mutableStateOf<String?>(null) }
    var continueWatchingList by remember {
        mutableStateOf(Batch3StudioStore.loadContinueWatching(context))
    }
    LaunchedEffect(uiState.currentMedia?.id, uiState.activeTab) {
        if (uiState.activeTab == MainTab.EXPLORE) {
            continueWatchingList = Batch3StudioStore.loadContinueWatching(context)
        }
    }

    // Sync per-user AI self-training profile seamlessly if the user signs in or switches account
    DisposableEffect(viewModel) {
        val auth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance() }.getOrNull()
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebaseAuth ->
            val userKey = firebaseAuth.currentUser?.uid
                ?: firebaseAuth.currentUser?.email
                ?: ""
            if (userKey.isNotBlank()) {
                viewModel.syncAiMemoryUser(userKey)
            }
        }
        runCatching { auth?.addAuthStateListener(listener) }
        onDispose {
            runCatching { auth?.removeAuthStateListener(listener) }
        }
    }
    var showHiddenAdminController by remember { mutableStateOf(false) }
    var announcementDismissed by remember { mutableStateOf(false) }
    val adminControllerRepo = remember(context) { AdminControllerRepository(context.applicationContext) }
    var controllerConfig by remember { mutableStateOf(AppControllerConfig()) }
    var isAdminSessionUnlocked by remember {
        mutableStateOf(adminControllerRepo.hasCachedVerifiedSession(null))
    }
    val activationRepo = remember(context) { ActivationRepository(context.applicationContext) }
    var activationState by remember {
        mutableStateOf<ActivationAccessState>(
            activationRepo.cachedActiveSession() ?: ActivationAccessState.Checking
        )
    }
    var activationCheckTrigger by remember { mutableStateOf(0) }
    var clientBanStatus by remember { mutableStateOf(ClientBanStatus()) }
    var banCheckTrigger by remember { mutableStateOf(0) }
    var customLogoVersion by remember {
        mutableStateOf(com.example.security.AppLogoManager.getCustomLogoVersion(context))
    }
    var appliedRemoteDefaults by remember { mutableStateOf(false) }
    val androidPlatformControl = controllerConfig.platformControls.androidApk
    val features = remember(controllerConfig.features, androidPlatformControl) {
        controllerConfig.features.copy(
            downloads = controllerConfig.features.downloads && androidPlatformControl.downloadsEnabled,
            mp3Mode = controllerConfig.features.mp3Mode && androidPlatformControl.mp3Enabled,
            aiAssistant = controllerConfig.features.aiAssistant && androidPlatformControl.aiEnabled
        )
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    banCheckTrigger += 1
                    viewModel.smartRefreshNewMoviesIfStale()
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isAppInForeground, uiState.activeZoneId) {
        if (!isAppInForeground || uiState.activeZoneId != "movie_zone") return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            if (isAppInForeground && uiState.activeZoneId == "movie_zone") {
                viewModel.smartRefreshNewMoviesIfStale()
            }
        }
    }

    LaunchedEffect(adminControllerRepo, activationRepo, banCheckTrigger, activationCheckTrigger) {
        val access = activationRepo.checkStartupAccess(adminControllerRepo)
        activationState = access
        when (access) {
            is ActivationAccessState.BlockedBan -> {
                clientBanStatus = access.banStatus
                viewModel.stopBackgroundPlay()
                viewModel.closePlayer()
                showHiddenAdminController = false
            }
            is ActivationAccessState.VpnBlocked -> {
                clientBanStatus = ClientBanStatus(isBanned = false, ipAddress = access.ipAddress, deviceId = access.deviceId)
                viewModel.stopBackgroundPlay()
                viewModel.closePlayer()
            }
            is ActivationAccessState.RequiresActivation -> {
                clientBanStatus = ClientBanStatus(ipAddress = access.ipAddress, deviceId = access.deviceId)
                viewModel.stopBackgroundPlay()
                viewModel.closePlayer()
            }
            is ActivationAccessState.Allowed -> {
                clientBanStatus = ClientBanStatus(isBanned = false)
            }
            ActivationAccessState.Checking -> Unit
        }
    }

    // Live instant remote kill/ban lock: stops playback and locks UI the moment Admin bans this device or IP.
    LaunchedEffect(adminControllerRepo, clientBanStatus.ipAddress) {
        adminControllerRepo.observeCurrentClientBan(clientBanStatus.ipAddress).collect { liveBan ->
            if (liveBan.isBanned) {
                clientBanStatus = liveBan
                activationState = ActivationAccessState.BlockedBan(liveBan)
                viewModel.stopBackgroundPlay()
                viewModel.closePlayer()
                showHiddenAdminController = false
            } else if (liveBan.wasUnblockedByAdmin && activationState is ActivationAccessState.BlockedBan) {
                activationRepo.clearLocalLock()
                clientBanStatus = liveBan
                activationState = activationRepo.checkStartupAccess(adminControllerRepo)
            }
        }
    }

    // Live instant code/platform/device sync: immediately locks APK if Admin disables, revokes, or removes APK access on Web.
    val activeLicenseCode = (activationState as? ActivationAccessState.Allowed)
        ?.takeIf { it.reason != "ADMIN_VERIFIED" }
        ?.code
        .orEmpty()
    LaunchedEffect(activeLicenseCode, activationRepo, adminControllerRepo) {
        if (activeLicenseCode.isBlank()) return@LaunchedEffect
        activationRepo.observeActiveCodeStatus(activeLicenseCode, adminControllerRepo).collect { revokedState ->
            if (revokedState != null) {
                activationState = revokedState
                viewModel.stopBackgroundPlay()
                viewModel.closePlayer()
            }
        }
    }

    LaunchedEffect(adminControllerRepo) {
        adminControllerRepo.observeControllerConfig().collect { remoteConfig ->
            controllerConfig = remoteConfig
            if (!appliedRemoteDefaults && remoteConfig.isSyncedFromFirebase) {
                appliedRemoteDefaults = true
                if (remoteConfig.defaultPlaybackMode == "MP3" && remoteConfig.features.mp3Mode && uiState.currentMedia == null) {
                    viewModel.switchPlaybackMode(PlaybackMode.MP3)
                }
                if (remoteConfig.defaultZoneId.isNotBlank() && remoteConfig.defaultZoneId != "explore") {
                    viewModel.selectZone(remoteConfig.defaultZoneId)
                }
            }
            if (remoteConfig.antiTamperStrict) {
                (context as? android.app.Activity)?.let { act ->
                    AntiTamperGuard.enforceIntegrity(act, strictMode = true)
                }
            }
        }
    }

    LaunchedEffect(
        controllerConfig.cloudflareWorkerUrl,
        controllerConfig.cloudflareEnabled,
        controllerConfig.cloudflareBackupWorkerUrls
    ) {
        viewModel.configureCloudflareEdge(
            url = controllerConfig.cloudflareWorkerUrl,
            enabled = controllerConfig.cloudflareEnabled,
            backupUrls = controllerConfig.cloudflareBackupWorkerUrls
        )
    }

    LaunchedEffect(controllerConfig) {
        viewModel.updateAdminConfigContext(controllerConfig)
    }

    LaunchedEffect(uiState.activeTab, features.queue, features.offlineLibrary, features.aiAssistant) {
        if ((uiState.activeTab == MainTab.QUEUE && !features.queue) ||
            (uiState.activeTab == MainTab.OFFLINE && !features.offlineLibrary) ||
            (uiState.activeTab == MainTab.AI_BOT && !features.aiAssistant)
        ) {
            viewModel.selectTab(MainTab.EXPLORE)
        }
    }



    var pendingBgPlayItem by remember { mutableStateOf<Pair<MediaItem, Long>?>(null) }
    var pendingMp3ModeSwitch by remember { mutableStateOf<Pair<MediaItem, Long>?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingBgPlayItem?.let { (item, posMs) -> viewModel.startBackgroundPlay(item, posMs) }
        pendingBgPlayItem = null
        pendingMp3ModeSwitch?.let { (item, posMs) ->
            if (uiState.currentMedia?.id == item.id) {
                viewModel.switchPlaybackMode(PlaybackMode.MP3, posMs)
            } else {
                viewModel.playMedia(item, PlaybackMode.MP3)
            }
        }
        pendingMp3ModeSwitch = null
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenList = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            if (spokenList.isNotEmpty()) {
                viewModel.submitVoiceSearch(spokenList)
            }
        }
    }

    val launchVoiceSearch: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.voice_search_prompt))
        }
        runCatching {
            voiceSearchLauncher.launch(intent)
        }.onFailure {
            Toast.makeText(context, "Voice search is not available on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    val triggerBackgroundPlay: (MediaItem, Long) -> Unit = { item, posMs ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingBgPlayItem = item to posMs
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startBackgroundPlay(item, posMs)
        }
    }

    val triggerPlayMp3Mode: (MediaItem) -> Unit = { item ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingMp3ModeSwitch = item to 0L
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.playMedia(item, PlaybackMode.MP3)
        }
    }

    val triggerSwitchPlaybackMode: (PlaybackMode, Long) -> Unit = { mode, posMs ->
        if (mode == PlaybackMode.MP3 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            uiState.currentMedia?.let { pendingMp3ModeSwitch = it to posMs }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.switchPlaybackMode(mode, posMs)
        }
    }

    var isManualLandscapeFullscreen by remember { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val isDeviceLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isActiveLandscapeFullscreen = uiState.currentMedia != null &&
        uiState.playbackMode == PlaybackMode.MP4 &&
        !uiState.isMiniPlayer &&
        uiState.activeTab == MainTab.EXPLORE &&
        (isManualLandscapeFullscreen || isDeviceLandscape)

    var isScrollFloatingMini by remember { mutableStateOf(false) }
    var lastAutoFloatAtMs by remember { mutableLongStateOf(0L) }
    var lastMediaSelectAtMs by remember { mutableLongStateOf(0L) }
    var feedScrollToTopNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.currentMedia?.id, uiState.playbackMode) {
        if (uiState.currentMedia == null || uiState.playbackMode != PlaybackMode.MP4) {
            isManualLandscapeFullscreen = false
        }
        isScrollFloatingMini = false
        if (uiState.currentMedia != null) {
            lastMediaSelectAtMs = SystemClock.elapsedRealtime()
            feedScrollToTopNonce += 1
        }
    }

    val isFullBleedOverlay = (isInPipMode || isActiveLandscapeFullscreen) && uiState.currentMedia != null
    val isMiniPlayerMode = !isFullBleedOverlay && (
        uiState.isMiniPlayer ||
            isScrollFloatingMini ||
            uiState.activeTab != MainTab.EXPLORE
        )
    var expandedPlayerHeightPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    LaunchedEffect(uiState.currentMedia?.id, isMiniPlayerMode, isFullBleedOverlay) {
        if (uiState.currentMedia == null || isMiniPlayerMode || isFullBleedOverlay) {
            expandedPlayerHeightPx = 0
        }
    }

    var showControlPanel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    val importMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importLocalFiles(uris)
        }
    }

    val watchedMediaIds = remember(watchHistory) {
        watchHistory.map { it.mediaId }.toSet()
    }
    val smartRankedSuggestions = remember(
        uiState.searchQuery,
        uiState.liveSearchSuggestions,
        batch3FeedSettings.searchHistory
    ) {
        Batch8DiscoveryManager.rankSmartSuggestions(
            query = uiState.searchQuery,
            history = batch3FeedSettings.searchHistory,
            remoteSuggestions = uiState.liveSearchSuggestions,
            limit = 8
        )
    }
    val filteredFeed = remember(
        uiState.rawFeed,
        uiState.activeZoneId,
        uiState.isSearchActive,
        uiState.searchQuery,
        uiState.correctedSearchQuery,
        uiState.durationFilter,
        uiState.searchSort,
        safety,
        customTopicLock,
        batch3FeedSettings.blockedChannels,
        batch3FeedSettings.blockedKeywords,
        batch3FeedSettings.smartCategories,
        activeSmartCategoryId,
        batch4Settings.dedupeEnabled,
        batch4Settings.moodPreset,
        batch8Settings.uploadDateFilter,
        batch8Settings.minDurationMin,
        batch8Settings.maxDurationMin,
        batch8Settings.regionMixEnabled,
        batch8Settings.bdRatioPct,
        batch8Settings.watchedMode,
        watchedMediaIds
    ) {
        val base = viewModel.getFilteredFeed()
        val parsedOps = if (uiState.isSearchActive) {
            Batch8DiscoveryManager.parseSearchOperators(uiState.searchQuery)
        } else {
            null
        }
        val opFiltered = if (parsedOps != null && parsedOps.hasOperators) {
            base.filter { Batch8DiscoveryManager.matchesSearchOperators(it, parsedOps) }
        } else {
            base
        }
        val byRange = Batch8DiscoveryManager.filterByDurationRange(
            opFiltered,
            batch8Settings.minDurationMin,
            batch8Settings.maxDurationMin
        )
        val (byDate, unknownTsCount) = Batch8DiscoveryManager.filterByUploadDate(
            byRange,
            batch8Settings.uploadDateFilter
        )
        val byWatched = if (batch8Settings.watchedMode == WatchedDisplayMode.HIDE) {
            byDate.filterNot { it.id in watchedMediaIds }
        } else {
            byDate
        }
        val unblocked = Batch3StudioStore.filterBlockedItems(byWatched, batch3FeedSettings)
        val activeSmartCat = if (!uiState.isSearchActive) {
            batch3FeedSettings.smartCategories.firstOrNull { it.id == activeSmartCategoryId }
        } else {
            null
        }
        val smartFiltered = Batch3StudioStore.filterBySmartCategory(unblocked, activeSmartCat)
        val moodFiltered = if (!uiState.isSearchActive) {
            Batch4Manager.filterByMood(smartFiltered, batch4Settings.moodPreset)
        } else {
            smartFiltered
        }
        val (deduped, removedCount) = if (batch4Settings.dedupeEnabled) {
            Batch4Manager.deduplicateFeedItems(moodFiltered)
        } else {
            moodFiltered to 0
        }
        val mixed = Batch8DiscoveryManager.blendMultiRegion(
            deduped,
            batch8Settings.regionMixEnabled,
            batch8Settings.bdRatioPct
        )
        Triple(mixed, removedCount, unknownTsCount)
    }
    val dedupeRemovedCount = filteredFeed.second
    val batch8UnknownTsCount = filteredFeed.third
    val batch8MixResult = filteredFeed.first
    val resolvedFilteredFeed = batch8MixResult.items
    val batch8TopicTags = remember(resolvedFilteredFeed) {
        Batch8DiscoveryManager.extractTopicTags(resolvedFilteredFeed, maxTags = 10)
    }
    val batch3SeriesGroups = remember(resolvedFilteredFeed, batch3FeedSettings.seriesGroupingEnabled) {
        if (batch3FeedSettings.seriesGroupingEnabled) {
            Batch3StudioStore.groupSeriesEpisodes(resolvedFilteredFeed)
        } else {
            emptyList()
        }
    }

    val offlineMediaIds = remember(offlineMedia) {
        buildSet {
            offlineMedia.forEach { entity ->
                add(entity.id)
                if (entity.id.endsWith("_mp4")) {
                    add(entity.id.removeSuffix("_mp4"))
                } else if (entity.id.endsWith("_mp3")) {
                    add(entity.id.removeSuffix("_mp3"))
                }
            }
        }
    }

    val canNavigateBack = !isFullBleedOverlay && (
        showControlPanel ||
            uiState.activeTab != MainTab.EXPLORE ||
            uiState.isSearchActive ||
            uiState.activeZoneId != "explore" ||
            (uiState.currentMedia != null && !isMiniPlayerMode)
        )

    val handleTopBackAction: () -> Unit = {
        when {
            showControlPanel -> showControlPanel = false
            // Minimize to live Floating Mini-Player instead of closing so playback NEVER stops while checking other videos!
            uiState.currentMedia != null && !isMiniPlayerMode -> {
                isScrollFloatingMini = false
                viewModel.setMiniPlayer(true)
            }
            uiState.isSearchActive -> {
                viewModel.clearSearch()
            }
            uiState.activeTab != MainTab.EXPLORE -> viewModel.selectTab(MainTab.EXPLORE)
            uiState.activeZoneId != "explore" -> viewModel.selectZone("explore")
        }
    }

    BackHandler(enabled = canNavigateBack) {
        handleTopBackAction()
    }

    // Fail-closed Activation & Permanent Ban Gate: main feed/player is NEVER composed unless allowed.
    val isAccessAllowed = activationState is ActivationAccessState.Allowed && !clientBanStatus.isBanned
    if (!isAccessAllowed && !showHiddenAdminController) {
        ActivationGateScreen(
            state = if (clientBanStatus.isBanned) ActivationAccessState.BlockedBan(clientBanStatus) else activationState,
            controllerConfig = controllerConfig,
            customLogoVersion = customLogoVersion,
            activationRepo = activationRepo,
            adminRepo = adminControllerRepo,
            onAccessGranted = { allowed ->
                activationState = allowed
                clientBanStatus = ClientBanStatus(isBanned = false)
            },
            onRetryCheck = {
                activationState = ActivationAccessState.Checking
                activationCheckTrigger += 1
                banCheckTrigger += 1
            },
            onOpenAdminPanel = {
                showHiddenAdminController = true
            }
        )
        return
    }

    if (!isAccessAllowed && showHiddenAdminController) {
        HiddenAdminControllerDialog(
            config = controllerConfig,
            repository = adminControllerRepo,
            mediaApiClient = viewModel.mediaApiClient,
            aiAssistantClient = viewModel.freeAiClient,
            liveDebugReport = adminLiveDebugReport,
            isDebugRunning = isAdminDebugRunning,
            onRunLiveDebug = { cfg -> viewModel.runAdminLiveDebugProbe(cfg, adminControllerRepo) },
            onFixFeatureIssue = { issueId, cfg, onDone -> viewModel.fixAdminFeatureIssue(issueId, cfg, adminControllerRepo, onDone) },
            onAutoFixAllIssues = { cfg, onDone -> viewModel.autoFixAllAdminFeatureIssues(cfg, adminControllerRepo, onDone) },
            onFixMirror = { mirrorKey, onDone -> viewModel.fixDegradedMirror(mirrorKey, onDone) },
            onConfigUpdated = { updated -> controllerConfig = updated },
            onCustomLogoChanged = { ver -> customLogoVersion = ver },
            onBanListChanged = {
                banCheckTrigger += 1
                activationCheckTrigger += 1
            },
            onSessionStateChanged = { unlocked ->
                isAdminSessionUnlocked = unlocked
                if (unlocked) {
                    clientBanStatus = ClientBanStatus(isBanned = false)
                    activationState = ActivationAccessState.Allowed(
                        code = "",
                        expiresAtMs = 0L,
                        reason = "ADMIN_VERIFIED"
                    )
                }
            },
            onDismiss = {
                showHiddenAdminController = false
                activationCheckTrigger += 1
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 720.dp
                val expandedPlayerBounds = com.example.util.PlayerLayoutUtils.computeExpandedBounds(
                    viewportWidthDp = maxWidth.value,
                    viewportHeightDp = maxHeight.value,
                    isWideScreen = isWideScreen
                )
                val maxExpandedPlayerHeightDp = expandedPlayerBounds.maxTotalHeightDp.dp
                val rawExpandedPlayerHeightDp = if (
                    uiState.currentMedia != null &&
                    !isMiniPlayerMode &&
                    !isFullBleedOverlay &&
                    uiState.activeTab == MainTab.EXPLORE
                ) {
                    minOf(with(density) { expandedPlayerHeightPx.toDp() }, maxExpandedPlayerHeightDp)
                } else {
                    0.dp
                }
                val expandedPlayerHeightDp by animateDpAsState(
                    targetValue = rawExpandedPlayerHeightDp,
                    animationSpec = spring(stiffness = 520f),
                    label = "expanded_player_spacer"
                )
                // Draggable floating mini-player offset (clamped strictly inside viewport bounds)
                var floatingOffsetX by remember { mutableFloatStateOf(0f) }
                var floatingOffsetY by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(isMiniPlayerMode, uiState.currentMedia?.id, maxWidth, maxHeight) {
                    if (!isMiniPlayerMode) {
                        floatingOffsetX = 0f
                        floatingOffsetY = 0f
                    }
                }
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val maxHeightPx = with(density) { maxHeight.toPx() }
                val floatingCardWidthPx = with(density) {
                    (if (uiState.playbackMode == PlaybackMode.MP3) 320.dp else if (isWideScreen) 284.dp else 236.dp).toPx()
                }
                val floatingCardHeightPx = with(density) {
                    (if (uiState.playbackMode == PlaybackMode.MP3) 82.dp else 196.dp).toPx()
                }
                val minFloatingX = -(maxWidthPx - floatingCardWidthPx - with(density) { 20.dp.toPx() }).coerceAtLeast(0f)
                val minFloatingY = -(maxHeightPx - floatingCardHeightPx - with(density) { 140.dp.toPx() }).coerceAtLeast(0f)

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        if (!isFullBleedOverlay) {
                            TubeTopBar(
                                controllerConfig = controllerConfig,
                                customLogoVersion = customLogoVersion,
                                appDisplayName = controllerConfig.appDisplayName,
                                showTopBarLogo = safety.showTopBarLogo,
                                aiEnabled = features.aiAssistant,
                                searchEnabled = features.search,
                                searchQuery = uiState.searchQuery,
                                liveSuggestions = smartRankedSuggestions,
                                isFetchingSuggestions = uiState.isFetchingLiveSuggestions,
                                isExploreTab = uiState.activeTab == MainTab.EXPLORE,
                                durationFilter = uiState.durationFilter,
                                searchSort = uiState.searchSort,
                                countryFilter = safety.countryFilter,
                                appLanguage = safety.appLanguage,
                                verifiedOnly = safety.verifiedOnly,
                                onSearchChange = { viewModel.updateSearchQuery(it) },
                                onSearchFocus = { viewModel.refreshCountrySuggestions() },
                                onSuggestionSelect = { suggestion ->
                                    keyboardController?.hide()
                                    if (!batch5Settings.incognitoMode) {
                                        batch3FeedSettings = Batch3StudioStore.addSearchHistory(context, batch3FeedSettings, suggestion)
                                    }
                                    viewModel.updateSearchQuery(suggestion)
                                    viewModel.submitSearch()
                                },
                                onSuggestionFill = { suggestion ->
                                    viewModel.updateSearchQuery(suggestion)
                                },
                                onSearchSubmit = {
                                    keyboardController?.hide()
                                    if (!batch5Settings.incognitoMode) {
                                        batch3FeedSettings = Batch3StudioStore.addSearchHistory(context, batch3FeedSettings, uiState.searchQuery)
                                    }
                                    viewModel.submitSearch()
                                },
                                onVoiceSearch = {
                                    keyboardController?.hide()
                                    launchVoiceSearch()
                                },
                                onClearSearch = {
                                    viewModel.clearSearch()
                                },
                                onCountryFilterChange = { viewModel.updateCountryFilter(it) },
                                onOpenFullScreenAi = { viewModel.openFullScreenAi() },
                                onOpenLiveTranslate = {
                                    cloudAiViewModel.clearTranslateVideoContext()
                                    showLiveTranslate = true
                                },
                                showBackButton = !showControlPanel && (
                                    uiState.isSearchActive ||
                                        uiState.activeTab != MainTab.EXPLORE ||
                                        uiState.activeZoneId != "explore" ||
                                        (uiState.currentMedia != null && !isMiniPlayerMode)
                                    ),
                                onBackClick = handleTopBackAction,
                                onOpenDrawer = { showControlPanel = true }
                            )
                        }
                    },
                    bottomBar = {
                        if (!isFullBleedOverlay) {
                            Column {
                                val showBgBar = uiState.currentMedia == null &&
                                    (backgroundPlayback.isActive || backgroundPlayback.isPreparing || backgroundPlayback.error != null)
                                AnimatedVisibility(visible = showBgBar) {
                                    BackgroundAudioBar(
                                        state = backgroundPlayback,
                                        onOpenPlayer = { viewModel.reopenBackgroundPlayer() },
                                        onNext = { viewModel.playNextInBackgroundOnly() },
                                        onTogglePlayPause = { viewModel.toggleBackgroundPlayPause() },
                                        onStop = { viewModel.stopBackgroundPlay() }
                                    )
                                }
                                if (!isWideScreen) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        tonalElevation = 0.dp,
                                        windowInsets = WindowInsets.navigationBars
                                    ) {
                                        NavigationBarItem(
                                            selected = uiState.activeTab == MainTab.EXPLORE,
                                            onClick = { viewModel.selectTab(MainTab.EXPLORE) },
                                            icon = { Icon(Icons.Filled.Explore, contentDescription = null) },
                                            label = { Text(AppStrings.exploreTab(safety.appLanguage)) },
                                            modifier = Modifier.testTag("nav_tab_explore")
                                        )
                                        if (features.queue) {
                                            NavigationBarItem(
                                                selected = uiState.activeTab == MainTab.QUEUE,
                                                onClick = { viewModel.selectTab(MainTab.QUEUE) },
                                                icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                                label = { Text("${AppStrings.queueTab(safety.appLanguage)} (${uiState.upNextQueue.size})") },
                                                modifier = Modifier.testTag("nav_tab_queue")
                                            )
                                        }
                                        if (features.offlineLibrary) {
                                            NavigationBarItem(
                                                selected = uiState.activeTab == MainTab.OFFLINE,
                                                onClick = { viewModel.selectTab(MainTab.OFFLINE) },
                                                icon = { Icon(Icons.Filled.SdStorage, contentDescription = null) },
                                                label = { Text(AppStrings.offlineTab(safety.appLanguage)) },
                                                modifier = Modifier.testTag("nav_tab_offline")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                    if (!isFullBleedOverlay) {
                    Row(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (isWideScreen) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .testTag("desktop_navigation_rail")
                            ) {
                                NavigationRailItem(
                                    selected = uiState.activeTab == MainTab.EXPLORE,
                                    onClick = { viewModel.selectTab(MainTab.EXPLORE) },
                                    icon = { Icon(Icons.Filled.Explore, contentDescription = null) },
                                    label = { Text(AppStrings.exploreTab(safety.appLanguage)) },
                                    modifier = Modifier.testTag("nav_rail_explore")
                                )
                                if (features.queue) {
                                    NavigationRailItem(
                                        selected = uiState.activeTab == MainTab.QUEUE,
                                        onClick = { viewModel.selectTab(MainTab.QUEUE) },
                                        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                        label = { Text("${AppStrings.queueTab(safety.appLanguage)} (${uiState.upNextQueue.size})") },
                                        modifier = Modifier.testTag("nav_rail_queue")
                                    )
                                }
                                if (features.offlineLibrary) {
                                    NavigationRailItem(
                                        selected = uiState.activeTab == MainTab.OFFLINE,
                                        onClick = { viewModel.selectTab(MainTab.OFFLINE) },
                                        icon = { Icon(Icons.Filled.SdStorage, contentDescription = null) },
                                        label = { Text(AppStrings.offlineTab(safety.appLanguage)) },
                                        modifier = Modifier.testTag("nav_rail_offline")
                                    )
                                }
                                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                                NavigationRailItem(
                                    selected = showControlPanel,
                                    onClick = { showControlPanel = true },
                                    icon = { Icon(Icons.Filled.MoreVert, contentDescription = "Control Panel") },
                                    label = { Text("Controls") },
                                    modifier = Modifier.testTag("nav_rail_controls")
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // Live Admin New-Feature Announcement Banner pushed from Firebase
                            AnimatedVisibility(
                                visible = Batch10SystemManager.isAnnouncementActiveAt(
                                    enabled = controllerConfig.showCustomAnnouncement,
                                    startAtMs = batch10Settings.announcementStartAtMs,
                                    endAtMs = batch10Settings.announcementEndAtMs
                                ) &&
                                    !announcementDismissed &&
                                    (controllerConfig.customAnnouncementTitle.isNotBlank() ||
                                        controllerConfig.customAnnouncementBody.isNotBlank())
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                        .testTag("admin_announcement_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Campaign,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (controllerConfig.customAnnouncementTitle.isNotBlank()) {
                                                Text(
                                                    text = controllerConfig.customAnnouncementTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            if (controllerConfig.customAnnouncementBody.isNotBlank()) {
                                                Text(
                                                    text = controllerConfig.customAnnouncementBody,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                                                )
                                            }
                                        }
                                        if (controllerConfig.customAnnouncementUrl.startsWith("https://")) {
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(controllerConfig.customAnnouncementUrl))
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = "Open announcement link",
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                        IconButton(onClick = { announcementDismissed = true }) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = "Dismiss announcement",
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }

                            // Per-Platform Android APK Notice Banner (from Admin Studio Platforms tab)
                            AnimatedVisibility(visible = androidPlatformControl.bannerMessage.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                        .testTag("android_platform_banner")
                                ) {
                                    Text(
                                        text = androidPlatformControl.bannerMessage,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            val activeBanner = uiState.statusBanner ?: studioState.cloudNotice
                            AnimatedVisibility(visible = activeBanner != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeBanner.orEmpty(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        val downloadedItem = uiState.lastDownloadedMedia
                                        if (downloadedItem != null) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.playMedia(downloadedItem)
                                                    viewModel.dismissBanner()
                                                },
                                                modifier = Modifier.testTag("play_downloaded_now_btn")
                                            ) {
                                                Text("Play Now", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                viewModel.dismissBanner()
                                                cloudAiViewModel.dismissNotice()
                                            }
                                        ) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                            }

                            if (uiState.activeTab != MainTab.OFFLINE) {
                                ActiveDownloadMiniBar(
                                    queue = uiState.downloadQueue,
                                    onPause = { viewModel.pauseDownload(it) },
                                    onResume = { viewModel.resumeDownload(it) },
                                    onCancel = { viewModel.cancelDownload(it) },
                                    onOpenQueueTab = { viewModel.selectTab(MainTab.OFFLINE) }
                                )
                            }

                            AnimatedVisibility(
                                visible = uiState.activeTab == MainTab.EXPLORE &&
                                    uiState.isSearchActive &&
                                    (uiState.correctedSearchQuery.isNotBlank() || uiState.searchSuggestions.isNotEmpty())
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (uiState.correctedSearchQuery.isNotBlank()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Showing results for: ${uiState.correctedSearchQuery}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (uiState.originalSearchQuery.isNotBlank()) {
                                                    TextButton(
                                                        onClick = { viewModel.searchExactOriginalQuery(uiState.originalSearchQuery) },
                                                        modifier = Modifier.testTag("search_instead_btn")
                                                    ) {
                                                        Text(
                                                            text = "Search instead: \"${uiState.originalSearchQuery}\"",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (uiState.searchSuggestions.isNotEmpty()) {
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                items(uiState.searchSuggestions.take(4)) { suggestion ->
                                                    FilterChip(
                                                        selected = false,
                                                        onClick = {
                                                            if (!batch5Settings.incognitoMode) {
                                                                batch3FeedSettings = Batch3StudioStore.addSearchHistory(context, batch3FeedSettings, suggestion)
                                                            }
                                                            viewModel.updateSearchQuery(suggestion)
                                                            viewModel.submitSearch()
                                                        },
                                                        label = {
                                                            Text(
                                                                text = suggestion,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                maxLines = 1
                                                            )
                                                        },
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            containerColor = MaterialTheme.colorScheme.surface
                                                        ),
                                                        modifier = Modifier.testTag("search_suggestion_chip")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            when (uiState.activeTab) {
                                MainTab.EXPLORE -> VideoFeedGrid(
                                    feed = resolvedFilteredFeed,
                                    isLoading = uiState.isLoadingFeed,
                                    isLoadingMore = uiState.isLoadingMoreFeed,
                                    hasMore = uiState.hasMoreFeed,
                                    errorMessage = uiState.feedError,
                                    activeZoneId = uiState.activeZoneId,
                                    customTopicLock = customTopicLock,
                                    isSearchActive = uiState.isSearchActive,
                                    searchQuery = uiState.searchQuery,
                                    currentMedia = uiState.currentMedia,
                                    playbackMode = uiState.playbackMode,
                                    backgroundPlayback = backgroundPlayback,
                                    controllerConfig = controllerConfig,
                                    sponsorSegments = uiState.sponsorSegments,
                                    isMiniPlayer = uiState.isMiniPlayer,
                                    directStreamFailed = uiState.directStreamFailedVideoId == uiState.currentMedia?.id,
                                    isDirectStreamLoading = uiState.isDirectStreamLoading,
                                    sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                                    safety = safety,
                                    autoDubState = uiState.autoDubState,
                                    videoSummaryState = uiState.videoSummaryState,
                                    mirrorProbeStatus = uiState.mirrorProbeStatus,
                                    streamStateFeedback = uiState.streamStateFeedback,
                                    prebufferedVideoIds = uiState.prebufferedVideoIds,
                                    offlineMediaIds = offlineMediaIds,
                                    onSwitchPlaybackMode = triggerSwitchPlaybackMode,
                                    onToggleBgPlayPause = { viewModel.toggleBackgroundPlayPause() },
                                    onSelectDubLanguage = { viewModel.setAutoDubLanguage(it) },
                                    onSelectDubVoiceGender = { viewModel.updateDubVoiceGender(it) },
                                    onToggleDubMuteOriginal = { viewModel.toggleAutoDubMuteOriginal(it) },
                                    onToggleDubSubtitles = { viewModel.toggleAutoDubSubtitles(it) },
                                    onToggleDubVoice = { viewModel.toggleAutoDubVoice(it) },
                                    onToggleBilingualCaptions = { viewModel.toggleBilingualCaptions() },
                                    onToggleSummaryExpanded = { viewModel.toggleVideoSummaryExpanded() },
                                    onSummarizeVideo = { viewModel.summarizeCurrentVideo() },
                                    onToggleFullscreenLandscape = { enter -> isManualLandscapeFullscreen = enter },
                                    onStartBackgroundPlay = triggerBackgroundPlay,
                                    onCycleFaceBlur = { viewModel.cycleFaceBlurMode() },
                                    onToggleWomenFaceBlur = { viewModel.toggleWomenFaceBlur() },
                                    onToggleMenFaceBlur = { viewModel.toggleMenFaceBlur() },
                                    onToggleAutoSponsorSkip = { viewModel.toggleAutoSponsorSkip() },
                                    onTogglePriorityChannel = { viewModel.togglePriorityChannel(it) },
                                    onToggleSubscribeChannel = { viewModel.toggleSubscribeChannel(it) },
                                    onBrowseSubscribedChannel = { viewModel.browseSubscribedChannel(it) },
                                    onSelectZone = { viewModel.selectZone(it) },
                                    onRetryFeed = { viewModel.refreshFeed() },
                                    onRefreshFeed = { viewModel.refreshFeed() },
                                    onLoadMore = { viewModel.loadMoreFeed() },
                                    onPlayMedia = { viewModel.playMedia(it, PlaybackMode.MP4) },
                                    onPlayMp3 = triggerPlayMp3Mode,
                                    onAddToQueue = { viewModel.addToQueue(it) },
                                    onAddToPlaylist = { viewModel.requestAddToPlaylist(it) },
                                    onDownloadMedia = { item, fmt -> viewModel.downloadMedia(item, fmt) },
                                    onDownloadToGallery = { item, fmt ->
                                        viewModel.downloadMedia(
                                            item = item,
                                            format = fmt,
                                            destinationOverride = com.example.model.DownloadDestination.GALLERY_FILES
                                        )
                                    },
                                    unlistedDirectItem = uiState.unlistedDirectItem,
                                    onNext = { viewModel.playNext() },
                                    onVideoEnded = { viewModel.onVideoEnded() },
                                    onRetryDirectStream = { viewModel.retryDirectStream(it) },
                                    onSilentRetryDirectStream = { viewModel.retryDirectStream(it, silent = true) },
                                    onToggleMiniPlayer = { viewModel.toggleMiniPlayer() },
                                    onEnterSystemPip = onEnterSystemPip,
                                    onClosePlayer = { viewModel.closePlayer() },
                                    onUpdateAbLoop = { a, b ->
                                        viewModel.updateSafety { it.copy(abLoopA = a, abLoopB = b) }
                                    },
                                    onCyclePlaybackSpeed = { viewModel.cyclePlaybackSpeed() },
                                    cardVerifications = uiState.cardVerifications,
                                    onVerifyMovieCard = { viewModel.verifyCardMovie(it) },
                                    reportedFakeVideoIds = uiState.reportedFakeVideoIds,
                                    onReportFakeMovie = { viewModel.openReportFakeDialog(it) },
                                    onAskAiAboutVideo = { item ->
                                        viewModel.openFullScreenAi(
                                            "Tell me about \"${item.title}\" by ${item.channel} (https://www.youtube.com/watch?v=${item.id}) and suggest similar verified videos."
                                        )
                                    },
                                    welcomeMessageOverride = controllerConfig.welcomeMessage,
                                    topContentSpacerDp = expandedPlayerHeightDp,
                                    bottomExtraPaddingDp = if (uiState.currentMedia != null && isMiniPlayerMode) 116.dp else 0.dp,
                                    scrollToTopNonce = feedScrollToTopNonce,
                                    onScrollAwayFromPlayerChanged = { scrolledAway ->
                                        val nowMs = SystemClock.elapsedRealtime()
                                        if (uiState.currentMedia == null || isFullBleedOverlay) {
                                            isScrollFloatingMini = false
                                        } else if (
                                            scrolledAway &&
                                            !isScrollFloatingMini &&
                                            !uiState.isMiniPlayer &&
                                            nowMs - lastMediaSelectAtMs > 800L
                                        ) {
                                            isScrollFloatingMini = true
                                            lastAutoFloatAtMs = nowMs
                                        } else if (
                                            !scrolledAway &&
                                            isScrollFloatingMini &&
                                            !uiState.isMiniPlayer &&
                                            nowMs - lastAutoFloatAtMs > 500L
                                        ) {
                                            isScrollFloatingMini = false
                                        }
                                    },
                                    onVisibleItemsChanged = { visibleItems ->
                                        viewModel.prefetchVisibleFeedStreams(visibleItems)
                                    },
                                    watchedMediaIds = watchedMediaIds,
                                    dimWatched = batch8Settings.watchedMode == WatchedDisplayMode.DIM,
                                    onOpenChannelPreview = { ch -> channelPreviewTarget = ch }
                                )

                                MainTab.QUEUE -> Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = if (uiState.currentMedia != null && isMiniPlayerMode) 68.dp else 0.dp)
                                ) {
                                    UpNextQueuePane(
                                        queue = uiState.upNextQueue,
                                        watchHistory = watchHistory,
                                        onPlayNow = { item, index ->
                                            viewModel.removeFromQueue(index)
                                            viewModel.playMedia(item)
                                        },
                                        onRemoveAt = { viewModel.removeFromQueue(it) },
                                        onClearQueue = { viewModel.clearQueue() },
                                        onReplayHistory = { viewModel.playMedia(it) },
                                        onAddHistoryToQueue = { viewModel.addToQueue(it) },
                                        onAddHistoryToPlaylist = { viewModel.requestAddToPlaylist(it) },
                                        onRemoveHistory = { viewModel.removeHistoryItem(it) },
                                        onClearHistory = { viewModel.clearWatchHistory() },
                                        loadingMediaId = if (uiState.isDirectStreamLoading) uiState.currentMedia?.id else null,
                                        streamStateFeedback = uiState.streamStateFeedback,
                                        prebufferedVideoIds = uiState.prebufferedVideoIds,
                                        hideDefaultQueueRows = true,
                                        topToolsHeader = {
                                            Batch9QueueAndHistoryTools(
                                                settings = batch9Settings,
                                                queue = uiState.upNextQueue,
                                                watchHistory = watchHistory,
                                                feedPool = uiState.rawFeed,
                                                onUpdateSettings = { batch9Settings = it },
                                                onReplaceQueue = { viewModel.replaceQueue(it) },
                                                onEnqueueItems = { viewModel.enqueueBatch(it) },
                                                onPlayMedia = { viewModel.playMedia(it, PlaybackMode.MP4) }
                                            )
                                        }
                                    )
                                }

                                MainTab.OFFLINE -> Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = if (uiState.currentMedia != null && isMiniPlayerMode) 68.dp else 0.dp)
                                ) {
                                    OfflineLibraryPane(
                                        offlineItems = offlineMedia,
                                        shuffleEnabled = uiState.shuffleOffline,
                                        onToggleShuffle = { viewModel.toggleShuffleOffline() },
                                        onPlayAllOffline = { items -> viewModel.playAllOffline(items) },
                                        onImportLocalClick = {
                                            importMediaLauncher.launch(arrayOf("video/*", "audio/*"))
                                        },
                                        onPlayOffline = { entity -> viewModel.playMedia(entity.toMediaItem()) },
                                        onAddToPlaylist = { item -> viewModel.requestAddToPlaylist(item) },
                                        onDeleteOffline = { entity -> viewModel.deleteOfflineItem(entity) },
                                        onDeleteMultipleOffline = { entities -> viewModel.deleteOfflineItems(entities) },
                                        onExportOffline = { entity -> viewModel.exportOfflineItem(entity) },
                                        onExportLibraryBackup = { items -> viewModel.exportOfflineLibraryBackup(items) },
                                        downloadQueue = uiState.downloadQueue,
                                        onPauseDownload = { viewModel.pauseDownload(it) },
                                        onResumeDownload = { viewModel.resumeDownload(it) },
                                        onRetryDownload = { viewModel.retryDownload(it) },
                                        onCancelDownload = { viewModel.cancelDownload(it) },
                                        onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
                                        onPlayCompletedDownload = { viewModel.playMedia(it) },
                                        batch4Settings = batch4Settings,
                                        watchedIds = watchedMediaIds,
                                        onUpdateBatch4Settings = { updateBatch4Settings(it) },
                                        topToolsHeader = {
                                            Batch9OfflineIntegrityBar(
                                                offlineItems = offlineMedia,
                                                settings = batch9Settings,
                                                onUpdateSettings = { batch9Settings = it }
                                            )
                                        }
                                    )
                                }

                                MainTab.AI_BOT -> Unit
                            }
                        }
                    }
                    }

                    // Single persistent PlayerStage host: NEVER unmounts when switching between
                    // Expanded <-> Live Mini-Player <-> Tabs <-> Fullscreen Landscape <-> System PiP!
                    key("persistent_player_stage") {
                        uiState.currentMedia?.let { activeMedia ->
                            val playerContainerModifier = when {
                                isFullBleedOverlay -> Modifier.fillMaxSize()
                                isMiniPlayerMode -> Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset {
                                        IntOffset(
                                            floatingOffsetX.roundToInt(),
                                            floatingOffsetY.roundToInt()
                                        )
                                    }
                                    .padding(end = 10.dp, bottom = 10.dp)
                                else -> Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = expandedPlayerBounds.startRailOffsetDp.dp)
                                    .widthIn(max = expandedPlayerBounds.maxWidthDp.dp)
                                    .fillMaxWidth()
                                    .heightIn(max = expandedPlayerBounds.maxTotalHeightDp.dp)
                                    .onSizeChanged { size -> expandedPlayerHeightPx = size.height }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            }
                            Box(modifier = playerContainerModifier) {
                                PlayerStage(
                                    currentMedia = activeMedia,
                                    safety = safety,
                                    playbackMode = uiState.playbackMode,
                                    backgroundPlayback = backgroundPlayback,
                                    features = features,
                                    sponsorSegments = uiState.sponsorSegments,
                                    sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                                    sleepTimerEndOfVideo = uiState.sleepTimerEndOfVideo,
                                    sleepTimerPauseTick = uiState.sleepTimerPauseTick,
                                    onSetSleepTimerMinutes = { viewModel.setSleepTimerMinutes(it) },
                                    onSetSleepTimerEndOfVideo = { viewModel.setSleepTimerEndOfVideo(it) },
                                    onExtendSleepTimer = { viewModel.extendSleepTimerMinutes(it) },
                                    onPlayLocalMedia = { localItem ->
                                        viewModel.playMedia(
                                            localItem,
                                            if (localItem.mimeType?.startsWith("audio/") == true) PlaybackMode.MP3 else PlaybackMode.MP4
                                        )
                                    },
                                    onShuffleLikedMix = { tracks -> viewModel.shuffleLikedMix(tracks) },
                                    isInPipMode = isInPipMode,
                                    isMiniPlayer = isMiniPlayerMode,
                                    isFullscreenLandscape = !isInPipMode && isActiveLandscapeFullscreen,
                                    directStreamFailed = uiState.directStreamFailedVideoId == activeMedia.id,
                                    isDirectStreamLoading = uiState.isDirectStreamLoading,
                                    autoDubState = uiState.autoDubState,
                                    videoSummaryState = uiState.videoSummaryState,
                                    movieVerificationState = uiState.movieVerificationState,
                                    mirrorProbeStatus = uiState.mirrorProbeStatus,
                                    streamStateFeedback = uiState.streamStateFeedback,
                                    externalPlayPauseToggleTick = pipPlayPauseToggleTick,
                                    onPlaybackProgress = { posMs, playing ->
                                        viewModel.reportPlaybackProgress(activeMedia.id, posMs, playing)
                                        onSyncPipPlayingState(playing)
                                    },
                                    onSwitchPlaybackMode = triggerSwitchPlaybackMode,
                                    onToggleBgPlayPause = { viewModel.toggleBackgroundPlayPause() },
                                    onSelectDubLanguage = { viewModel.setAutoDubLanguage(it) },
                                    onSelectDubVoiceGender = { viewModel.updateDubVoiceGender(it) },
                                    onSelectDubVoiceSpeed = { viewModel.updateDubVoiceSpeed(it) },
                                    onToggleDubMuteOriginal = { viewModel.toggleAutoDubMuteOriginal(it) },
                                    onToggleDubSubtitles = { viewModel.toggleAutoDubSubtitles(it) },
                                    onToggleDubVoice = { viewModel.toggleAutoDubVoice(it) },
                                    onToggleBilingualCaptions = { viewModel.toggleBilingualCaptions() },
                                    onOpenLiveTranslate = { dubLang, title ->
                                        cloudAiViewModel.prepareLiveTranslationForVideo(
                                            dubLang.toLiveTranslateLanguage(),
                                            title
                                        )
                                        showLiveTranslate = true
                                    },
                                    onToggleSummaryExpanded = { viewModel.toggleVideoSummaryExpanded() },
                                    onSummarizeVideo = { viewModel.summarizeCurrentVideo() },
                                    onToggleMovieVerifyExpanded = { viewModel.toggleMovieVerifyExpanded() },
                                    onRequestMovieVerify = { viewModel.verifyCurrentMovie(forceRefresh = true) },
                                    isCurrentMediaReportedFake = activeMedia.id in uiState.reportedFakeVideoIds,
                                    onReportFakeMovie = { viewModel.openReportFakeDialog(it) },
                                    onToggleFullscreenLandscape = { enter -> isManualLandscapeFullscreen = enter },
                                    onStartBackgroundPlay = triggerBackgroundPlay,
                                    onCycleFaceBlur = { viewModel.cycleFaceBlurMode() },
                                    onToggleWomenFaceBlur = { viewModel.toggleWomenFaceBlur() },
                                    onToggleMenFaceBlur = { viewModel.toggleMenFaceBlur() },
                                    onToggleAutoSponsorSkip = { viewModel.toggleAutoSponsorSkip() },
                                    onDownloadMedia = { item, fmt -> viewModel.downloadMedia(item, fmt) },
                                    onDownloadWithQuality = { item, fmt, qualityOverride, labelOverride ->
                                        viewModel.downloadMedia(
                                            item = item,
                                            format = fmt,
                                            qualityOverride = qualityOverride,
                                            qualityLabelOverride = labelOverride
                                        )
                                    },
                                    availableDownloadStreams = remember(activeMedia.id, uiState.prebufferedVideoIds, uiState.isDirectStreamLoading) {
                                        viewModel.getCachedDownloadFormats(activeMedia.id)
                                    },
                                    onPrevious = {
                                        viewModel.clearShieldBlockForNextVideo()
                                        viewModel.playPrevious()
                                    },
                                    onNext = {
                                        viewModel.clearShieldBlockForNextVideo()
                                        viewModel.playNext()
                                    },
                                    onUpdateVideoQuality = { mode, autoRecover, locked ->
                                        viewModel.updateVideoQuality(mode, autoRecover, locked)
                                    },
                                    shieldBlockReason = activeShieldBlock,
                                    onCaptureShieldFrame = { item, bmp ->
                                        viewModel.runPlaytimeShieldAiScan(item, bmp)
                                    },
                                    onShieldAllowOnce = {
                                        viewModel.allowCurrentShieldBlockedOnce()
                                    },
                                    upNextQueue = uiState.upNextQueue,
                                    onPlayQueuedItem = { queued -> viewModel.playMedia(queued) },
                                    onRemoveQueuedItem = { idx -> viewModel.removeFromQueue(idx) },
                                    onClearQueue = { viewModel.clearQueue() },
                                    onVideoEnded = { viewModel.onVideoEnded() },
                                    onRetryStream = { viewModel.retryDirectStream(it) },
                                    onSilentRetryStream = { viewModel.retryDirectStream(it, silent = true) },
                                    onFloatingDragDelta = { dx, dy ->
                                        floatingOffsetX = (floatingOffsetX + dx).coerceIn(minFloatingX, 0f)
                                        floatingOffsetY = (floatingOffsetY + dy).coerceIn(minFloatingY, 0f)
                                    },
                                    onToggleMiniPlayer = {
                                        isManualLandscapeFullscreen = false
                                        if (isMiniPlayerMode) {
                                            isScrollFloatingMini = false
                                            floatingOffsetX = 0f
                                            floatingOffsetY = 0f
                                            feedScrollToTopNonce += 1
                                            viewModel.selectTab(MainTab.EXPLORE)
                                            viewModel.setMiniPlayer(false)
                                        } else {
                                            isScrollFloatingMini = false
                                            viewModel.setMiniPlayer(true)
                                        }
                                    },
                                    onEnterSystemPip = onEnterSystemPip,
                                    onClosePlayer = {
                                        isManualLandscapeFullscreen = false
                                        isScrollFloatingMini = false
                                        floatingOffsetX = 0f
                                        floatingOffsetY = 0f
                                        viewModel.closePlayer(stopBackgroundAudio = true)
                                    },
                                    onUpdateAbLoop = { a, b ->
                                        viewModel.updateSafety { it.copy(abLoopA = a, abLoopB = b) }
                                    },
                                    onCyclePlaybackSpeed = { viewModel.cyclePlaybackSpeed() },
                                    isChannelSubscribed = safety.subscribedChannels.any {
                                        it.equals(activeMedia.channel, ignoreCase = true)
                                    },
                                    onToggleSubscribeChannel = { viewModel.toggleSubscribeChannel(it) },
                                    thermalGuard = thermalGuard,
                                    onToggleVideoFillCrop = { viewModel.toggleVideoFillCrop() },
                                    currentRelayUrl = cloudflareRelayState.savedUserUrl.ifBlank {
                                        cloudflareRelayState.activeUrl.ifBlank { controllerConfig.cloudflareWorkerUrl }
                                    },
                                    onSaveRelayUrl = { url -> viewModel.saveUserCloudflareRelay(url) },
                                    modifier = when {
                                        isFullBleedOverlay -> Modifier.fillMaxSize()
                                        isMiniPlayerMode -> Modifier
                                        else -> Modifier.fillMaxWidth()
                                    }
                                )
                            }
                        }
                    }
                    }
                }
            }

        // Full-Screen 5-Tab Control Panel Overlay (Categories, Playlists, Safety, Playback, Downloads)
        AnimatedVisibility(
            visible = showControlPanel,
            enter = slideInVertically(initialOffsetY = { it / 5 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 5 }) + fadeOut()
        ) {
            SlideDrawerContent(
                activeZoneId = uiState.activeZoneId,
                customTopicLock = customTopicLock,
                safety = safety,
                playlists = playlists,
                selectedPlaylistId = uiState.selectedPlaylistId,
                aiConfig = aiConfig,
                aiMessages = uiState.aiMessages,
                isAiLoading = uiState.isAiLoading,
                aiError = uiState.aiError,
                onCloseDrawer = { showControlPanel = false },
                onSelectZone = { viewModel.selectZone(it) },
                onChangeCustomTopicLock = { viewModel.updateCustomTopicLock(it) },
                onUpdateSafety = { viewModel.updateSafety(it) },
                onPinSubmit = { viewModel.handlePinSubmit(it) },
                onCreatePlaylist = { viewModel.createPlaylist(it) },
                onRenamePlaylist = { id, name -> viewModel.renamePlaylist(id, name) },
                onDeletePlaylist = { viewModel.deletePlaylist(it) },
                onSelectPlaylist = { viewModel.openPlaylist(it) },
                onPlayPlaylistSequentially = { pl, idx -> viewModel.playPlaylistSequentially(pl, idx) },
                onPlayPlaylistShuffled = { pl -> viewModel.playPlaylistShuffled(pl) },
                onMovePlaylistItem = { pl, idx, dir -> viewModel.movePlaylistItem(pl, idx, dir) },
                onRemovePlaylistItem = { viewModel.removeItemFromPlaylist(it) },
                sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                sleepTimerEndOfVideo = uiState.sleepTimerEndOfVideo,
                onSetSleepTimerMinutes = { viewModel.setSleepTimerMinutes(it) },
                onSetSleepTimerEndOfVideo = { viewModel.setSleepTimerEndOfVideo(it) },
                onExtendSleepTimer = { viewModel.extendSleepTimerMinutes(it) },
                onUpdateAiConfig = { viewModel.updateAiConfig(it) },
                onSendAiPrompt = { viewModel.sendAiPrompt(it) },
                onCancelAiRequest = { viewModel.cancelAiRequest() },
                onPlayMedia = { viewModel.playMedia(it) },
                onAddToPlaylist = { viewModel.requestAddToPlaylist(it) },
                onDownloadMedia = { item, fmt -> viewModel.downloadMedia(item, fmt) },
                onTogglePriorityChannel = { viewModel.togglePriorityChannel(it) },
                controllerConfig = controllerConfig,
                customLogoVersion = customLogoVersion,
                onTestAiApiKey = { cb -> viewModel.testAiApiKey(cb) },
                appUpdateState = appUpdateState,
                thermalGuard = thermalGuard,
                durationFilter = uiState.durationFilter,
                searchSort = uiState.searchSort,
                onDurationFilterChange = { viewModel.setDurationFilter(it) },
                onSortChange = { viewModel.setSearchSort(it) },
                onResetFilters = { viewModel.resetSearchFilters() },
                onOpenHiddenController = {
                    showControlPanel = false
                    showHiddenAdminController = true
                },
                onOpenFullScreenAi = {
                    viewModel.openFullScreenAi()
                },
                activeLicenseCode = activeLicenseCode,
                shieldBlockedStats = shieldBlockedStats,
                activeLicenseExpiresAtMs = (activationState as? ActivationAccessState.Allowed)?.expiresAtMs ?: 0L,
                onLogoutLicense = {
                    showControlPanel = false
                    viewModel.stopBackgroundPlay()
                    viewModel.closePlayer()
                    activationRepo.logoutSession()
                    activationState = ActivationAccessState.RequiresActivation(
                        errorMessage = "Logged out. Enter your activation code anytime to sign back in.",
                        deviceId = adminControllerRepo.getOrCreateDeviceId(),
                        ipAddress = clientBanStatus.ipAddress,
                        attemptsUsed = activationRepo.wrongAttemptsCount(),
                        maxAttempts = ActivationRepository.MAX_WRONG_ATTEMPTS
                    )
                },
                feedToolsSlot = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Batch9PinnedChannelsBar(
                            channels = (safety.priorityChannels + safety.subscribedChannels).toList(),
                            onChannelTap = { ch ->
                                showControlPanel = false
                                channelPreviewTarget = ch
                            }
                        )
                        Batch8DiscoverySection(
                            settings = batch8Settings,
                            currentSearchQuery = uiState.searchQuery,
                            isSearchActive = uiState.isSearchActive,
                            unknownTimestampCount = batch8UnknownTsCount,
                            bdItemCount = batch8MixResult.bdCount,
                            inItemCount = batch8MixResult.inCount,
                            topicTags = batch8TopicTags,
                            smartSuggestions = smartRankedSuggestions,
                            onUpdateSettings = { updateBatch8Settings(it) },
                            onTogglePinQuery = { q ->
                                batch8Settings = Batch8DiscoveryManager.togglePinnedQuery(context, batch8Settings, q)
                            },
                            onRunSearchQuery = { q ->
                                if (!batch5Settings.incognitoMode) {
                                    batch3FeedSettings = Batch3StudioStore.addSearchHistory(context, batch3FeedSettings, q)
                                }
                                showControlPanel = false
                                viewModel.updateSearchQuery(q)
                                viewModel.submitSearch()
                            },
                            onSurpriseMe = {
                                val picked = Batch8DiscoveryManager.pickSurpriseVideo(
                                    candidates = resolvedFilteredFeed.ifEmpty { uiState.rawFeed },
                                    watchedIds = watchedMediaIds,
                                    blockedChannels = batch3FeedSettings.blockedChannels,
                                    blockedKeywords = batch3FeedSettings.blockedKeywords
                                )
                                if (picked != null) {
                                    showControlPanel = false
                                    viewModel.playMedia(picked, PlaybackMode.MP4)
                                }
                            }
                        )
                        Batch4HomeControls(
                            settings = batch4Settings,
                            dedupeRemovedCount = dedupeRemovedCount,
                            blockShorts = safety.blockShorts,
                            onUpdateSettings = { updateBatch4Settings(it) },
                            onToggleBlockShorts = { viewModel.toggleBlockShorts() },
                            onImportPlaylistItems = { items, _ ->
                                items.forEach { viewModel.addToQueue(it) }
                            }
                        )
                        val hideContinue = HomeSectionId.CONTINUE in batch4Settings.hiddenHomeSections
                        val hideSeries = HomeSectionId.SERIES in batch4Settings.hiddenHomeSections
                        Batch3HomeToolsBar(
                            continueWatching = if (hideContinue) emptyList() else continueWatchingList,
                            feedSettings = batch3FeedSettings,
                            activeSmartCategoryId = activeSmartCategoryId,
                            seriesGroups = if (hideSeries) emptyList() else batch3SeriesGroups,
                            onResumeEntry = { item ->
                                showControlPanel = false
                                viewModel.playMedia(item, PlaybackMode.MP4)
                            },
                            onRemoveContinue = { mediaId ->
                                continueWatchingList = Batch3StudioStore.removeContinueWatching(context, mediaId)
                            },
                            onSelectSmartCategory = { id ->
                                activeSmartCategoryId = id
                            },
                            onAddSmartCategory = { label, keywords ->
                                batch3FeedSettings = Batch3StudioStore.addSmartCategory(
                                    context,
                                    batch3FeedSettings,
                                    label,
                                    keywords
                                )
                            },
                            onDeleteSmartCategory = { id ->
                                val next = batch3FeedSettings.copy(
                                    smartCategories = batch3FeedSettings.smartCategories.filterNot { it.id == id }
                                )
                                batch3FeedSettings = next
                                Batch3StudioStore.saveFeedSettings(context, next)
                                if (activeSmartCategoryId == id) activeSmartCategoryId = null
                            },
                            onUpdateFeedSettings = { next ->
                                batch3FeedSettings = next
                                Batch3StudioStore.saveFeedSettings(context, next)
                            },
                            onRunHistoryQuery = { q ->
                                batch3FeedSettings = Batch3StudioStore.addSearchHistory(context, batch3FeedSettings, q)
                                showControlPanel = false
                                viewModel.updateSearchQuery(q)
                                viewModel.submitSearch()
                            }
                        )
                    }
                },
                batch5Slot = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Batch5PrivacySection(
                            settings = batch5Settings,
                            todayScreenTimeSec = todayScreenTimeSec,
                            onUpdateSettings = { updateBatch5Settings(it) },
                            onSelectProfile = { profile ->
                                viewModel.updateSafety { it.copy(blockShorts = profile.forceHideShorts) }
                                updateBatch4Settings(batch4Settings.copy(moodPreset = profile.defaultMood))
                            },
                            onBackupRestored = {
                                batch3FeedSettings = Batch3StudioStore.loadFeedSettings(context)
                                batch4Settings = Batch4Manager.loadSettings(context)
                                batch5Settings = Batch5PrivacyManager.loadSettings(context)
                                batch8Settings = Batch8DiscoveryManager.loadSettings(context)
                                batch9Settings = Batch9LibraryManager.loadSettings(context)
                                onUpdateBatch10Settings(Batch10SystemManager.loadSettings(context))
                                Batch5PrivacyManager.applyFlagSecure(context as? Activity, batch5Settings.flagSecureEnabled)
                            }
                        )
                        Batch10SystemSection(
                            settings = batch10Settings,
                            isAdminAuthorized = isAdminSessionUnlocked || showHiddenAdminController,
                            announcementEnabled = controllerConfig.showCustomAnnouncement,
                            onUpdateSettings = onUpdateBatch10Settings,
                            onSwitchProfile = { nextProfile: SystemProfileId ->
                                Batch10SystemManager.saveProfileSnapshot(
                                    context,
                                    batch10Settings.activeProfile,
                                    ProfileSnapshot(
                                        blockShorts = safety.blockShorts,
                                        moodPresetName = batch4Settings.moodPreset.id,
                                        activeZoneId = uiState.activeZoneId,
                                        savedAtMs = System.currentTimeMillis()
                                    )
                                )
                                val restored = Batch10SystemManager.loadProfileSnapshot(context, nextProfile)
                                    ?: Batch10SystemManager.defaultProfileSnapshot(nextProfile)
                                viewModel.updateSafety { it.copy(blockShorts = restored.blockShorts) }
                                updateBatch4Settings(
                                    batch4Settings.copy(moodPreset = MoodPreset.fromId(restored.moodPresetName))
                                )
                                viewModel.selectZone(restored.activeZoneId)
                                onUpdateBatch10Settings(batch10Settings.copy(activeProfile = nextProfile))
                                Batch10SystemManager.incrementFeatureUsage(context, "profile_switch")
                            },
                            onLockNow = { b10Locked = true },
                            onProbeLatency = {
                                scope.launch(Dispatchers.IO) {
                                    val endpoint = com.example.config.EndpointsConfig.getActiveWorkerUrl(context)
                                        .trim()
                                        .trimEnd('/')
                                    val probeUrl = if (endpoint.isNotBlank()) {
                                        "$endpoint/api/yt?action=health"
                                    } else {
                                        "https://www.youtube.com/generate_204"
                                    }
                                    val result = viewModel.mediaApiClient.probeNetworkEndpoint(probeUrl, 4000L)
                                    val statusCode = result.first
                                    val latencyMs = result.second
                                    Batch10SystemManager.recordLatencySample(
                                        context,
                                        WorkerLatencySample(
                                            tsMs = System.currentTimeMillis(),
                                            latencyMs = latencyMs,
                                            ok = statusCode in 200..399,
                                            statusCode = statusCode
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            )
        }

        // #44 Calm Screen Time Limit & Break Reminder Dialog
        breakDialogMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = {
                    breakDialogMessage = null
                    nextBreakThresholdSec = sessionElapsedSec + 600
                    if (batch5Settings.dailyLimitMinutes > 0) nextDailyThresholdSec = todayScreenTimeSec + 600
                },
                title = { Text("Take a Short Break") },
                text = { Text(msg) },
                dismissButton = {
                    TextButton(
                        onClick = {
                            breakDialogMessage = null
                            viewModel.closePlayer()
                        }
                    ) { Text("Close Player") }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            breakDialogMessage = null
                            nextBreakThresholdSec = sessionElapsedSec + 600
                            if (batch5Settings.dailyLimitMinutes > 0) nextDailyThresholdSec = todayScreenTimeSec + 600
                        }
                    ) { Text("Continue 10m") }
                }
            )
        }

        // #78 Channel Quick-Preview Sheet
        channelPreviewTarget?.let { previewCh ->
            val previewVideos = remember(previewCh, uiState.rawFeed, watchHistory) {
                Batch8DiscoveryManager.getChannelRecentVideos(
                    channelName = previewCh,
                    sources = uiState.rawFeed + watchHistory.map { it.toMediaItem() }
                )
            }
            ChannelQuickPreviewSheet(
                channelName = previewCh,
                videos = previewVideos,
                onDismiss = { channelPreviewTarget = null },
                onPlay = { item -> viewModel.playMedia(item, PlaybackMode.MP4) },
                onAddToQueue = { item -> viewModel.addToQueue(item) },
                onBrowseFullChannel = { ch ->
                    viewModel.updateSearchQuery(ch)
                    viewModel.submitSearch()
                }
            )
        }

        // #64 Duplicate Queue Guard Dialog
        uiState.pendingDuplicateQueueItem?.let { dupItem ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissDuplicateQueuePrompt() },
                title = { Text("Already in Up Next Queue") },
                text = { Text("\"${dupItem.title}\" is already queued. Add it again or skip?") },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissDuplicateQueuePrompt() }) {
                        Text("Skip")
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.confirmDuplicateQueueAdd() }) {
                        Text("Add Anyway")
                    }
                }
            )
        }

        // #43 Native Biometric App Lock Gate
        if (batch5Settings.biometricLockEnabled && !biometricUnlocked) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("App Locked") },
                text = {
                    Text(biometricError ?: "Verify fingerprint, face, or screen lock to open TRICK A4IF TUBE.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val act = context as? Activity
                            if (act == null) {
                                biometricUnlocked = true
                            } else {
                                Batch5PrivacyManager.promptBiometricAuth(
                                    activity = act,
                                    onAuthenticated = {
                                        biometricError = null
                                        biometricUnlocked = true
                                    },
                                    onError = { err -> biometricError = err }
                                )
                            }
                        }
                    ) { Text("Unlock") }
                }
            )
        }

        // #92 Inactivity Auto-Lock PIN / Biometric Gate
        if (b10Locked && Batch10SystemManager.hasPinConfigured(batch10Settings)) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("App Auto-Locked") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Locked after ${batch10Settings.autoLockMinutes} min of inactivity.")
                        androidx.compose.material3.OutlinedTextField(
                            value = b10UnlockPinInput,
                            onValueChange = {
                                b10UnlockPinInput = it.filter(Char::isDigit).take(8)
                                b10UnlockError = null
                            },
                            label = { Text("4–8 digit PIN") },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        b10UnlockError?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                dismissButton = {
                    val act = context as? Activity
                    if (act != null && batch5Settings.biometricLockEnabled) {
                        TextButton(
                            onClick = {
                                Batch5PrivacyManager.promptBiometricAuth(
                                    activity = act,
                                    onAuthenticated = {
                                        b10UnlockPinInput = ""
                                        b10UnlockError = null
                                        onMarkUserInteraction()
                                        b10Locked = false
                                    },
                                    onError = { err -> b10UnlockError = err }
                                )
                            }
                        ) { Text("Biometric") }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (Batch10SystemManager.verifyPin(b10UnlockPinInput, batch10Settings)) {
                                b10UnlockPinInput = ""
                                b10UnlockError = null
                                onMarkUserInteraction()
                                b10Locked = false
                            } else {
                                b10UnlockError = "Incorrect PIN."
                            }
                        }
                    ) { Text("Unlock") }
                }
            )
        }

        // Add-to-Playlist Picker Dialog
        uiState.addToPlaylistTarget?.let { target ->
            AddToPlaylistDialog(
                targetItem = target,
                playlists = playlists,
                onDismiss = { viewModel.dismissAddToPlaylist() },
                onSelectPlaylist = { id, name ->
                    viewModel.addMediaToPlaylist(id, name, target)
                },
                onCreateAndAdd = { name ->
                    viewModel.createPlaylist(name, target)
                }
            )
        }

        // Zero-Sign-In Community Fake Movie / Channel Report Dialog
        uiState.reportFakeTarget?.let { target ->
            val currentVerification = uiState.cardVerifications[target.id]
                ?: uiState.movieVerificationState.takeIf { it.videoId == target.id }
            CommunityFakeReportDialog(
                item = target,
                appLanguage = safety.appLanguage,
                verificationState = currentVerification,
                alreadyReported = target.id in uiState.reportedFakeVideoIds,
                onDismiss = { viewModel.dismissReportFakeDialog() },
                onSubmitReport = { reason, note, runReAudit ->
                    viewModel.submitCommunityFakeReport(target, reason, note, runReAudit)
                },
                onTriggerReAudit = {
                    viewModel.dismissReportFakeDialog()
                    viewModel.verifyCardMovie(target, forceRefresh = true)
                }
            )
        }

        // Hidden Firebase-Gated Admin App Controller Studio
        if (showHiddenAdminController) {
            HiddenAdminControllerDialog(
                config = controllerConfig,
                repository = adminControllerRepo,
                mediaApiClient = viewModel.mediaApiClient,
                aiAssistantClient = viewModel.freeAiClient,
                liveDebugReport = adminLiveDebugReport,
                isDebugRunning = isAdminDebugRunning,
                onRunLiveDebug = { cfg ->
                    viewModel.runAdminLiveDebugProbe(cfg, adminControllerRepo)
                },
                onFixFeatureIssue = { issueId, cfg, onDone ->
                    viewModel.fixAdminFeatureIssue(issueId, cfg, adminControllerRepo, onDone)
                },
                onAutoFixAllIssues = { cfg, onDone ->
                    viewModel.autoFixAllAdminFeatureIssues(cfg, adminControllerRepo, onDone)
                },
                onFixMirror = { mirrorKey, onDone ->
                    viewModel.fixDegradedMirror(mirrorKey, onDone)
                },
                onConfigUpdated = { updated -> controllerConfig = updated },
                onCustomLogoChanged = { ver -> customLogoVersion = ver },
                onBanListChanged = { banCheckTrigger += 1 },
                onSessionStateChanged = { unlocked -> isAdminSessionUnlocked = unlocked },
                onDismiss = { showHiddenAdminController = false }
            )
        }

        // Dedicated Full-Screen AI Bot Studio Overlay sliding out smoothly like an extra tab from the drawer
        if (showLiveTranslate) {
            LiveTranslationDialog(
                studioState = studioState,
                onSelectSource = { cloudAiViewModel.selectTranslateSource(it) },
                onSelectTarget = { cloudAiViewModel.selectTranslateTarget(it) },
                onSwapLanguages = { cloudAiViewModel.swapTranslateLanguages() },
                onSelectVoice = { cloudAiViewModel.selectTranslateVoice(it) },
                onStart = { cloudAiViewModel.startLiveTranslation() },
                onStop = { cloudAiViewModel.stopLiveTranslation() },
                onSave = { cloudAiViewModel.saveTranslateTranscriptToLocal() },
                onClear = { cloudAiViewModel.clearTranslateTranscripts() },
                onDismiss = {
                    if (studioState.isTranslateActive || studioState.isTranslateConnecting) {
                        cloudAiViewModel.stopLiveTranslation()
                    }
                    showLiveTranslate = false
                }
            )
        }

        AnimatedVisibility(
            visible = isFullScreenAiOpen && features.aiAssistant,
            enter = androidx.compose.animation.slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.9f,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                )
            ) + androidx.compose.animation.fadeIn(
                animationSpec = androidx.compose.animation.core.tween(180)
            ),
            exit = androidx.compose.animation.slideOutHorizontally(
                targetOffsetX = { -it },
                animationSpec = androidx.compose.animation.core.tween(210)
            ) + androidx.compose.animation.fadeOut(
                animationSpec = androidx.compose.animation.core.tween(150)
            )
        ) {
            FullScreenAiBotModal(
                config = aiConfig,
                messages = uiState.aiMessages,
                isLoading = uiState.isAiLoading,
                errorMessage = uiState.aiError,
                memoryProfile = userAiMemory,
                initialDraft = aiPrefillDraft,
                onConsumeDraft = { viewModel.consumeAiPrefillDraft() },
                onClose = { viewModel.closeFullScreenAi() },
                onUpdateConfig = { viewModel.updateAiConfig(it) },
                onTestApiKey = { cb -> viewModel.testAiApiKey(cb) },
                onSendPromptWithMedia = { text, att -> viewModel.sendAiPrompt(text, att) },
                onCancelRequest = { viewModel.cancelAiRequest() },
                onClearChat = { viewModel.clearAiChat() },
                onPlayMedia = { viewModel.playMedia(it, PlaybackMode.MP4) },
                onPlayMediaAudio = { triggerPlayMp3Mode(it) },
                onOpenYouTubeVideoId = { ytId -> viewModel.playYouTubeUrlOrId(ytId) },
                onAddToPlaylist = { viewModel.requestAddToPlaylist(it) },
                onDownloadMedia = { item, fmt -> viewModel.downloadMedia(item, fmt) },
                onAddMemoryFact = { viewModel.addAiMemoryFact(it) },
                onRemoveMemoryFact = { viewModel.removeAiMemoryFact(it) },
                onClearMemory = { viewModel.clearAiMemory() },
                language = safety.appLanguage,
                countryFilter = safety.countryFilter,
                dailyAiChatLimit = dailyAiChatLimit,
                dailyAiUsedCount = dailyAiUsedCount
            )
        }

        // IP / Device Ban Access Restricted Screen (allows 5-tap admin recovery on footer)
        if (clientBanStatus.isBanned && !showHiddenAdminController) {
            var banTaps by remember { mutableStateOf(0) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { }
                    .padding(24.dp)
                    .testTag("client_banned_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.components.AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 64
                    )
                    Text(
                        text = "Access Restricted (${clientBanStatus.banType} Banned)",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = clientBanStatus.reason.ifBlank {
                            "Access from this device or IP address has been restricted by the administrator."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "IP: ${clientBanStatus.ipAddress} • Device: ${clientBanStatus.deviceId.take(18)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                banTaps += 1
                                if (banTaps >= 5) {
                                    banTaps = 0
                                    showHiddenAdminController = true
                                }
                            }
                    )
                }
            }
        }

        // Remote Minimum Supported Version Update Gate (allows 5-tap admin recovery on footer)
        val minSupportedVer = controllerConfig.minSupportedVersion.trim()
        val isVersionBlocked = minSupportedVer.isNotBlank() &&
            AppUpdateService.compareSemver(BuildConfig.VERSION_NAME, minSupportedVer) < 0
        if (isVersionBlocked && !clientBanStatus.isBanned && !controllerConfig.maintenanceMode && !showHiddenAdminController) {
            var updateTaps by remember { mutableStateOf(0) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { }
                    .padding(24.dp)
                    .testTag("min_version_blocked_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.components.AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 64
                    )
                    Text(
                        text = "Update Required",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Installed v${BuildConfig.VERSION_NAME} is below minimum required v$minSupportedVer. Please update from the official Web portal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                updateTaps += 1
                                if (updateTaps >= 5) {
                                    updateTaps = 0
                                    showHiddenAdminController = true
                                }
                            }
                    )
                }
            }
        }

        // Remote Maintenance Screen Overlay (still allows 5-tap admin recovery on footer text)
        if (controllerConfig.maintenanceMode && !showHiddenAdminController) {
            var maintTaps by remember { mutableStateOf(0) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { }
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.components.AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 64
                    )
                    Text(
                        text = controllerConfig.appDisplayName.ifBlank { "TRICK A4IF TUBE" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = com.example.ui.components.parseAdminAccentColor(
                            controllerConfig.accentColorHex,
                            MaterialTheme.colorScheme.primary
                        )
                    )
                    Text(
                        text = controllerConfig.maintenanceMessage.ifBlank {
                            "App is currently under maintenance by ${controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" }}. Please check back shortly."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                maintTaps += 1
                                if (maintTaps >= 5) {
                                    maintTaps = 0
                                    showHiddenAdminController = true
                                }
                            }
                    )
                }
            }
        }

        // Per-Platform Android APK Kill-Switch Gate (allows 5-tap admin recovery on footer)
        if (!androidPlatformControl.enabled && !controllerConfig.maintenanceMode && !clientBanStatus.isBanned && !showHiddenAdminController) {
            var platformTaps by remember { mutableStateOf(0) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { }
                    .padding(24.dp)
                    .testTag("android_platform_disabled_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.ui.components.AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 64
                    )
                    Text(
                        text = "Android App Temporarily Paused",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = androidPlatformControl.bannerMessage.ifBlank {
                            "The Android APK client is currently paused by ${controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" }}. Please check back shortly."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = controllerConfig.promoTeamName.ifBlank { "TRICK A4IF" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                platformTaps += 1
                                if (platformTaps >= 5) {
                                    platformTaps = 0
                                    showHiddenAdminController = true
                                }
                            }
                    )
                }
            }
        }

        // Floating Admin Studio quick-return pill — strictly visible ONLY while a verified Master Admin session is active
        if (isAdminSessionUnlocked && !showHiddenAdminController && !clientBanStatus.isBanned) {
            Surface(
                onClick = { showHiddenAdminController = true },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 14.dp,
                        bottom = if (uiState.currentMedia != null && isMiniPlayerMode) 142.dp else 76.dp
                    )
                    .heightIn(min = 48.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                        RoundedCornerShape(999.dp)
                    )
                    .testTag("admin_session_return_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Return to Admin Studio",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Admin",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Non-blocking Eye Protection Warmth Overlay
        if (safety.eyeWarmth > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EyeWarmthTint.copy(alpha = safety.eyeWarmth.coerceIn(0f, 0.45f)))
            )
        }
    }
}

@Composable
private fun BackgroundAudioBar(
    state: BackgroundPlaybackState,
    onOpenPlayer: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlayer)
            .testTag("background_audio_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Headphones,
                contentDescription = "Open MP3 audio player",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title.ifBlank { "Background Audio" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        state.error != null -> state.error
                        state.isPreparing -> "${state.channel} • Audio active in background"
                        state.isPlaying -> "${state.channel} • Playing in background (tap to open)"
                        else -> "${state.channel} • Paused (tap to open)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.testTag("bg_audio_play_pause_btn")
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause background audio" else "Resume background audio",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("bg_audio_next_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next background track",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            IconButton(
                onClick = onStop,
                modifier = Modifier.testTag("bg_audio_stop_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "Stop background audio",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
private fun TubeTopBar(
    controllerConfig: AppControllerConfig,
    customLogoVersion: Long,
    appDisplayName: String,
    showTopBarLogo: Boolean = true,
    aiEnabled: Boolean = true,
    searchEnabled: Boolean,
    searchQuery: String,
    liveSuggestions: List<String> = emptyList(),
    isFetchingSuggestions: Boolean = false,
    isExploreTab: Boolean,
    durationFilter: DurationFilter,
    searchSort: SearchSortOption,
    countryFilter: CountryFilter = CountryFilter.ALL,
    appLanguage: AppLanguage = AppLanguage.EN,
    verifiedOnly: Boolean = false,
    onSearchChange: (String) -> Unit,
    onSearchFocus: () -> Unit = {},
    onSuggestionSelect: (String) -> Unit = {},
    onSuggestionFill: (String) -> Unit = {},
    onSearchSubmit: () -> Unit,
    onVoiceSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onCountryFilterChange: (CountryFilter) -> Unit = {},
    onOpenFullScreenAi: () -> Unit = {},
    onOpenLiveTranslate: () -> Unit = {},
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    onOpenDrawer: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }

    val activeFilterCount = (if (durationFilter != DurationFilter.ALL) 1 else 0) +
        (if (searchSort != SearchSortOption.MOST_RELEVANT) 1 else 0) +
        (if (countryFilter != CountryFilter.ALL) 1 else 0) +
        (if (verifiedOnly) 1 else 0)

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1280.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("topbar_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("open_drawer_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.cd_open_drawer),
                                    tint = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (activeFilterCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 10.dp, end = 10.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }

                // APK Mode Brand Logo Badge (toggleable Show/Remove from the Top-Right 3-dot menu)
                if (showTopBarLogo && !isSearchFocused) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenDrawer() }
                            .testTag("topbar_brand_logo")
                    ) {
                        AppBrandLogoBadge(
                            config = controllerConfig,
                            logoVersion = customLogoVersion,
                            sizeDp = 30
                        )
                    }
                }

                if (searchEnabled) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                1.dp,
                                if (isSearchFocused || searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = AppStrings.searchPlaceholder(appLanguage),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        isSearchFocused = false
                                        focusManager.clearFocus()
                                        onSearchSubmit()
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { state ->
                                        isSearchFocused = state.isFocused
                                        if (state.isFocused) onSearchFocus()
                                    }
                                    .testTag("search_input")
                            )
                        }

                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = onClearSearch,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("clear_search_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                isSearchFocused = false
                                focusManager.clearFocus()
                                onVoiceSearch()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("voice_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.cd_voice_search),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                isSearchFocused = false
                                focusManager.clearFocus()
                                onSearchSubmit()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("submit_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = appDisplayName.ifBlank { "TRICK A4IF TUBE" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }

                IconButton(
                    onClick = {
                        isSearchFocused = false
                        focusManager.clearFocus()
                        onOpenLiveTranslate()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("topbar_live_translate_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = stringResource(R.string.cd_open_live_translate),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Dedicated TRICK A4IF Smart Studio launcher button
                if (aiEnabled) {
                    IconButton(
                        onClick = {
                            isSearchFocused = false
                            focusManager.clearFocus()
                            onOpenFullScreenAi()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("topbar_fullscreen_ai_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Open TRICK A4IF Smart Studio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Live Country-Locked Search Suggestion Box (opens immediately on Search Focus or Typing)
            AnimatedVisibility(
                visible = searchEnabled && isExploreTab && isSearchFocused && liveSuggestions.isNotEmpty()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("country_suggestion_box")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (searchQuery.isBlank()) Icons.AutoMirrored.Filled.TrendingUp else Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        "${countryFilter.flag} ${countryFilter.label} Trending"
                                    } else if (isFetchingSuggestions) {
                                        "${countryFilter.flag} Updating ${countryFilter.label}…"
                                    } else {
                                        "${countryFilter.flag} ${countryFilter.label} Suggestions"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CountryFilter.entries.forEach { region ->
                                    val selected = countryFilter == region
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onCountryFilterChange(region) }
                                            .testTag("suggest_region_${region.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = "${region.flag} ${if (region == CountryFilter.ALL) "All" else region.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        isSearchFocused = false
                                        focusManager.clearFocus()
                                    },
                                    modifier = Modifier.testTag("close_suggestion_box_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close suggestions",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        liveSuggestions.take(6).forEachIndexed { idx, suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        isSearchFocused = false
                                        focusManager.clearFocus()
                                        onSuggestionSelect(suggestion)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("live_suggestion_item_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (searchQuery.isBlank()) Icons.AutoMirrored.Filled.TrendingUp else Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onSuggestionFill(suggestion) },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("fill_suggestion_item_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NorthWest,
                                        contentDescription = "Fill search query",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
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
}
