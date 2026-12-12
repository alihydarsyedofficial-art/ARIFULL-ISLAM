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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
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
import com.example.security.AntiTamperGuard
import com.example.util.AppStrings
import com.example.ui.components.ActiveDownloadMiniBar
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AppBrandLogoBadge
import com.example.ui.components.CommunityFakeReportDialog
import com.example.ui.components.CountryRegionFilterDropdown
import com.example.ui.components.FullScreenAiBotModal
import com.example.ui.components.HiddenAdminControllerDialog
import com.example.ui.components.OfflineLibraryPane
import com.example.ui.components.PersonalAiBotPane
import com.example.ui.components.PlayerStage
import com.example.ui.components.SlideDrawerContent
import com.example.ui.components.UpNextQueuePane
import com.example.ui.components.VideoFeedGrid
import com.example.ui.theme.EyeWarmthTint
import com.example.ui.theme.TrickA4ifTubeTheme
import com.example.util.ZoneCatalog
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 0: Anti-Tamper, Anti-MT Manager & Anti-Reverse-Engineering Runtime Shield
        AntiTamperGuard.enforceIntegrity(this)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        registerLifecycleReceivers()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val tubeViewModel: TubeViewModel = viewModel()
            val cloudAiViewModel: CloudAiViewModel = viewModel()
            activeTubeViewModel = tubeViewModel
            val safety by tubeViewModel.safetySettings.collectAsStateWithLifecycle()

            LaunchedEffect(safety.sleepGuard) {
                if (safety.sleepGuard) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            TrickA4ifTubeTheme(themeMode = safety.themeMode) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (safety.appLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    TrickA4ifTubeApp(
                        viewModel = tubeViewModel,
                        cloudAiViewModel = cloudAiViewModel,
                        isInPipMode = isInPipModeState.value,
                        pipPlayPauseToggleTick = pipPlayPauseToggleTickState.value,
                        onSyncPipPlayingState = { playing -> syncPipActions(playing) },
                        onEnterSystemPip = { launchSystemPip() }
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
    onSyncPipPlayingState: (Boolean) -> Unit,
    onEnterSystemPip: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val safety by viewModel.safetySettings.collectAsStateWithLifecycle()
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
    val studioState by cloudAiViewModel.studioState.collectAsStateWithLifecycle()
    val cloudChatState by cloudAiViewModel.chatMessagesState.collectAsStateWithLifecycle()
    val cloudCreationsState by cloudAiViewModel.creationsState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showHiddenAdminController by remember { mutableStateOf(false) }
    var announcementDismissed by remember { mutableStateOf(false) }
    val adminControllerRepo = remember(context) { AdminControllerRepository(context.applicationContext) }
    var controllerConfig by remember { mutableStateOf(AppControllerConfig()) }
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
        if (!isAppInForeground || uiState.activeZoneId != "new_movies") return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            if (isAppInForeground && uiState.activeZoneId == "new_movies") {
                viewModel.smartRefreshNewMoviesIfStale()
            }
        }
    }

    LaunchedEffect(adminControllerRepo, banCheckTrigger) {
        val status = adminControllerRepo.checkCurrentClientBan()
        clientBanStatus = status
        if (status.isBanned) {
            viewModel.stopBackgroundPlay()
            viewModel.closePlayer()
            showHiddenAdminController = false
        }
    }

    LaunchedEffect(adminControllerRepo) {
        adminControllerRepo.observeControllerConfig().collect { remoteConfig ->
            controllerConfig = remoteConfig
            if (!appliedRemoteDefaults && remoteConfig.isSyncedFromFirebase) {
                appliedRemoteDefaults = true
                if (remoteConfig.defaultPlaybackMode == "MP3" && remoteConfig.features.mp3Mode) {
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

    val updateScope = androidx.compose.runtime.rememberCoroutineScope()
    val openTrustedUpdateUrl: (String) -> Unit = { rawUrl ->
        val clean = rawUrl.trim()
        val isAdminConfiguredHttps = clean.startsWith("https://") &&
            (clean == controllerConfig.apkDownloadUrl || clean == controllerConfig.exeDownloadUrl)
        if (isAdminConfiguredHttps || AppUpdateService.isTrustedDownloadUrl(clean)) {
            val isApkUrl = clean.substringBefore('?').endsWith(".apk", ignoreCase = true)
            if (isApkUrl) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(
                        context,
                        "Allow 'Install unknown apps' for Trick A4if Tube, then tap Update again.",
                        Toast.LENGTH_LONG
                    ).show()
                    runCatching {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(settingsIntent)
                    }
                } else {
                    Toast.makeText(context, "Downloading APK update…", Toast.LENGTH_SHORT).show()
                    updateScope.launch {
                        val downloadedFile = withContext(Dispatchers.IO) {
                            runCatching {
                                val updatesDir = File(
                                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir,
                                    "updates"
                                ).apply { mkdirs() }
                                val targetFile = File(updatesDir, "trick-a4if-tube-update.apk")
                                val client = OkHttpClient.Builder().followRedirects(true).build()
                                val req = Request.Builder().url(clean).build()
                                client.newCall(req).execute().use { res ->
                                    if (!res.isSuccessful) error("HTTP ${res.code}")
                                    val body = res.body ?: error("Empty APK response")
                                    body.byteStream().use { input ->
                                        FileOutputStream(targetFile).use { output ->
                                            input.copyTo(output)
                                        }
                                    }
                                }
                                targetFile
                            }.getOrNull()
                        }
                        if (downloadedFile != null && downloadedFile.exists() && downloadedFile.length() > 100_000L) {
                            runCatching {
                                val apkUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    downloadedFile
                                )
                                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(installIntent)
                            }.onFailure {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)))
                                }
                            }
                        } else {
                            Toast.makeText(context, "Opening browser download fallback…", Toast.LENGTH_SHORT).show()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)))
                            }.onFailure {
                                Toast.makeText(context, "Could not download or open APK link.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            } else {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
                    context.startActivity(intent)
                }.onFailure {
                    Toast.makeText(context, "Could not open browser for download.", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(context, "Blocked untrusted download link.", Toast.LENGTH_SHORT).show()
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
    var feedScrollToTopNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.currentMedia?.id, uiState.playbackMode) {
        if (uiState.currentMedia == null || uiState.playbackMode != PlaybackMode.MP4) {
            isManualLandscapeFullscreen = false
        }
        isScrollFloatingMini = false
        if (uiState.currentMedia != null) {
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

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    var showSearchFilters by remember { mutableStateOf(false) }

    val importMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importLocalFiles(uris)
        }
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
        customTopicLock
    ) {
        viewModel.getFilteredFeed()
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
        drawerState.isOpen ||
            showSearchFilters ||
            uiState.activeTab != MainTab.EXPLORE ||
            uiState.isSearchActive ||
            uiState.activeZoneId != "explore" ||
            (uiState.currentMedia != null && !isMiniPlayerMode)
        )

    val handleTopBackAction: () -> Unit = {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showSearchFilters -> showSearchFilters = false
            // Minimize to live Floating Mini-Player instead of closing so playback NEVER stops while checking other videos!
            uiState.currentMedia != null && !isMiniPlayerMode -> {
                isScrollFloatingMini = false
                viewModel.setMiniPlayer(true)
            }
            uiState.isSearchActive -> {
                showSearchFilters = false
                viewModel.clearSearch()
            }
            uiState.activeTab != MainTab.EXPLORE -> viewModel.selectTab(MainTab.EXPLORE)
            uiState.activeZoneId != "explore" -> viewModel.selectZone("explore")
        }
    }

    BackHandler(enabled = canNavigateBack) {
        handleTopBackAction()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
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
                    onCloseDrawer = { scope.launch { drawerState.close() } },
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
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onOpenUpdateDownload = openTrustedUpdateUrl,
                    onOpenUpdateDetails = {
                        scope.launch { drawerState.close() }
                        showUpdateDialog = true
                    },
                    onOpenHiddenController = {
                        scope.launch { drawerState.close() }
                        showHiddenAdminController = true
                    }
                )
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 720.dp
                // Cap expanded player to ~50% of screen height so other videos in the feed stay visible & clickable below
                val maxExpandedPlayerHeightDp = (maxHeight * 0.50f).coerceIn(280.dp, 460.dp)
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
                                themeMode = safety.themeMode,
                                faceBlurLabel = safety.faceBlurMode.label,
                                islamicMode = safety.islamicMode,
                                kidsZone = safety.kidsZone,
                                searchEnabled = features.search,
                                searchQuery = uiState.searchQuery,
                                liveSuggestions = uiState.liveSearchSuggestions,
                                isFetchingSuggestions = uiState.isFetchingLiveSuggestions,
                                isExploreTab = uiState.activeTab == MainTab.EXPLORE,
                                showSearchFilters = showSearchFilters,
                                hasUpdateAvailable = features.updateChecker && appUpdateState.isUpdateAvailable,
                                durationFilter = uiState.durationFilter,
                                searchSort = uiState.searchSort,
                                countryFilter = safety.countryFilter,
                                appLanguage = safety.appLanguage,
                                verifiedOnly = safety.verifiedOnly,
                                onSearchChange = { viewModel.updateSearchQuery(it) },
                                onSearchFocus = { viewModel.refreshCountrySuggestions() },
                                onSuggestionSelect = { suggestion ->
                                    keyboardController?.hide()
                                    showSearchFilters = false
                                    viewModel.updateSearchQuery(suggestion)
                                    viewModel.submitSearch()
                                },
                                onSuggestionFill = { suggestion ->
                                    viewModel.updateSearchQuery(suggestion)
                                },
                                onSearchSubmit = {
                                    keyboardController?.hide()
                                    showSearchFilters = false
                                    viewModel.submitSearch()
                                },
                                onVoiceSearch = {
                                    keyboardController?.hide()
                                    showSearchFilters = false
                                    launchVoiceSearch()
                                },
                                onClearSearch = {
                                    showSearchFilters = false
                                    viewModel.clearSearch()
                                },
                                onToggleSearchFilters = { showSearchFilters = !showSearchFilters },
                                onDurationFilterChange = { viewModel.setDurationFilter(it) },
                                onSortChange = { viewModel.setSearchSort(it) },
                                onCountryFilterChange = { viewModel.updateCountryFilter(it) },
                                onAppLanguageChange = { viewModel.updateAppLanguage(it) },
                                onToggleVerifiedOnly = { viewModel.toggleVerifiedOnly() },
                                onResetFilters = { viewModel.resetSearchFilters() },
                                onOpenFullScreenAi = { viewModel.openFullScreenAi() },
                                onToggleShowTopBarLogo = { viewModel.toggleShowTopBarLogo() },
                                onCycleThemeMode = {
                                    val modes = ThemeMode.entries
                                    val next = modes[(modes.indexOf(safety.themeMode) + 1) % modes.size]
                                    viewModel.updateSafety { it.copy(themeMode = next) }
                                },
                                onCycleFaceBlur = { viewModel.cycleFaceBlurMode() },
                                onToggleIslamicMode = {
                                    viewModel.updateSafety { it.copy(islamicMode = !it.islamicMode) }
                                },
                                onToggleKidsZone = {
                                    viewModel.updateSafety { it.copy(kidsZone = !it.kidsZone) }
                                },
                                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                                showBackButton = !drawerState.isOpen && (
                                    uiState.isSearchActive ||
                                        uiState.activeTab != MainTab.EXPLORE ||
                                        uiState.activeZoneId != "explore" ||
                                        (uiState.currentMedia != null && !isMiniPlayerMode)
                                    ),
                                onBackClick = handleTopBackAction,
                                onOpenDrawer = { scope.launch { drawerState.open() } }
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
                                        containerColor = MaterialTheme.colorScheme.surface,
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
                                        if (features.aiAssistant) {
                                            NavigationBarItem(
                                                selected = uiState.activeTab == MainTab.AI_BOT,
                                                onClick = { viewModel.selectTab(MainTab.AI_BOT) },
                                                icon = { Icon(Icons.Filled.SmartToy, contentDescription = null) },
                                                label = { Text(AppStrings.aiBotTab(safety.appLanguage)) },
                                                modifier = Modifier.testTag("nav_tab_ai")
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
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                NavigationRailItem(
                                    selected = uiState.activeTab == MainTab.EXPLORE,
                                    onClick = { viewModel.selectTab(MainTab.EXPLORE) },
                                    icon = { Icon(Icons.Filled.Explore, contentDescription = null) },
                                    label = { Text(AppStrings.exploreTab(safety.appLanguage)) }
                                )
                                if (features.queue) {
                                    NavigationRailItem(
                                        selected = uiState.activeTab == MainTab.QUEUE,
                                        onClick = { viewModel.selectTab(MainTab.QUEUE) },
                                        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                        label = { Text(AppStrings.queueTab(safety.appLanguage)) }
                                    )
                                }
                                if (features.offlineLibrary) {
                                    NavigationRailItem(
                                        selected = uiState.activeTab == MainTab.OFFLINE,
                                        onClick = { viewModel.selectTab(MainTab.OFFLINE) },
                                        icon = { Icon(Icons.Filled.SdStorage, contentDescription = null) },
                                        label = { Text(AppStrings.offlineTab(safety.appLanguage)) }
                                    )
                                }
                                if (features.aiAssistant) {
                                    NavigationRailItem(
                                        selected = uiState.activeTab == MainTab.AI_BOT,
                                        onClick = { viewModel.selectTab(MainTab.AI_BOT) },
                                        icon = { Icon(Icons.Filled.SmartToy, contentDescription = null) },
                                        label = { Text(AppStrings.aiBotTab(safety.appLanguage)) }
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // Live Admin New-Feature Announcement Banner pushed from Firebase
                            AnimatedVisibility(
                                visible = controllerConfig.showCustomAnnouncement &&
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
                                                    Icons.Filled.OpenInNew,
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

                            AnimatedVisibility(
                                visible = features.updateChecker &&
                                    appUpdateState.isUpdateAvailable &&
                                    !appUpdateState.bannerDismissed &&
                                    appUpdateState.manifest != null
                            ) {
                                appUpdateState.manifest?.let { manifest ->
                                    AppUpdateAvailableBanner(
                                        currentVersion = appUpdateState.currentVersion,
                                        latestVersion = manifest.version,
                                        highlightNote = manifest.releaseNotes.firstOrNull(),
                                        mandatory = manifest.mandatory,
                                        onDownloadApk = {
                                            openTrustedUpdateUrl(
                                                controllerConfig.apkDownloadUrl.ifBlank {
                                                    manifest.apkUrl ?: AppUpdateService.DEFAULT_APK_URL
                                                }
                                            )
                                        },
                                        onDownloadExe = {
                                            openTrustedUpdateUrl(
                                                controllerConfig.exeDownloadUrl.ifBlank {
                                                    manifest.exeUrl ?: AppUpdateService.DEFAULT_EXE_URL
                                                }
                                            )
                                        },
                                        onDetails = { showUpdateDialog = true },
                                        onDismiss = { viewModel.dismissUpdateBanner() }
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
                                    feed = filteredFeed,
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
                                        if (uiState.currentMedia == null || isFullBleedOverlay) {
                                            isScrollFloatingMini = false
                                        } else if (scrolledAway && !isScrollFloatingMini && !uiState.isMiniPlayer) {
                                            isScrollFloatingMini = true
                                            lastAutoFloatAtMs = SystemClock.elapsedRealtime()
                                        } else if (
                                            !scrolledAway &&
                                            isScrollFloatingMini &&
                                            !uiState.isMiniPlayer &&
                                            SystemClock.elapsedRealtime() - lastAutoFloatAtMs > 500L
                                        ) {
                                            isScrollFloatingMini = false
                                        }
                                    }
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
                                        onClearHistory = { viewModel.clearWatchHistory() }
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
                                        onPlayCompletedDownload = { viewModel.playMedia(it) }
                                    )
                                }

                                MainTab.AI_BOT -> Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = if (uiState.currentMedia != null && isMiniPlayerMode) 68.dp else 0.dp)
                                ) {
                                    PersonalAiBotPane(
                                        config = aiConfig,
                                        messages = uiState.aiMessages,
                                        isLoading = uiState.isAiLoading,
                                        errorMessage = uiState.aiError,
                                        onUpdateConfig = { viewModel.updateAiConfig(it) },
                                        onTestApiKey = { cb -> viewModel.testAiApiKey(cb) },
                                        onSendPrompt = { viewModel.sendAiPrompt(it) },
                                        onCancelRequest = { viewModel.cancelAiRequest() },
                                        onClearChat = { viewModel.clearAiChat() },
                                        onPlayMedia = { viewModel.playMedia(it) },
                                        onAddToPlaylist = { viewModel.requestAddToPlaylist(it) },
                                        onDownloadMedia = { item, fmt -> viewModel.downloadMedia(item, fmt) },
                                        language = safety.appLanguage,
                                        countryFilter = safety.countryFilter,
                                        memoryProfile = userAiMemory,
                                        onSendPromptWithMedia = { text, att -> viewModel.sendAiPrompt(text, att) },
                                        onOpenFullScreen = { viewModel.openFullScreenAi() },
                                        onOpenYouTubeVideoId = { ytId -> viewModel.playYouTubeUrlOrId(ytId) },
                                        onAddMemoryFact = { viewModel.addAiMemoryFact(it) },
                                        onRemoveMemoryFact = { viewModel.removeAiMemoryFact(it) },
                                        onClearMemory = { viewModel.clearAiMemory() }
                                    )
                                }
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
                                    .fillMaxWidth()
                                    .heightIn(max = maxExpandedPlayerHeightDp)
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
                                    isInPipMode = isInPipMode,
                                    isMiniPlayer = isMiniPlayerMode,
                                    isFullscreenLandscape = !isInPipMode && isActiveLandscapeFullscreen,
                                    directStreamFailed = uiState.directStreamFailedVideoId == activeMedia.id,
                                    isDirectStreamLoading = uiState.isDirectStreamLoading,
                                    autoDubState = uiState.autoDubState,
                                    videoSummaryState = uiState.videoSummaryState,
                                    movieVerificationState = uiState.movieVerificationState,
                                    mirrorProbeStatus = uiState.mirrorProbeStatus,
                                    externalPlayPauseToggleTick = pipPlayPauseToggleTick,
                                    onPlaybackProgress = { posMs, playing ->
                                        viewModel.reportPlaybackProgress(activeMedia.id, posMs, playing)
                                        onSyncPipPlayingState(playing)
                                    },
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
                                    onNext = { viewModel.playNext() },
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

        // App Update Details & Direct APK/EXE Installer Dialog
        if (showUpdateDialog && appUpdateState.manifest != null) {
            AppUpdateDetailsDialog(
                state = appUpdateState,
                onDismiss = { showUpdateDialog = false },
                onDownloadUrl = { url ->
                    openTrustedUpdateUrl(url)
                    showUpdateDialog = false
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
                onConfigUpdated = { updated -> controllerConfig = updated },
                onCustomLogoChanged = { ver -> customLogoVersion = ver },
                onBanListChanged = { banCheckTrigger += 1 },
                onDismiss = { showHiddenAdminController = false }
            )
        }

        // Dedicated Full-Screen AI Bot Studio Overlay (Unlimited Chat + Photo/Video Upload + Self-Training Memory)
        if (isFullScreenAiOpen && features.aiAssistant) {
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
private fun AppUpdateAvailableBanner(
    currentVersion: String,
    latestVersion: String,
    highlightNote: String?,
    mandatory: Boolean,
    onDownloadApk: () -> Unit,
    onDownloadExe: () -> Unit,
    onDetails: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("app_update_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update v$latestVersion Available",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = highlightNote?.takeIf { it.isNotBlank() }
                            ?: "Installed v$currentVersion • Official GitHub Release",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!mandatory) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("banner_update_dismiss_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss update notice",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDetails,
                    modifier = Modifier.testTag("banner_update_details_btn")
                ) {
                    Text("What's New", fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Installers available on Web",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun AppUpdateDetailsDialog(
    state: AppUpdateState,
    onDismiss: () -> Unit,
    onDownloadUrl: (String) -> Unit
) {
    val manifest = state.manifest ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (state.isUpdateAvailable) "Update v${manifest.version} Available"
                else "${manifest.appName} v${manifest.version}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Installed: v${state.currentVersion} (build ${state.currentVersionCode}) • Latest: v${manifest.version}" +
                        if (manifest.releaseDate.isNotBlank()) " • ${manifest.releaseDate}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (manifest.releaseNotes.isNotEmpty()) {
                    Text(
                        text = "What's New:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    manifest.releaseNotes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Text(
                    text = "Android APK and Windows EXE installers are provided on the official Web version.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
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
        color = MaterialTheme.colorScheme.tertiaryContainer,
        tonalElevation = 6.dp,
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
                        state.isPreparing -> "Connecting audio stream…"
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
    themeMode: ThemeMode = ThemeMode.OLED,
    faceBlurLabel: String = "Blur Off",
    islamicMode: Boolean = false,
    kidsZone: Boolean = false,
    searchEnabled: Boolean,
    searchQuery: String,
    liveSuggestions: List<String> = emptyList(),
    isFetchingSuggestions: Boolean = false,
    isExploreTab: Boolean,
    showSearchFilters: Boolean,
    hasUpdateAvailable: Boolean,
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
    onToggleSearchFilters: () -> Unit,
    onDurationFilterChange: (DurationFilter) -> Unit,
    onSortChange: (SearchSortOption) -> Unit,
    onCountryFilterChange: (CountryFilter) -> Unit = {},
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    onToggleVerifiedOnly: () -> Unit = {},
    onResetFilters: () -> Unit,
    onOpenFullScreenAi: () -> Unit = {},
    onToggleShowTopBarLogo: () -> Unit = {},
    onCycleThemeMode: () -> Unit = {},
    onCycleFaceBlur: () -> Unit = {},
    onToggleIslamicMode: () -> Unit = {},
    onToggleKidsZone: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    onOpenDrawer: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }
    var topBarMenuExpanded by remember { mutableStateOf(false) }

    val activeFilterCount = (if (durationFilter != DurationFilter.ALL) 1 else 0) +
        (if (searchSort != SearchSortOption.MOST_RELEVANT) 1 else 0) +
        (if (countryFilter != CountryFilter.ALL) 1 else 0) +
        (if (verifiedOnly) 1 else 0)

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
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
                            .width(38.dp)
                            .height(48.dp)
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
                        modifier = Modifier
                            .width(38.dp)
                            .height(48.dp),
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
                                contentDescription = if (hasUpdateAvailable) {
                                    "${stringResource(R.string.cd_open_drawer)} (Update available)"
                                } else {
                                    stringResource(R.string.cd_open_drawer)
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (hasUpdateAvailable) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 6.dp)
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
                            .padding(start = 12.dp, end = 4.dp),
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

                // Dedicated Full-Screen AI Bot Studio launcher button (one tap -> Full-Screen AI)
                if (aiEnabled) {
                    IconButton(
                        onClick = {
                            isSearchFocused = false
                            focusManager.clearFocus()
                            onOpenFullScreenAi()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .testTag("topbar_fullscreen_ai_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Open Full-Screen AI Bot Studio",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Proper APK Top-Right 3-Dot (⋮) Advanced Overflow Menu visible across ALL tabs
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { topBarMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("topbar_more_menu_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More app controls and filters",
                            tint = if (showSearchFilters || activeFilterCount > 0 || topBarMenuExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (activeFilterCount > 0 || hasUpdateAvailable) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }

                    DropdownMenu(
                        expanded = topBarMenuExpanded,
                        onDismissRequest = { topBarMenuExpanded = false }
                    ) {
                        if (aiEnabled) {
                            DropdownMenuItem(
                                text = { Text("Full-Screen AI Studio (Photo/Video)") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    topBarMenuExpanded = false
                                    onOpenFullScreenAi()
                                }
                            )
                        }
                        if (isExploreTab && searchEnabled) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (showSearchFilters) "Hide Search & Country Filters"
                                        else "Search & Country Filters${if (activeFilterCount > 0) " ($activeFilterCount)" else ""}"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null) },
                                onClick = {
                                    topBarMenuExpanded = false
                                    onToggleSearchFilters()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (showTopBarLogo) "Remove Top-Bar Logo" else "Show Top-Bar Logo") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (showTopBarLogo) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                topBarMenuExpanded = false
                                onToggleShowTopBarLogo()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Theme: ${themeMode.label}") },
                            leadingIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onCycleThemeMode()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Face Blur: $faceBlurLabel") },
                            leadingIcon = { Icon(Icons.Filled.BlurOn, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onCycleFaceBlur()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (islamicMode) "Islamic Safe Mode: ON" else "Islamic Safe Mode: OFF") },
                            leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onToggleIslamicMode()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (kidsZone) "Kids Zone: ON" else "Kids Zone: OFF") },
                            leadingIcon = { Icon(Icons.Filled.ChildCare, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onToggleKidsZone()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if (hasUpdateAvailable) "App Update Available!" else "Check APK Updates") },
                            leadingIcon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onCheckForUpdates()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Open All Controls & Zones") },
                            leadingIcon = { Icon(Icons.Filled.Menu, contentDescription = null) },
                            onClick = {
                                topBarMenuExpanded = false
                                onOpenDrawer()
                            }
                        )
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
                                    imageVector = if (searchQuery.isBlank()) Icons.Filled.TrendingUp else Icons.Filled.Search,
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
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("close_suggestion_box_btn")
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
                                    imageVector = if (searchQuery.isBlank()) Icons.Filled.TrendingUp else Icons.Filled.Search,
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

            // Smooth Top Slide-Down Filters Panel (Country/Region, Verified & Language, Duration, Sort)
            AnimatedVisibility(
                visible = searchEnabled && isExploreTab && showSearchFilters,
                enter = slideInVertically(initialOffsetY = { -it / 2 }) +
                    expandVertically(expandFrom = Alignment.Top) +
                    fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it / 2 }) +
                    shrinkVertically(shrinkTowards = Alignment.Top) +
                    fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("advanced_search_filters"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Section 1: Country / Region Lock + Reset + Collapse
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
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = AppStrings.regionLabel(appLanguage),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (activeFilterCount > 0) {
                                TextButton(
                                    onClick = onResetFilters,
                                    modifier = Modifier.testTag("reset_search_filters_btn")
                                ) {
                                    Text("Reset ($activeFilterCount)", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(
                                onClick = onToggleSearchFilters,
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("collapse_search_filters_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Hide filters",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CountryRegionFilterDropdown(
                            selectedCountry = countryFilter,
                            appLanguage = appLanguage,
                            onSelectCountry = onCountryFilterChange,
                            testTagPrefix = "topbar"
                        )
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "verified_only_chip") {
                                FilterChip(
                                    selected = verifiedOnly,
                                    onClick = onToggleVerifiedOnly,
                                    label = {
                                        Text(
                                            "✓ ${AppStrings.verifiedOnlyLabel(appLanguage)}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("topbar_verified_only_chip")
                                )
                            }
                            items(AppLanguage.entries, key = { "l_${it.code}" }) { lang ->
                                FilterChip(
                                    selected = appLanguage == lang,
                                    onClick = { onAppLanguageChange(lang) },
                                    label = {
                                        Text(lang.nativeLabel, style = MaterialTheme.typography.labelSmall)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onTertiary
                                    ),
                                    modifier = Modifier.testTag("topbar_lang_${lang.code}")
                                )
                            }
                        }
                    }

                    // Section 2: Duration
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Duration",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DurationFilter.entries) { filter ->
                            FilterChip(
                                selected = durationFilter == filter,
                                onClick = { onDurationFilterChange(filter) },
                                label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("duration_filter_${filter.name.lowercase()}")
                            )
                        }
                    }

                    // Section 3: Sort By
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sort,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Sort By",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SearchSortOption.entries) { sort ->
                            FilterChip(
                                selected = searchSort == sort,
                                onClick = { onSortChange(sort) },
                                label = { Text(sort.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("sort_filter_${sort.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}
