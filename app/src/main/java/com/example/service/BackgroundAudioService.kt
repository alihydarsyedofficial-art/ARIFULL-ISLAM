package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BackgroundPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicLong

enum class BackgroundAudioEvent {
    COMPLETED,
    NEXT,
    PREVIOUS
}

object BackgroundAudioController {
    private val _state = MutableStateFlow(BackgroundPlaybackState())
    val state: StateFlow<BackgroundPlaybackState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<BackgroundAudioEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BackgroundAudioEvent> = _events.asSharedFlow()

    fun update(transform: (BackgroundPlaybackState) -> BackgroundPlaybackState) {
        _state.value = transform(_state.value)
    }

    internal fun emitEvent(event: BackgroundAudioEvent) {
        _events.tryEmit(event)
    }

    fun start(
        context: Context,
        title: String,
        channel: String,
        sourceUrlOrPath: String,
        userAgent: String? = null,
        mediaId: String = "",
        fallbackUrls: List<String> = emptyList(),
        fallbackUserAgents: List<String> = emptyList(),
        startPositionMs: Long = 0L,
        playbackSpeed: Float = 1.0f
    ) {
        val urls = ArrayList<String>().apply {
            if (sourceUrlOrPath.isNotBlank()) add(sourceUrlOrPath)
            fallbackUrls.forEach { u -> if (u.isNotBlank() && !contains(u)) add(u) }
        }
        val uas = ArrayList<String>().apply {
            if (sourceUrlOrPath.isNotBlank()) add(userAgent.orEmpty())
            fallbackUrls.forEachIndexed { idx, u ->
                if (u.isNotBlank() && u != sourceUrlOrPath) {
                    add(fallbackUserAgents.getOrNull(idx).orEmpty())
                }
            }
        }
        val safePos = startPositionMs.coerceAtLeast(0L)
        val intent = Intent(context, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_PLAY
            putExtra(BackgroundAudioService.EXTRA_MEDIA_ID, mediaId)
            putExtra(BackgroundAudioService.EXTRA_TITLE, title)
            putExtra(BackgroundAudioService.EXTRA_CHANNEL, channel)
            putExtra(BackgroundAudioService.EXTRA_SOURCE, sourceUrlOrPath)
            putExtra(BackgroundAudioService.EXTRA_USER_AGENT, userAgent.orEmpty())
            putStringArrayListExtra(BackgroundAudioService.EXTRA_CANDIDATE_URLS, urls)
            putStringArrayListExtra(BackgroundAudioService.EXTRA_CANDIDATE_UAS, uas)
            putExtra(BackgroundAudioService.EXTRA_START_POSITION_MS, safePos)
            putExtra(BackgroundAudioService.EXTRA_PLAYBACK_SPEED, playbackSpeed.coerceIn(0.5f, 2.0f))
        }
        _state.value = BackgroundPlaybackState(
            isActive = true,
            isPlaying = false,
            isPreparing = true,
            mediaId = mediaId,
            title = title,
            channel = channel,
            positionMs = safePos,
            durationMs = _state.value.takeIf { it.mediaId == mediaId }?.durationMs ?: 0L,
            error = null
        )
        startForegroundSafe(context, intent)
    }

    fun setSpeed(context: Context, playbackSpeed: Float) {
        if (!_state.value.isActive && !_state.value.isPreparing) return
        val intent = Intent(context, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_SET_SPEED
            putExtra(BackgroundAudioService.EXTRA_PLAYBACK_SPEED, playbackSpeed.coerceIn(0.5f, 2.0f))
        }
        startCommandSafe(context, intent)
    }

    fun togglePlayPause(context: Context) {
        val intent = Intent(context, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_TOGGLE
        }
        startCommandSafe(context, intent)
    }

    fun seekTo(context: Context, positionMs: Long) {
        val intent = Intent(context, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_SEEK
            putExtra(BackgroundAudioService.EXTRA_START_POSITION_MS, positionMs.coerceAtLeast(0L))
        }
        startCommandSafe(context, intent)
    }

    fun stop(context: Context) {
        if (!_state.value.isActive && !_state.value.isPreparing) {
            _state.value = BackgroundPlaybackState()
            return
        }
        val intent = Intent(context, BackgroundAudioService::class.java).apply {
            action = BackgroundAudioService.ACTION_STOP
        }
        runCatching { context.stopService(intent) }
        _state.value = BackgroundPlaybackState()
    }

    private fun startForegroundSafe(context: Context, intent: Intent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private fun startCommandSafe(context: Context, intent: Intent) {
        runCatching {
            context.startService(intent)
        }.onFailure {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.startForegroundService(intent) }
            }
        }
    }
}

class BackgroundAudioService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var currentMediaId: String = ""
    private var currentTitle: String = "TRICK A4IF TUBE"
    private var currentChannel: String = "Background Audio"
    private var candidateUrls: List<String> = emptyList()
    private var candidateUas: List<String> = emptyList()
    private var currentCandidateIndex: Int = 0
    private var pendingStartPositionMs: Long = 0L
    private var currentPlaybackSpeed: Float = 1.0f
    private var resumeOnFocusGain: Boolean = false
    private var userPausedManually: Boolean = false
    private var noisyReceiverRegistered: Boolean = false
    private var isForegroundActive: Boolean = false
    private var stopPreservingError: Boolean = false
    private var activePrepareTimeoutRunnable: Runnable? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preloadHttpClient by lazy { AudioStreamPreloader.createDefaultClient() }
    private val streamingHttpClient by lazy { AudioStreamPreloader.createStreamingClient() }
    private val playbackSessionCounter = AtomicLong(0L)
    private var activePreloadJob: Job? = null
    private var activeDataSource: PrebufferedHttpMediaDataSource? = null
    private var lastKnownPositionMs: Long = 0L
    private var lastKnownDurationMs: Long = 0L

    private fun isCurrentSession(sessionToken: Long): Boolean =
        sessionToken == playbackSessionCounter.get()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressTicker = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        val rawPos = mp.currentPosition.toLong().coerceAtLeast(0L)
                        val dur = mp.duration.toLong().coerceAtLeast(0L)
                        if (dur > 0L) lastKnownDurationMs = dur
                        val safePos = if (
                            lastKnownPositionMs > 2_000L &&
                            rawPos < lastKnownPositionMs - 2_000L &&
                            !userPausedManually
                        ) {
                            lastKnownPositionMs
                        } else {
                            rawPos
                        }
                        if (safePos > 0L) lastKnownPositionMs = safePos
                        BackgroundAudioController.update {
                            it.copy(positionMs = safePos, durationMs = dur, isPlaying = true)
                        }
                        updateMediaSessionState(PlaybackState.STATE_PLAYING, safePos)
                    }
                }
            }
            if (mediaPlayer != null) {
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausePlaybackInternal(releaseFocus = false, manual = true)
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }
                if (resumeOnFocusGain && !userPausedManually) {
                    resumeOnFocusGain = false
                    resumePlaybackInternal()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                pausePlaybackInternal(releaseFocus = true, manual = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
                resumeOnFocusGain = wasPlaying && !userPausedManually
                if (wasPlaying) pausePlaybackInternal(releaseFocus = false, manual = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { mediaPlayer?.setVolume(0.25f, 0.25f) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AndroidAudioBufferLogger.attachContext(applicationContext)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureChannel()
        initMediaSession()
        initLocks()
        registerNoisyReceiver()
    }

    private fun initLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrickA4ifTube::BgAudioWakeLock")?.apply {
            setReferenceCounted(false)
        }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = runCatching {
            wm?.createWifiLock(wifiMode, "TrickA4ifTube::BgAudioWifiLock")?.apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(6L * 60L * 60L * 1000L)
            }
        }
        runCatching {
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    private fun initMediaSession() {
        val session = MediaSession(this, "TrickA4ifTubeMediaSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    userPausedManually = false
                    resumePlaybackInternal()
                }

                override fun onPause() {
                    pausePlaybackInternal(releaseFocus = false, manual = true)
                }

                override fun onStop() {
                    stopServiceCompletely()
                }

                override fun onSkipToNext() {
                    BackgroundAudioController.emitEvent(BackgroundAudioEvent.NEXT)
                }

                override fun onSkipToPrevious() {
                    BackgroundAudioController.emitEvent(BackgroundAudioEvent.PREVIOUS)
                }

                override fun onSeekTo(pos: Long) {
                    seekInternal(pos)
                }
            })
            isActive = true
        }
        mediaSession = session
    }

    private fun updateMediaSessionMetadata(durationMs: Long = 0L) {
        val meta = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, currentChannel)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "TRICK A4IF TUBE")
            .apply {
                if (durationMs > 0L) {
                    putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                }
            }
            .build()
        mediaSession?.setMetadata(meta)
    }

    private fun updateMediaSessionState(state: Int, positionMs: Long = 0L) {
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO
        val speed = if (state == PlaybackState.STATE_PLAYING) currentPlaybackSpeed else 0f
        val playbackState = PlaybackState.Builder()
            .setActions(actions)
            .setState(state, positionMs.coerceAtLeast(0L), speed)
            .build()
        mediaSession?.setPlaybackState(playbackState)
    }

    private fun applySpeedToPlayer(mp: MediaPlayer) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = mp.playbackParams
                params.speed = currentPlaybackSpeed.coerceIn(0.5f, 2.0f)
                mp.playbackParams = params
            }
        }
    }

    private fun cancelPrepareTimeout() {
        activePrepareTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        activePrepareTimeoutRunnable = null
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(audioFocusListener) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                stopPreservingError = false
                userPausedManually = false
                resumeOnFocusGain = false
                currentMediaId = intent.getStringExtra(EXTRA_MEDIA_ID).orEmpty()
                currentTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "TRICK A4IF TUBE" }
                currentChannel = intent.getStringExtra(EXTRA_CHANNEL).orEmpty().ifBlank { "Background Audio" }
                pendingStartPositionMs = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L).coerceAtLeast(0L)
                currentPlaybackSpeed = intent.getFloatExtra(EXTRA_PLAYBACK_SPEED, currentPlaybackSpeed).coerceIn(0.5f, 2.0f)

                val extraUrls = intent.getStringArrayListExtra(EXTRA_CANDIDATE_URLS)
                val extraUas = intent.getStringArrayListExtra(EXTRA_CANDIDATE_UAS)
                val singleSource = intent.getStringExtra(EXTRA_SOURCE).orEmpty()
                val singleUa = intent.getStringExtra(EXTRA_USER_AGENT).orEmpty()

                candidateUrls = if (!extraUrls.isNullOrEmpty()) {
                    extraUrls.filter { it.isNotBlank() }
                } else if (singleSource.isNotBlank()) {
                    listOf(singleSource)
                } else {
                    emptyList()
                }
                candidateUas = if (!extraUas.isNullOrEmpty()) {
                    extraUas
                } else {
                    listOf(singleUa)
                }
                currentCandidateIndex = 0

                if (candidateUrls.isEmpty()) {
                    BackgroundAudioController.update {
                        BackgroundPlaybackState(
                            isActive = false,
                            isPlaying = false,
                            isPreparing = false,
                            mediaId = currentMediaId,
                            title = currentTitle,
                            channel = currentChannel,
                            error = "Audio stream unavailable for background play."
                        )
                    }
                    stopServiceCompletely(preserveError = true)
                    return START_NOT_STICKY
                }

                lastKnownPositionMs = pendingStartPositionMs
                lastKnownDurationMs = 0L
                updateMediaSessionMetadata()
                updateMediaSessionState(PlaybackState.STATE_BUFFERING, pendingStartPositionMs)
                promoteForeground(isPlaying = false, status = "Connecting background audio…")
                acquireLocks()
                playCandidateAt(0)
            }

            ACTION_TOGGLE -> {
                val mp = mediaPlayer
                if (mp != null) {
                    val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                    if (playing) {
                        pausePlaybackInternal(releaseFocus = false, manual = true)
                    } else {
                        userPausedManually = false
                        resumePlaybackInternal()
                    }
                }
            }

            ACTION_SET_SPEED -> {
                currentPlaybackSpeed = intent.getFloatExtra(EXTRA_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 2.0f)
                val mp = mediaPlayer
                if (mp != null) {
                    applySpeedToPlayer(mp)
                    val pos = runCatching { mp.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(lastKnownPositionMs)
                    val st = if (runCatching { mp.isPlaying }.getOrDefault(false)) {
                        PlaybackState.STATE_PLAYING
                    } else {
                        PlaybackState.STATE_PAUSED
                    }
                    updateMediaSessionState(st, pos)
                }
            }

            ACTION_NEXT -> {
                BackgroundAudioController.emitEvent(BackgroundAudioEvent.NEXT)
            }

            ACTION_PREV -> {
                BackgroundAudioController.emitEvent(BackgroundAudioEvent.PREVIOUS)
            }

            ACTION_SEEK -> {
                val targetMs = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L)
                seekInternal(targetMs)
            }

            ACTION_STOP -> {
                stopServiceCompletely(preserveError = false)
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun playCandidateAt(index: Int) {
        if (index !in candidateUrls.indices) {
            releaseLocks()
            abandonAudioFocus()
            updateMediaSessionState(PlaybackState.STATE_ERROR)
            BackgroundAudioController.update {
                BackgroundPlaybackState(
                    isActive = false,
                    isPlaying = false,
                    isPreparing = false,
                    mediaId = currentMediaId,
                    title = currentTitle,
                    channel = currentChannel,
                    positionMs = lastKnownPositionMs,
                    durationMs = lastKnownDurationMs,
                    error = "All background audio streams failed. Tap Play to retry or switch to MP4."
                )
            }
            stopServiceCompletely(preserveError = true)
            return
        }

        currentCandidateIndex = index
        val source = candidateUrls[index]
        val userAgent = candidateUas.getOrNull(index).orEmpty()
        val sessionToken = playbackSessionCounter.incrementAndGet()

        releasePlayerOnly()
        acquireLocks()

        BackgroundAudioController.update {
            BackgroundPlaybackState(
                isActive = true,
                isPlaying = false,
                isPreparing = true,
                mediaId = currentMediaId,
                title = currentTitle,
                channel = currentChannel,
                positionMs = pendingStartPositionMs,
                durationMs = lastKnownDurationMs,
                error = null
            )
        }
        updateMediaSessionState(PlaybackState.STATE_BUFFERING, pendingStartPositionMs)

        val localFile = File(source)
        if (localFile.exists() && localFile.isFile) {
            prepareMediaPlayerWithSource(
                sessionToken = sessionToken,
                source = source,
                userAgent = userAgent,
                localFile = localFile,
                prebufferedDataSource = null
            )
            return
        }

        activePreloadJob = serviceScope.launch {
            val preload = AudioStreamPreloader.preloadHead(
                client = preloadHttpClient,
                url = source,
                userAgent = userAgent,
                preloadBytes = AudioStreamPreloader.PRELOAD_BUFFER_BYTES,
                mediaId = currentMediaId
            )
            if (!isCurrentSession(sessionToken)) return@launch

            if (!preload.ok || preload.rejected) {
                mainHandler.post {
                    if (!isCurrentSession(sessionToken)) return@post
                    val nextIdx = currentCandidateIndex + 1
                    if (nextIdx < candidateUrls.size) {
                        updateNotification(
                            isPlaying = false,
                            status = "Switching audio mirror (${nextIdx + 1}/${candidateUrls.size})…"
                        )
                    }
                    playCandidateAt(nextIdx)
                }
                return@launch
            }

            val dataSource = if (
                preload.ok &&
                preload.headBytes.isNotEmpty() &&
                preload.totalSize > 0L &&
                preload.supportsRanges
            ) {
                PrebufferedHttpMediaDataSource(
                    client = preloadHttpClient,
                    url = source,
                    userAgent = userAgent,
                    headBytes = preload.headBytes,
                    totalLength = preload.totalSize,
                    mediaId = currentMediaId,
                    streamClient = streamingHttpClient
                )
            } else {
                null
            }

            mainHandler.post {
                if (!isCurrentSession(sessionToken)) {
                    runCatching { dataSource?.close() }
                    return@post
                }
                prepareMediaPlayerWithSource(
                    sessionToken = sessionToken,
                    source = source,
                    userAgent = userAgent,
                    localFile = null,
                    prebufferedDataSource = dataSource
                )
            }
        }
    }

    private fun prepareMediaPlayerWithSource(
        sessionToken: Long,
        source: String,
        userAgent: String,
        localFile: File?,
        prebufferedDataSource: PrebufferedHttpMediaDataSource?
    ) {
        if (!isCurrentSession(sessionToken)) {
            runCatching { prebufferedDataSource?.close() }
            return
        }
        activeDataSource = prebufferedDataSource

        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            setOnPreparedListener { ready ->
                if (!isCurrentSession(sessionToken) || ready !== mediaPlayer) return@setOnPreparedListener
                cancelPrepareTimeout()
                requestAudioFocus()
                val seekTargetMs = pendingStartPositionMs
                pendingStartPositionMs = 0L
                val dur = runCatching { ready.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
                if (dur > 0L) lastKnownDurationMs = dur
                if (seekTargetMs > 1000L && (dur <= 0L || seekTargetMs < dur - 500L)) {
                    runCatching { ready.seekTo(seekTargetMs.toInt()) }
                    lastKnownPositionMs = seekTargetMs
                }
                if (currentPlaybackSpeed != 1.0f) {
                    applySpeedToPlayer(ready)
                }
                if (userPausedManually) {
                    val pos = lastKnownPositionMs.coerceAtLeast(0L)
                    updateMediaSessionMetadata(dur)
                    updateMediaSessionState(PlaybackState.STATE_PAUSED, pos)
                    BackgroundAudioController.update {
                        it.copy(
                            isActive = true,
                            isPlaying = false,
                            isPreparing = false,
                            positionMs = pos,
                            durationMs = dur,
                            error = null
                        )
                    }
                    updateNotification(isPlaying = false, status = "$currentChannel • Paused")
                    return@setOnPreparedListener
                }
                ready.start()
                val pos = maxOf(
                    lastKnownPositionMs,
                    runCatching { ready.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
                )
                lastKnownPositionMs = pos
                updateMediaSessionMetadata(dur)
                updateMediaSessionState(PlaybackState.STATE_PLAYING, pos)
                BackgroundAudioController.update {
                    it.copy(
                        isActive = true,
                        isPlaying = true,
                        isPreparing = false,
                        positionMs = pos,
                        durationMs = dur,
                        error = null
                    )
                }
                promoteForeground(isPlaying = true)
                startProgressTicker()
            }
            setOnCompletionListener { mpDone ->
                if (!isCurrentSession(sessionToken) || mpDone !== mediaPlayer) return@setOnCompletionListener
                cancelPrepareTimeout()
                stopProgressTicker()
                val livePos = maxOf(
                    lastKnownPositionMs,
                    runCatching { mpDone.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L),
                    BackgroundAudioController.state.value.positionMs
                )
                val dur = maxOf(
                    lastKnownDurationMs,
                    runCatching { mpDone.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L),
                    BackgroundAudioController.state.value.durationMs
                )
                val nextIdx = currentCandidateIndex + 1
                if (dur > 15_000L && livePos in 2_000L..(dur - 4_500L) && nextIdx < candidateUrls.size) {
                    pendingStartPositionMs = livePos
                    lastKnownPositionMs = livePos
                    updateNotification(
                        isPlaying = false,
                        status = "Resuming at ${livePos / 1000}s on backup mirror (${nextIdx + 1}/${candidateUrls.size})…"
                    )
                    mainHandler.post {
                        if (isCurrentSession(sessionToken)) playCandidateAt(nextIdx)
                    }
                    return@setOnCompletionListener
                }
                lastKnownPositionMs = 0L
                updateMediaSessionState(PlaybackState.STATE_PAUSED, dur)
                BackgroundAudioController.update {
                    it.copy(isActive = true, isPlaying = false, isPreparing = false, positionMs = dur)
                }
                updateNotification(isPlaying = false, status = "Track finished • Loading next…")
                BackgroundAudioController.emitEvent(BackgroundAudioEvent.COMPLETED)
            }
            setOnErrorListener { mpErr, what, extra ->
                if (!isCurrentSession(sessionToken) || mpErr !== mediaPlayer) return@setOnErrorListener true
                cancelPrepareTimeout()
                stopProgressTicker()
                val resumePos = maxOf(
                    pendingStartPositionMs,
                    lastKnownPositionMs,
                    runCatching { mpErr.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L),
                    BackgroundAudioController.state.value.positionMs
                )
                val nextIdx = currentCandidateIndex + 1
                if (nextIdx < candidateUrls.size) {
                    pendingStartPositionMs = resumePos
                    lastKnownPositionMs = resumePos
                    updateNotification(
                        isPlaying = false,
                        status = "Switching audio mirror (${nextIdx + 1}/${candidateUrls.size})…"
                    )
                    mainHandler.post {
                        if (isCurrentSession(sessionToken)) playCandidateAt(nextIdx)
                    }
                } else {
                    releaseLocks()
                    abandonAudioFocus()
                    updateMediaSessionState(PlaybackState.STATE_ERROR)
                    BackgroundAudioController.update {
                        BackgroundPlaybackState(
                            isActive = false,
                            isPlaying = false,
                            isPreparing = false,
                            mediaId = currentMediaId,
                            title = currentTitle,
                            channel = currentChannel,
                            positionMs = resumePos,
                            durationMs = lastKnownDurationMs,
                            error = "Background audio stream error ($what/$extra). Tap Play to retry."
                        )
                    }
                    stopServiceCompletely(preserveError = true)
                }
                true
            }
        }
        mediaPlayer = mp

        val timeoutTask = Runnable {
            if (!isCurrentSession(sessionToken) || mp !== mediaPlayer) return@Runnable
            val resumePos = maxOf(
                pendingStartPositionMs,
                lastKnownPositionMs,
                BackgroundAudioController.state.value.positionMs
            )
            val nextIdx = currentCandidateIndex + 1
            if (nextIdx < candidateUrls.size) {
                pendingStartPositionMs = resumePos
                lastKnownPositionMs = resumePos
                updateNotification(
                    isPlaying = false,
                    status = "Audio source timed out • Switching mirror (${nextIdx + 1}/${candidateUrls.size})…"
                )
                playCandidateAt(nextIdx)
            } else {
                releaseLocks()
                abandonAudioFocus()
                updateMediaSessionState(PlaybackState.STATE_ERROR)
                BackgroundAudioController.update {
                    BackgroundPlaybackState(
                        isActive = false,
                        isPlaying = false,
                        isPreparing = false,
                        mediaId = currentMediaId,
                        title = currentTitle,
                        channel = currentChannel,
                        positionMs = resumePos,
                        durationMs = lastKnownDurationMs,
                        error = "Audio connection timed out. Tap Retry or switch to MP4."
                    )
                }
                stopServiceCompletely(preserveError = true)
            }
        }
        activePrepareTimeoutRunnable = timeoutTask
        mainHandler.postDelayed(timeoutTask, PREPARE_TIMEOUT_MS)

        runCatching {
            when {
                localFile != null && localFile.exists() && localFile.isFile -> {
                    FileInputStream(localFile).use { fis ->
                        mp.setDataSource(fis.fd)
                    }
                }
                prebufferedDataSource != null -> {
                    mp.setDataSource(prebufferedDataSource)
                    prebufferedDataSource.startInitialPrefetch()
                }
                else -> {
                    val headers = HashMap<String, String>()
                    headers["Accept"] = "*/*"
                    if (userAgent.isNotBlank()) {
                        headers["User-Agent"] = userAgent
                    }
                    mp.setDataSource(applicationContext, Uri.parse(source), headers)
                }
            }
            mp.prepareAsync()
        }.onFailure {
            if (!isCurrentSession(sessionToken)) return@onFailure
            cancelPrepareTimeout()
            val resumePos = maxOf(
                pendingStartPositionMs,
                lastKnownPositionMs,
                BackgroundAudioController.state.value.positionMs
            )
            val nextIdx = currentCandidateIndex + 1
            if (nextIdx < candidateUrls.size) {
                pendingStartPositionMs = resumePos
                lastKnownPositionMs = resumePos
                mainHandler.post {
                    if (isCurrentSession(sessionToken)) playCandidateAt(nextIdx)
                }
            } else {
                BackgroundAudioController.update {
                    BackgroundPlaybackState(
                        isActive = false,
                        isPlaying = false,
                        isPreparing = false,
                        mediaId = currentMediaId,
                        title = currentTitle,
                        channel = currentChannel,
                        positionMs = resumePos,
                        durationMs = lastKnownDurationMs,
                        error = "Could not start background audio. Tap Play to retry."
                    )
                }
                stopServiceCompletely(preserveError = true)
            }
        }
    }

    private fun resumePlaybackInternal() {
        val mp = mediaPlayer ?: return
        runCatching {
            userPausedManually = false
            requestAudioFocus()
            acquireLocks()
            mp.setVolume(1.0f, 1.0f)
            if (currentPlaybackSpeed != 1.0f) {
                applySpeedToPlayer(mp)
            }
            mp.start()
            val pos = maxOf(lastKnownPositionMs, mp.currentPosition.toLong().coerceAtLeast(0L))
            lastKnownPositionMs = pos
            updateMediaSessionState(PlaybackState.STATE_PLAYING, pos)
            BackgroundAudioController.update { it.copy(isPlaying = true, positionMs = pos) }
            promoteForeground(isPlaying = true)
            startProgressTicker()
        }
    }

    private fun pausePlaybackInternal(releaseFocus: Boolean, manual: Boolean) {
        val mp = mediaPlayer ?: return
        runCatching {
            if (manual) userPausedManually = true
            if (mp.isPlaying) mp.pause()
            stopProgressTicker()
            val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
            if (pos > 0L) lastKnownPositionMs = pos
            if (releaseFocus) abandonAudioFocus()
            releaseLocks()
            updateMediaSessionState(PlaybackState.STATE_PAUSED, pos)
            BackgroundAudioController.update { it.copy(isPlaying = false, positionMs = pos) }
            updateNotification(isPlaying = false)
        }
    }

    private fun seekInternal(positionMs: Long) {
        val mp = mediaPlayer ?: return
        runCatching {
            val dur = runCatching { mp.duration.toLong() }.getOrDefault(lastKnownDurationMs)
            val clamped = if (dur > 0L) {
                positionMs.coerceIn(0L, dur)
            } else {
                positionMs.coerceAtLeast(0L)
            }
            lastKnownPositionMs = clamped
            mp.seekTo(clamped.toInt())
            val stateCode = if (mp.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            updateMediaSessionState(stateCode, clamped)
            BackgroundAudioController.update { it.copy(positionMs = clamped) }
        }
    }

    private fun startProgressTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.postDelayed(progressTicker, 1000L)
    }

    private fun stopProgressTicker() {
        mainHandler.removeCallbacks(progressTicker)
    }

    private fun promoteForeground(isPlaying: Boolean, status: String? = null) {
        val notification = buildNotification(isPlaying, status)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundActive = true
        }.onFailure {
            updateNotification(isPlaying, status)
        }
    }

    private fun updateNotification(isPlaying: Boolean, status: String? = null) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(isPlaying, status)) }
    }

    private fun buildNotification(isPlaying: Boolean, status: String? = null): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_PREV },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, BackgroundAudioService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = status ?: if (isPlaying) {
            "$currentChannel • Playing with screen off"
        } else {
            "$currentChannel • Paused"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val mediaStyle = Notification.MediaStyle().apply {
            mediaSession?.sessionToken?.let { setMediaSession(it) }
            setShowActionsInCompactView(0, 1, 2)
        }

        @Suppress("DEPRECATION")
        return builder
            .setSmallIcon(R.drawable.ic_stat_audio)
            .setContentTitle(currentTitle)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(mediaStyle)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Prev",
                    prevIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    toggleIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    nextIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop",
                    stopIntent
                ).build()
            )
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Background Audio Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps TRICK A4IF TUBE audio playing while minimized or screen off."
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun releasePlayerOnly() {
        cancelPrepareTimeout()
        stopProgressTicker()
        activePreloadJob?.cancel()
        activePreloadJob = null
        val ds = activeDataSource
        activeDataSource = null
        runCatching { ds?.close() }
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
    }

    private fun stopServiceCompletely(preserveError: Boolean = false) {
        playbackSessionCounter.incrementAndGet()
        stopPreservingError = preserveError
        releasePlayerOnly()
        releaseLocks()
        abandonAudioFocus()
        updateMediaSessionState(PlaybackState.STATE_STOPPED)
        if (!preserveError) {
            BackgroundAudioController.update { BackgroundPlaybackState() }
        }
        if (isForegroundActive) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            isForegroundActive = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        playbackSessionCounter.incrementAndGet()
        cancelPrepareTimeout()
        stopProgressTicker()
        releasePlayerOnly()
        serviceScope.cancel()
        releaseLocks()
        abandonAudioFocus()
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        if (!stopPreservingError) {
            BackgroundAudioController.update { BackgroundPlaybackState() }
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.example.service.ACTION_BG_PLAY"
        const val ACTION_TOGGLE = "com.example.service.ACTION_BG_TOGGLE"
        const val ACTION_NEXT = "com.example.service.ACTION_BG_NEXT"
        const val ACTION_PREV = "com.example.service.ACTION_BG_PREV"
        const val ACTION_SEEK = "com.example.service.ACTION_BG_SEEK"
        const val ACTION_SET_SPEED = "com.example.service.ACTION_BG_SET_SPEED"
        const val ACTION_STOP = "com.example.service.ACTION_BG_STOP"
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CHANNEL = "extra_channel"
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_USER_AGENT = "extra_user_agent"
        const val EXTRA_CANDIDATE_URLS = "extra_candidate_urls"
        const val EXTRA_CANDIDATE_UAS = "extra_candidate_uas"
        const val EXTRA_START_POSITION_MS = "extra_start_position_ms"
        const val EXTRA_PLAYBACK_SPEED = "extra_playback_speed"
        private const val PREPARE_TIMEOUT_MS = 6_000L
        private const val CHANNEL_ID = "trick_a4if_bg_audio"
        private const val NOTIFICATION_ID = 4107
    }
}
