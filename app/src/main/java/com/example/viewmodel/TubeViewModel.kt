package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AiAssistantClient
import com.example.data.AppDatabase
import com.example.data.AppUpdateService
import com.example.data.DownloadControlSignal
import com.example.data.DownloadQueuePersistenceStore
import com.example.data.MediaApiClient
import com.example.data.MovieAuthenticityService
import com.example.data.OfflineMediaEntity
import com.example.data.OfflineMediaRepository
import com.example.data.PlaylistRepository
import com.example.data.PlaylistWithItems
import com.example.data.SettingsDataStore
import com.example.data.UserAiMemoryProfile
import com.example.data.UserAiMemoryStore
import com.example.data.WatchHistoryEntity
import com.example.firebase.ContentShieldAiService
import com.example.firebase.GeminiAiService
import com.example.data.AiIntent
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AppLanguage
import com.example.model.AppUpdateState
import com.example.model.AutoDubState
import com.example.model.BackgroundPlaybackState
import com.example.model.CommunityFakeReasonCode
import com.example.model.CountryFilter
import com.example.model.DownloadDestination
import com.example.model.DownloadQuality
import com.example.model.DownloadQueueTask
import com.example.model.DownloadTaskStatus
import com.example.model.DubVoiceGender
import com.example.model.DubbingLanguage
import com.example.model.DurationFilter
import com.example.model.FaceBlurMode
import com.example.model.MainTab
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict
import com.example.model.PlaybackMode
import com.example.model.SafetySettings
import com.example.model.SearchSortOption
import com.example.model.SponsorSegment
import com.example.model.ThermalGuardSnapshot
import com.example.model.VideoQualityMode
import com.example.model.VideoSummaryState
import com.example.util.ContentShieldFilter
import com.example.util.ShieldBlockCategory
import com.example.util.ShieldFilterStats
import com.example.service.BackgroundAudioController
import com.example.service.BackgroundAudioEvent
import com.example.util.AiAttachmentType
import com.example.util.AiMediaAttachment
import com.example.util.DownloadFormatResolver
import com.example.util.UrlSecurity
import com.example.util.ZoneCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class TubeUiState(
    val activeTab: MainTab = MainTab.EXPLORE,
    val activeZoneId: String = "explore",
    val searchQuery: String = "",
    val correctedSearchQuery: String = "",
    val originalSearchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val liveSearchSuggestions: List<String> = emptyList(),
    val isFetchingLiveSuggestions: Boolean = false,
    val isSearchActive: Boolean = false,
    val durationFilter: DurationFilter = DurationFilter.ALL,
    val searchSort: SearchSortOption = SearchSortOption.MOST_RELEVANT,
    val rawFeed: List<MediaItem> = emptyList(),
    val isLoadingFeed: Boolean = false,
    val isLoadingMoreFeed: Boolean = false,
    val hasMoreFeed: Boolean = true,
    val feedContinuationToken: String = "",
    val feedPage: Int = 0,
    val feedRefreshSeed: Int = 0,
    val feedSourceLabel: String = "",
    val feedError: String? = null,
    val unlistedDirectItem: MediaItem? = null,
    val currentMedia: MediaItem? = null,
    val directStreamFailedVideoId: String? = null,
    val isDirectStreamLoading: Boolean = false,
    val streamRetryAttempt: Int = 0,
    val streamMaxAutoRetries: Int = com.example.data.StreamRetryPolicy.DEFAULT_MAX_AUTO_RETRIES,
    val streamStateFeedback: String = "",
    val prebufferedVideoIds: Set<String> = emptySet(),
    val playbackMode: PlaybackMode = PlaybackMode.MP4,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val isMiniPlayer: Boolean = false,
    val upNextQueue: List<MediaItem> = emptyList(),
    val pendingDuplicateQueueItem: MediaItem? = null,
    val shuffleOffline: Boolean = false,
    val statusBanner: String? = null,
    val lastDownloadedMedia: MediaItem? = null,
    val isDownloading: Boolean = false,
    val downloadQueue: List<DownloadQueueTask> = emptyList(),
    val selectedPlaylistId: Long? = null,
    val addToPlaylistTarget: MediaItem? = null,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerEndOfVideo: Boolean = false,
    val sleepTimerPauseTick: Long = 0L,
    val autoDubState: AutoDubState = AutoDubState(),
    val videoSummaryState: VideoSummaryState = VideoSummaryState(),
    val movieVerificationState: MovieVerificationState = MovieVerificationState(),
    val cardVerifications: Map<String, MovieVerificationState> = emptyMap(),
    val reportedFakeVideoIds: Set<String> = emptySet(),
    val reportFakeTarget: MediaItem? = null,
    val aiMessages: List<AiChatMessage> = emptyList(),
    val isAiLoading: Boolean = false,
    val aiError: String? = null,
    val mirrorProbeStatus: com.example.data.MirrorProbeStatus = com.example.data.MirrorProbeStatus()
)

data class CloudflareRelayUiState(
    val activeUrl: String = "",
    val savedUserUrl: String = "",
    val enabled: Boolean = false,
    val poolUrls: List<String> = emptyList(),
    val isProbing: Boolean = false,
    val lastProbeResult: MediaApiClient.CloudflareWorkerProbeResult? = null,
    val lastCheckedAtMs: Long = 0L
)

/**
 * Atomic, session-guarded pagination tracker for Android feeds.
 * Prevents stale `loadMoreFeed()` responses from overwriting a newer zone/search/refresh
 * and keeps `continuationToken`, `page`, and `seenIds` strictly synchronized across pages.
 */
internal class FeedPaginationTracker {
    data class SessionStart(
        val sessionId: Long,
        val refreshSeed: Int
    )

    data class LoadMoreLease(
        val sessionId: Long,
        val nextPage: Int,
        val continuationToken: String,
        val refreshSeed: Int,
        val isTrending: Boolean,
        val searchHint: String?,
        val sortOption: SearchSortOption,
        val seenIdsSnapshot: MutableSet<String>
    )

    data class CommitResult(
        val applied: Boolean,
        val continuationToken: String,
        val page: Int,
        val hasMore: Boolean
    )

    private val sessionCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private var activeSessionId: Long = 0L
    private var page: Int = 0
    private var continuationToken: String = ""
    private var hasMore: Boolean = true
    private var isLoadingInitial: Boolean = false
    private var isLoadingMore: Boolean = false
    private var refreshSeed: Int = ((System.currentTimeMillis() % 90000L).toInt() + 1)
    private var isTrending: Boolean = true
    private var searchHint: String? = null
    private var sortOption: SearchSortOption = SearchSortOption.MOST_RELEVANT
    private var isZoneBrowse: Boolean = false
    private val seenIds = LinkedHashSet<String>()
    private val recentRefreshSeenIds = LinkedHashSet<String>()
    private var relatedAnchorCursor: Int = 0

    @Synchronized
    fun recordPreviousFeedForRefresh(items: List<MediaItem>) {
        items.forEach { if (it.id.isNotBlank()) recentRefreshSeenIds.add(it.id) }
        if (recentRefreshSeenIds.size > 160) {
            val keep = recentRefreshSeenIds.toList().takeLast(120)
            recentRefreshSeenIds.clear()
            recentRefreshSeenIds.addAll(keep)
        }
    }

    @Synchronized
    fun filterFreshForRefresh(items: List<MediaItem>): List<MediaItem> {
        if (recentRefreshSeenIds.isEmpty() || items.isEmpty()) return items
        val unseen = items.filter { it.id !in recentRefreshSeenIds }
        return when {
            unseen.size >= 4 -> unseen
            unseen.isNotEmpty() -> unseen + items.filter { it.id in recentRefreshSeenIds }
            else -> {
                recentRefreshSeenIds.clear()
                items
            }
        }
    }

    @Synchronized
    fun nextRelatedAnchors(allIds: List<String>, count: Int = 3): List<String> {
        val valid = allIds.filter { it.length == 11 }.distinct()
        if (valid.isEmpty()) return emptyList()
        val takeCount = minOf(count, valid.size)
        val out = mutableListOf<String>()
        for (i in 0 until takeCount) {
            val idx = ((valid.size - 1 - ((relatedAnchorCursor + i) % valid.size)) + valid.size) % valid.size
            out.add(valid[idx])
        }
        relatedAnchorCursor = (relatedAnchorCursor + takeCount) % valid.size
        return out
    }

    @Synchronized
    fun beginNewSession(
        isTrending: Boolean,
        searchHint: String?,
        sortOption: SearchSortOption,
        isZoneBrowse: Boolean,
        isRefresh: Boolean
    ): SessionStart {
        val id = sessionCounter.incrementAndGet()
        activeSessionId = id
        val effectiveRefreshSeed = when {
            isRefresh -> {
                val prevSeed = refreshSeed
                val nextSeed = (((System.currentTimeMillis() xor prevSeed.toLong()) and 0x7FFFFFFFL) % 999983L).toInt() + 1
                refreshSeed = if (nextSeed == prevSeed) (prevSeed % 999983) + 1 else nextSeed
                refreshSeed
            }
            isTrending || isZoneBrowse -> {
                recentRefreshSeenIds.clear()
                refreshSeed
            }
            else -> {
                recentRefreshSeenIds.clear()
                0
            }
        }
        page = 0
        continuationToken = ""
        hasMore = true
        isLoadingInitial = true
        isLoadingMore = false
        relatedAnchorCursor = 0
        this.isTrending = isTrending
        this.searchHint = searchHint
        this.sortOption = sortOption
        this.isZoneBrowse = isZoneBrowse
        seenIds.clear()
        return SessionStart(sessionId = id, refreshSeed = effectiveRefreshSeed)
    }

    @Synchronized
    fun isSessionActive(sessionId: Long): Boolean = sessionId == activeSessionId

    @Synchronized
    fun commitInitialPage(
        sessionId: Long,
        items: List<MediaItem>,
        nextContinuation: String,
        hasMore: Boolean
    ): CommitResult {
        if (sessionId != activeSessionId) {
            return CommitResult(false, "", 0, false)
        }
        seenIds.clear()
        items.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
        this.page = 0
        this.continuationToken = nextContinuation.trim()
        this.hasMore = hasMore
        this.isLoadingInitial = false
        this.isLoadingMore = false
        return CommitResult(true, this.continuationToken, 0, hasMore)
    }

    @Synchronized
    fun failInitialSession(sessionId: Long) {
        if (sessionId == activeSessionId) {
            isLoadingInitial = false
            isLoadingMore = false
        }
    }

    @Synchronized
    fun tryBeginLoadMore(maxPage: Int = 40): LoadMoreLease? {
        if (activeSessionId == 0L || isLoadingInitial || isLoadingMore || !hasMore) return null
        if (page >= maxPage) {
            hasMore = false
            return null
        }
        isLoadingMore = true
        return LoadMoreLease(
            sessionId = activeSessionId,
            nextPage = page + 1,
            continuationToken = continuationToken,
            refreshSeed = refreshSeed,
            isTrending = isTrending,
            searchHint = searchHint,
            sortOption = sortOption,
            seenIdsSnapshot = LinkedHashSet(seenIds)
        )
    }

    @Synchronized
    fun commitLoadMorePage(
        sessionId: Long,
        addedItems: List<MediaItem>,
        nextContinuation: String,
        effectivePage: Int,
        hasMore: Boolean
    ): CommitResult {
        if (sessionId != activeSessionId) {
            return CommitResult(false, "", 0, false)
        }
        addedItems.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
        this.page = effectivePage
        this.continuationToken = nextContinuation.trim()
        this.hasMore = hasMore
        this.isLoadingMore = false
        return CommitResult(true, this.continuationToken, effectivePage, hasMore)
    }

    @Synchronized
    fun releaseLoadMore(sessionId: Long) {
        if (sessionId == activeSessionId) {
            isLoadingMore = false
        }
    }

    @Synchronized
    fun currentContinuationToken(): String = continuationToken

    @Synchronized
    fun currentPage(): Int = page
}

class TubeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val offlineRepo = OfflineMediaRepository(db.offlineMediaDao())
    private val playlistRepo = PlaylistRepository(db.playlistDao())
    private val watchHistoryDao = db.watchHistoryDao()
    private val mediaApi = MediaApiClient()
    private val aiClient = AiAssistantClient()
    private val geminiDubService = GeminiAiService()
    private val appUpdateService = AppUpdateService()
    private val userAiMemoryStore = UserAiMemoryStore(application)
    private val movieAuthenticityService = MovieAuthenticityService(application)
    private val videoSummaryCache = ConcurrentHashMap<String, VideoSummaryState>()
    private val movieVerificationCache = ConcurrentHashMap<String, MovieVerificationState>()
    private val discoveredLatestMoviesNatok = java.util.Collections.synchronizedMap(LinkedHashMap<String, MediaItem>())
    private val recentPlaybackPositionsMs = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, Long>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 60
        }
    )
    private var lastSavedResumePrefsAtMs: Long = 0L

    private fun resumePrefs() =
        getApplication<Application>().getSharedPreferences("trick_a4if_playback_resume", android.content.Context.MODE_PRIVATE)

    private fun hydrateSavedPlaybackPositions() {
        runCatching {
            val raw = resumePrefs().getString("positions_json", "").orEmpty()
            if (raw.isBlank()) return
            val obj = org.json.JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val pos = obj.optLong(id, 0L)
                if (id.isNotBlank() && pos > 1_500L) {
                    recentPlaybackPositionsMs[id] = pos
                }
            }
        }
    }

    private fun persistPlaybackPositionsIfDue(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSavedResumePrefsAtMs < 5_000L) return
        lastSavedResumePrefsAtMs = now
        runCatching {
            val snapshot = synchronized(recentPlaybackPositionsMs) {
                recentPlaybackPositionsMs.entries.toList()
            }
            val obj = org.json.JSONObject()
            snapshot.takeLast(60).forEach { (id, pos) ->
                if (pos > 1_500L) obj.put(id, pos)
            }
            resumePrefs().edit().putString("positions_json", obj.toString()).apply()
        }
    }
    private val wifiBackedUpIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
    private val activeDownloadControls = ConcurrentHashMap<String, DownloadControlSignal>()
    private val maxConcurrentDownloads = 2

    val mediaApiClient: MediaApiClient get() = mediaApi
    val freeAiClient: AiAssistantClient get() = aiClient

    private val _userAiMemory = MutableStateFlow(UserAiMemoryProfile())
    val userAiMemory: StateFlow<UserAiMemoryProfile> = _userAiMemory.asStateFlow()

    private val _preLoginWarmupReady = MutableStateFlow(false)
    val preLoginWarmupReady: StateFlow<Boolean> = _preLoginWarmupReady.asStateFlow()

    private val _isFullScreenAiOpen = MutableStateFlow(false)
    val isFullScreenAiOpen: StateFlow<Boolean> = _isFullScreenAiOpen.asStateFlow()

    private val _aiPrefillDraft = MutableStateFlow("")
    val aiPrefillDraft: StateFlow<String> = _aiPrefillDraft.asStateFlow()

    private val _dailyAiChatLimit = MutableStateFlow(5)
    val dailyAiChatLimit: StateFlow<Int> = _dailyAiChatLimit.asStateFlow()

    private val _dailyAiUsedCount = MutableStateFlow(0)
    val dailyAiUsedCount: StateFlow<Int> = _dailyAiUsedCount.asStateFlow()

    private val _thermalGuard = MutableStateFlow(ThermalGuardSnapshot())
    val thermalGuard: StateFlow<ThermalGuardSnapshot> = _thermalGuard.asStateFlow()

    private val _deviceHealthAudit = MutableStateFlow<com.example.security.DeviceHealthAuditReport?>(null)
    val deviceHealthAudit: StateFlow<com.example.security.DeviceHealthAuditReport?> = _deviceHealthAudit.asStateFlow()

    private val _isUserHealthFixing = MutableStateFlow(false)
    val isUserHealthFixing: StateFlow<Boolean> = _isUserHealthFixing.asStateFlow()

    private val _userHealthFixFeedback = MutableStateFlow<String?>(null)
    val userHealthFixFeedback: StateFlow<String?> = _userHealthFixFeedback.asStateFlow()

    private val _adminLiveDebugReport = MutableStateFlow<com.example.security.AdminLiveDebugReport?>(null)
    val adminLiveDebugReport: StateFlow<com.example.security.AdminLiveDebugReport?> = _adminLiveDebugReport.asStateFlow()

    private val _isAdminDebugRunning = MutableStateFlow(false)
    val isAdminDebugRunning: StateFlow<Boolean> = _isAdminDebugRunning.asStateFlow()

    private fun userRelayPrefs() =
        getApplication<Application>().getSharedPreferences("trick_a4if_user_relay", android.content.Context.MODE_PRIVATE)

    private val _cloudflareRelayState = MutableStateFlow(CloudflareRelayUiState())
    val cloudflareRelayState: StateFlow<CloudflareRelayUiState> = _cloudflareRelayState.asStateFlow()
    private var cloudflareVerifyJob: Job? = null

    private fun refreshCloudflareRelaySnapshot(clearStaleProbe: Boolean = true) {
        val savedUserUrl = getSavedUserRelayUrl()
        val activeUrl = mediaApi.getActiveCloudflareWorkerUrl()
        val poolUrls = mediaApi.getCloudflareWorkerPool()
        _cloudflareRelayState.update { current ->
            val keepProbe = !clearStaleProbe ||
                (current.lastProbeResult != null &&
                    current.lastProbeResult.url.equals(activeUrl, ignoreCase = true))
            current.copy(
                activeUrl = activeUrl,
                savedUserUrl = savedUserUrl,
                enabled = mediaApi.cloudflareEnabled && activeUrl.isNotBlank(),
                poolUrls = poolUrls,
                lastProbeResult = if (keepProbe) current.lastProbeResult else null,
                lastCheckedAtMs = if (keepProbe) current.lastCheckedAtMs else 0L
            )
        }
    }

    fun getSavedUserRelayUrl(): String =
        MediaApiClient.sanitizeCloudflareWorkerUrl(
            userRelayPrefs().getString("cloudflare_worker_url", "").orEmpty()
        )

    fun saveUserCloudflareRelay(rawUrl: String): Boolean {
        val clean = MediaApiClient.sanitizeCloudflareWorkerUrl(rawUrl)
        if (clean.isBlank()) return false
        userRelayPrefs().edit().putString("cloudflare_worker_url", clean).apply()
        mediaApi.configureCloudflareEdge(
            url = clean,
            enabled = true
        )
        refreshCloudflareRelaySnapshot(clearStaleProbe = true)
        verifyCloudflareEdgeHealth(targetUrl = clean)
        _uiState.value.currentMedia?.let { active ->
            retryDirectStream(active, silent = false, fastStartup = false)
        }
        return true
    }

    fun clearUserCloudflareRelay() {
        cloudflareVerifyJob?.cancel()
        userRelayPrefs().edit().remove("cloudflare_worker_url").apply()
        val builtIn = MediaApiClient.sanitizeCloudflareWorkerUrl(BuildConfig.CLOUDFLARE_WORKER_URL)
        mediaApi.configureCloudflareEdge(
            url = builtIn,
            enabled = builtIn.isNotBlank()
        )
        refreshCloudflareRelaySnapshot(clearStaleProbe = true)
        if (builtIn.isNotBlank()) {
            verifyCloudflareEdgeHealth(targetUrl = builtIn)
        }
    }

    fun verifyCloudflareEdgeHealth(targetUrl: String? = null) {
        val candidate = MediaApiClient.sanitizeCloudflareWorkerUrl(
            targetUrl ?: mediaApi.getActiveCloudflareWorkerUrl()
        )
        if (candidate.isBlank()) {
            _cloudflareRelayState.update { it.copy(isProbing = false, lastProbeResult = null) }
            return
        }
        cloudflareVerifyJob?.cancel()
        cloudflareVerifyJob = viewModelScope.launch {
            _cloudflareRelayState.update { it.copy(isProbing = true) }
            val result = mediaApi.probeCloudflareWorkerDetailed(candidate)
            val now = System.currentTimeMillis()
            _cloudflareRelayState.update { current ->
                current.copy(
                    activeUrl = mediaApi.getActiveCloudflareWorkerUrl(),
                    savedUserUrl = getSavedUserRelayUrl(),
                    enabled = mediaApi.cloudflareEnabled && mediaApi.getActiveCloudflareWorkerUrl().isNotBlank(),
                    poolUrls = mediaApi.getCloudflareWorkerPool(),
                    isProbing = false,
                    lastProbeResult = result,
                    lastCheckedAtMs = now
                )
            }
        }
    }

    suspend fun testUserCloudflareRelay(rawUrl: String): MediaApiClient.CloudflareWorkerProbeResult {
        val clean = MediaApiClient.sanitizeCloudflareWorkerUrl(rawUrl)
        _cloudflareRelayState.update { it.copy(isProbing = true) }
        val result = mediaApi.probeCloudflareWorkerDetailed(rawUrl)
        val now = System.currentTimeMillis()
        _cloudflareRelayState.update { current ->
            val matchesConfigured = clean.isNotBlank() &&
                (clean.equals(current.activeUrl, ignoreCase = true) ||
                    clean.equals(current.savedUserUrl, ignoreCase = true) ||
                    current.activeUrl.isBlank())
            current.copy(
                activeUrl = mediaApi.getActiveCloudflareWorkerUrl(),
                savedUserUrl = getSavedUserRelayUrl(),
                enabled = mediaApi.cloudflareEnabled && mediaApi.getActiveCloudflareWorkerUrl().isNotBlank(),
                poolUrls = mediaApi.getCloudflareWorkerPool(),
                isProbing = false,
                lastProbeResult = if (matchesConfigured) result else current.lastProbeResult,
                lastCheckedAtMs = if (matchesConfigured) now else current.lastCheckedAtMs
            )
        }
        return result
    }

    fun configureCloudflareEdge(
        url: String,
        enabled: Boolean,
        backupUrls: List<String> = emptyList()
    ) {
        val prevActive = mediaApi.getActiveCloudflareWorkerUrl()
        val savedUserUrl = getSavedUserRelayUrl()
        val effectiveUrl = MediaApiClient.sanitizeCloudflareWorkerUrl(url).ifBlank { savedUserUrl }
        val effectiveEnabled = if (effectiveUrl.isNotBlank()) (enabled || savedUserUrl.isNotBlank()) else false
        mediaApi.configureCloudflareEdge(effectiveUrl, effectiveEnabled, backupUrls)
        val nextActive = mediaApi.getActiveCloudflareWorkerUrl()
        refreshCloudflareRelaySnapshot(clearStaleProbe = true)
        if (nextActive.isNotBlank() &&
            (!nextActive.equals(prevActive, ignoreCase = true) || _cloudflareRelayState.value.lastProbeResult == null)
        ) {
            verifyCloudflareEdgeHealth(targetUrl = nextActive)
        }
    }

    private val _uiState = MutableStateFlow(TubeUiState())
    val uiState: StateFlow<TubeUiState> = _uiState.asStateFlow()

    private val _appUpdateState = MutableStateFlow(
        AppUpdateState(
            currentVersion = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE
        )
    )
    val appUpdateState: StateFlow<AppUpdateState> = _appUpdateState.asStateFlow()

    val safetySettings: StateFlow<SafetySettings> = settingsStore.safetySettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SafetySettings())

    val aiConfig: StateFlow<AiConfig> = settingsStore.aiConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiConfig())

    val customTopicLock: StateFlow<String> = settingsStore.customTopicLockFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val offlineMedia: StateFlow<List<OfflineMediaEntity>> = offlineRepo.offlineMediaFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithItems>> = playlistRepo.playlistsWithItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = watchHistoryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backgroundPlayback: StateFlow<BackgroundPlaybackState> = BackgroundAudioController.state

    private var feedJob: Job? = null
    private var loadMoreJob: Job? = null
    private val paginationTracker = FeedPaginationTracker()
    private var topicDebounceJob: Job? = null
    private var liveSuggestJob: Job? = null
    private var aiJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var dubJob: Job? = null
    private var summaryJob: Job? = null
    private var movieVerifyJob: Job? = null
    private var batchVerifyJob: Job? = null
    private val contentShieldAi = ContentShieldAiService(application)
    private val _shieldBlockedStats = MutableStateFlow(ShieldFilterStats())
    val shieldBlockedStats: StateFlow<ShieldFilterStats> = _shieldBlockedStats.asStateFlow()
    private val _activeShieldBlock = MutableStateFlow<Pair<ShieldBlockCategory, String>?>(null)
    val activeShieldBlock: StateFlow<Pair<ShieldBlockCategory, String>?> = _activeShieldBlock.asStateFlow()
    private val shieldAllowedOnceIds = mutableSetOf<String>()
    private var shieldAiJob: Job? = null
    private var sponsorJob: Job? = null
    private var updateJob: Job? = null
    private var periodicUpdateJob: Job? = null
    private var mp3EngineJob: Job? = null
    private var directStreamJob: Job? = null
    private var startupWarmupJob: Job? = null
    private var feedPrefetchJob: Job? = null
    private var upcomingPrewarmJob: Job? = null
    private var wifiBackupJob: Job? = null
    private var lastNewMoviesFetchAtMs: Long = 0L
    private var activeDirectStreamVideoId: String? = null
    private var dismissedUpdateVersion: String? = null
    private var lastBackgroundMedia: MediaItem? = null
    private var customAiTrainingNotes: String = ""
    private var creatorAdminContext: String = ""

    fun updateAdminTrainingNotes(notes: String) {
        customAiTrainingNotes = notes.trim().take(3000)
    }

    fun updateAdminConfigContext(config: com.example.firebase.AppControllerConfig) {
        customAiTrainingNotes = config.customAiTrainingNotes.trim().take(3000)
        _dailyAiChatLimit.value = config.dailyAiChatLimit.coerceIn(0, 500)
        creatorAdminContext = buildString {
            append("• Creator & Inventor: TRICK A4IF\n")
            append("• App Name: ${config.appDisplayName.ifBlank { "TRICK A4IF TUBE" }}\n")
            append("• Official Team: ${config.promoTeamName.ifBlank { "TRICK A4IF" }}\n")
            if (config.adminEmail.isNotBlank()) {
                append("• Admin Contact: ${config.adminEmail}\n")
            }
            if (config.latestVersionLabel.isNotBlank()) {
                append("• Latest Version: ${config.latestVersionLabel}\n")
            }
            if (config.apkDownloadUrl.isNotBlank()) {
                append("• Official Android APK: ${config.apkDownloadUrl}\n")
            }
            if (config.exeDownloadUrl.isNotBlank()) {
                append("• Official Windows EXE: ${config.exeDownloadUrl}\n")
            }
            val limitLabel = if (config.dailyAiChatLimit <= 0) "Unlimited (100% Free)" else "${config.dailyAiChatLimit} free chats/day"
            append("• Free AI Quota: $limitLabel")
        }
    }

    init {
        val savedUserRelay = getSavedUserRelayUrl()
        if (savedUserRelay.isNotBlank()) {
            mediaApi.configureCloudflareEdge(url = savedUserRelay, enabled = true)
        }
        refreshCloudflareRelaySnapshot(clearStaleProbe = false)
        hydrateCachedExploreFeed()
        hydrateSavedPlaybackPositions()
        hydratePersistedDownloadQueue()
        // #65 Auto-Restore Last Queue on Launch
        if (com.example.util.Batch7AudioManager.loadSettings(getApplication()).autoRestoreQueue) {
            val savedQueue = com.example.util.Batch7AudioManager.loadQueue(getApplication())
            if (savedQueue.isNotEmpty()) {
                _uiState.update { it.copy(upNextQueue = savedQueue) }
            }
        }
        startBackgroundStartupPrewarm()
        loadExploreFeed()
        startPeriodicUpdateChecks()
        viewModelScope.launch {
            settingsStore.safetySettingsFlow.collect { safety ->
                refreshThermalGuard(safety)
                val clampedSpeed = safety.dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
                _uiState.update { state ->
                    val nextDub = if (
                        state.autoDubState.voiceSpeed != clampedSpeed ||
                        state.autoDubState.voiceGender != safety.dubVoiceGender
                    ) {
                        state.autoDubState.copy(
                            voiceSpeed = clampedSpeed,
                            voiceGender = safety.dubVoiceGender
                        )
                    } else {
                        state.autoDubState
                    }
                    val nextSuggestions = if (state.searchQuery.isBlank()) {
                        ZoneCatalog.countryTrendingSuggestions(
                            countryFilter = safety.countryFilter,
                            safety = safety
                        )
                    } else {
                        state.liveSearchSuggestions
                    }
                    if (nextDub === state.autoDubState && nextSuggestions === state.liveSearchSuggestions) {
                        state
                    } else {
                        state.copy(
                            autoDubState = nextDub,
                            liveSearchSuggestions = nextSuggestions
                        )
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                refreshThermalGuard()
                delay(12_000L)
            }
        }
        observeBackgroundAudioEvents()
    }

    private fun exploreCacheFile(): File =
        File(getApplication<Application>().cacheDir, "explore_feed_cache_v1.json")

    internal fun hydrateCachedExploreFeed() {
        viewModelScope.launch(Dispatchers.IO) {
            val cached = readExploreFeedCache(exploreCacheFile())
            if (cached.isNotEmpty() && _uiState.value.rawFeed.isEmpty() && !_uiState.value.isSearchActive) {
                _uiState.update { state ->
                    if (state.rawFeed.isNotEmpty() || state.isSearchActive) state
                    else state.copy(
                        rawFeed = cached,
                        isLoadingFeed = false,
                        feedSourceLabel = "instant_cache"
                    )
                }
                prefetchTopFeedStreamsInBackground(cached, maxCount = 6, prewarmHeadCount = 3)
            }
        }
    }

    private fun hydratePersistedDownloadQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            val restored = DownloadQueuePersistenceStore.restoreQueueAndCleanupOrphans(getApplication())
            if (restored.isNotEmpty()) {
                _uiState.update { state ->
                    val existingIds = state.downloadQueue.map { it.taskId }.toSet()
                    val merged = state.downloadQueue + restored.filterNot { it.taskId in existingIds }
                    state.copy(downloadQueue = merged)
                }
            }
        }
    }

    private fun persistDownloadQueueAsync(snapshot: List<DownloadQueueTask>) {
        viewModelScope.launch(Dispatchers.IO) {
            DownloadQueuePersistenceStore.saveQueue(getApplication(), snapshot)
        }
    }

    /**
     * 5-Worker Silent Background Bootstrap: runs immediately on app startup/install BEFORE login,
     * executing 5 concurrent workers (1: Memory + 72h Forensic Audit Cache hydration, 2: CDN & Network
     * mirror warmup, 3: Zero-key AI pool warmup, 4: YouTube CDN/thumbnail connection pool warmup,
     * 5: Background 72h forensic pre-audit of cached movies) so playback & UI open instantaneously.
     */
    private fun startBackgroundStartupPrewarm() {
        startupWarmupJob?.cancel()
        startupWarmupJob = viewModelScope.launch(Dispatchers.IO) {
            coroutineScope {
                val worker1MemoryAndAuditCache = async {
                    runCatching {
                        val cachedAudits = movieAuthenticityService.getAllCachedVerifications()
                        val reportedIds = movieAuthenticityService.getReportedFakeVideoIds()
                        if (cachedAudits.isNotEmpty() || reportedIds.isNotEmpty()) {
                            if (cachedAudits.isNotEmpty()) {
                                movieVerificationCache.putAll(cachedAudits)
                            }
                            _uiState.update { state ->
                                val merged = state.cardVerifications.toMutableMap()
                                merged.putAll(cachedAudits)
                                state.copy(
                                    cardVerifications = merged,
                                    reportedFakeVideoIds = state.reportedFakeVideoIds + reportedIds
                                )
                            }
                        }
                        val profile = userAiMemoryStore.hydrate()
                        _userAiMemory.value = profile
                        _dailyAiUsedCount.value = userAiMemoryStore.getDailyAiUsedCount()
                        val restoredChat = userAiMemoryStore.loadChatHistory()
                        if (restoredChat.isNotEmpty() && _uiState.value.aiMessages.isEmpty()) {
                            _uiState.update { state ->
                                if (state.aiMessages.isEmpty()) state.copy(aiMessages = restoredChat)
                                else state
                            }
                        }
                    }
                }
                val worker2NetworkMirrors = async {
                    runCatching { mediaApi.warmUpStartupNetwork() }
                    val activeCf = mediaApi.getActiveCloudflareWorkerUrl()
                    if (activeCf.isNotBlank()) {
                        verifyCloudflareEdgeHealth(targetUrl = activeCf)
                    }
                }
                val worker3AiPool = async {
                    runCatching { aiClient.warmUpZeroKeyModels() }
                }
                val worker4CdnAndThumbs = async {
                    runCatching {
                        val cachedThumbs = _uiState.value.rawFeed.take(8).map { it.thumbnailUrl }
                        mediaApi.prewarmCdnAndThumbnails(cachedThumbs)
                    }
                }
                val worker5ForensicMoviePreAudit = async {
                    runCatching {
                        delay(1200L)
                        val candidates = _uiState.value.rawFeed
                            .filter { ZoneCatalog.isLatestMovieOrNatok(it) && !movieVerificationCache.containsKey(it.id) }
                            .take(3)
                        if (candidates.isNotEmpty()) {
                            autoVerifyTopNewMoviesInBackground(candidates)
                        }
                    }
                }
                worker1MemoryAndAuditCache.await()
                worker2NetworkMirrors.await()
                worker3AiPool.await()
                worker4CdnAndThumbs.await()
                worker5ForensicMoviePreAudit.await()
            }
            _preLoginWarmupReady.value = true
        }
    }

    fun syncAiMemoryUser(userKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanKey = userKey.trim().ifBlank { UserAiMemoryProfile.DEFAULT_USER_KEY }
            val profile = userAiMemoryStore.hydrate(cleanKey)
            _userAiMemory.value = profile
            _dailyAiUsedCount.value = userAiMemoryStore.getDailyAiUsedCount(cleanKey)
            val restoredChat = userAiMemoryStore.loadChatHistory(cleanKey)
            if (restoredChat.isNotEmpty() && _uiState.value.aiMessages.isEmpty()) {
                _uiState.update { state ->
                    if (state.aiMessages.isEmpty()) state.copy(aiMessages = restoredChat) else state
                }
            }
        }
    }

    fun toggleShowTopBarLogo() {
        updateSafety { it.copy(showTopBarLogo = !it.showTopBarLogo) }
    }

    fun openFullScreenAi(prefillPrompt: String? = null) {
        if (!prefillPrompt.isNullOrBlank()) {
            _aiPrefillDraft.value = prefillPrompt.trim()
        }
        _isFullScreenAiOpen.value = true
    }

    fun closeFullScreenAi() {
        _isFullScreenAiOpen.value = false
    }

    fun consumeAiPrefillDraft(): String {
        val current = _aiPrefillDraft.value
        if (current.isNotEmpty()) _aiPrefillDraft.value = ""
        return current
    }

    fun playYouTubeUrlOrId(videoId: String, titleHint: String = "") {
        val cleanId = videoId.trim()
        if (cleanId.length !in 6..16) return
        val existing = _uiState.value.rawFeed.firstOrNull { it.id == cleanId }
            ?: _uiState.value.aiMessages.asReversed().firstNotNullOfOrNull { msg ->
                msg.candidates.firstOrNull { it.id == cleanId }
            }
        val media = existing ?: MediaItem(
            id = cleanId,
            title = titleHint.ifBlank { "YouTube Video ($cleanId)" },
            channel = "TRICK A4IF Verified Link",
            thumbnailUrl = "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg",
            source = MediaSource.YOUTUBE
        )
        _isFullScreenAiOpen.value = false
        playMedia(media, PlaybackMode.MP4)
    }

    fun addAiMemoryFact(fact: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _userAiMemory.value = userAiMemoryStore.addCustomFact(fact)
        }
    }

    fun removeAiMemoryFact(fact: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _userAiMemory.value = userAiMemoryStore.removeFact(fact)
        }
    }

    fun clearAiMemory() {
        viewModelScope.launch(Dispatchers.IO) {
            _userAiMemory.value = userAiMemoryStore.clearMemory()
        }
    }

    private fun buildDirectMediaFromStreams(
        item: MediaItem,
        streams: com.example.data.StreamUrlsResult,
        resumeMs: Long
    ): MediaItem? {
        val primary = streams.streamUrl ?: streams.videoCandidates.firstOrNull()?.url ?: return null
        val allUrls = (listOf(primary) + streams.videoCandidates.map { it.url }).distinct()
        val allUas = allUrls.map { u ->
            streams.videoCandidates.firstOrNull { it.url == u }?.userAgent
                ?: streams.videoCandidates.firstOrNull()?.userAgent
                ?: ""
        }
        return item.copy(
            source = MediaSource.DIRECT_STREAM,
            streamUrl = primary,
            audioUrl = streams.audioUrl,
            streamCandidates = allUrls,
            streamUserAgents = allUas,
            startPositionMs = resumeMs.coerceAtLeast(0L)
        )
    }

    fun prefetchVisibleFeedStreams(visibleItems: List<MediaItem>) {
        if (visibleItems.isEmpty()) return
        prefetchTopFeedStreamsInBackground(visibleItems, maxCount = 6, prewarmHeadCount = 3)
    }

    private fun prefetchTopFeedStreamsInBackground(
        items: List<MediaItem>,
        maxCount: Int = 6,
        prewarmHeadCount: Int = 3
    ) {
        // Never fight an active user-initiated video load or spam YouTube from a bot-blocked datacenter IP
        if (_uiState.value.isDirectStreamLoading) return
        if (mediaApi.isDirectIpBotBlocked() && !mediaApi.hasHealthyCloudRelay()) return
        val candidates = items
            .filter { item ->
                item.source == MediaSource.YOUTUBE &&
                    UrlSecurity.isValidYouTubeId(item.id) &&
                    !item.durationText.equals("LIVE", ignoreCase = true)
            }
            .distinctBy { it.id }
            .take(maxCount.coerceIn(1, 6))
        if (candidates.isEmpty()) return
        feedPrefetchJob?.cancel()
        feedPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(250L)
            if (_uiState.value.isDirectStreamLoading) return@launch
            if (mediaApi.isDirectIpBotBlocked() && !mediaApi.hasHealthyCloudRelay()) return@launch
            val appCtx = getApplication<android.app.Application>()
            val isWifi = runCatching { mediaApi.isUnmeteredWifi(appCtx) }.getOrDefault(false)
            val downKbps = runCatching {
                val cm = appCtx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                caps?.linkDownstreamBandwidthKbps ?: 0
            }.getOrDefault(0)
            val concurrency = if (isWifi || downKbps >= 10_000) 2 else 1
            val effectiveMaxCount = when {
                isWifi || downKbps >= 10_000 -> candidates.size
                downKbps >= 3_000 -> minOf(candidates.size, 4)
                else -> minOf(candidates.size, 2)
            }
            val effectivePrewarmCount = when {
                isWifi || downKbps >= 10_000 -> prewarmHeadCount.coerceIn(1, 4)
                downKbps >= 3_000 -> prewarmHeadCount.coerceIn(1, 2)
                else -> 1
            }
            val effectiveCandidates = candidates.take(effectiveMaxCount)
            val sem = kotlinx.coroutines.sync.Semaphore(concurrency)
            kotlinx.coroutines.coroutineScope {
                effectiveCandidates.forEachIndexed { idx, candidate ->
                    launch(Dispatchers.IO) {
                        sem.acquire()
                        try {
                            if (_uiState.value.isDirectStreamLoading) return@launch
                            if (mediaApi.isDirectIpBotBlocked() && !mediaApi.hasHealthyCloudRelay()) return@launch
                            val snap = _thermalGuard.value
                            val s = safetySettings.value
                            val streams = mediaApi.getCachedStreamFor(candidate.id)
                                ?: runCatching {
                                    mediaApi.fetchDirectStreams(
                                        videoId = candidate.id,
                                        fastStartup = true,
                                        preferAudioOnly = false,
                                        forceFresh = false,
                                        maxPreferredHeightPx = snap.effectiveMaxHeightPx,
                                        preferSmooth1080p = s.smooth1080pEnabled && s.hdClarity
                                    )
                                }.getOrNull()
                            if (streams != null && (streams.videoCandidates.isNotEmpty() || streams.audioCandidates.isNotEmpty())) {
                                var headReady = false
                                if (idx < effectivePrewarmCount && streams.videoCandidates.isNotEmpty()) {
                                    headReady = runCatching {
                                        mediaApi.prewarmVideoStreamHead(candidate.id, streams)
                                    }.getOrDefault(false)
                                }
                                if (headReady || streams.videoCandidates.isNotEmpty()) {
                                    _uiState.update { st ->
                                        val updated = (st.prebufferedVideoIds + candidate.id).toList().takeLast(40).toSet()
                                        st.copy(prebufferedVideoIds = updated)
                                    }
                                }
                            }
                        } finally {
                            sem.release()
                        }
                    }
                }
            }
        }
    }

    private fun observeBackgroundAudioEvents() {
        viewModelScope.launch {
            BackgroundAudioController.events.collect { event ->
                when (event) {
                    BackgroundAudioEvent.COMPLETED -> {
                        if (_uiState.value.currentMedia != null) {
                            onVideoEnded()
                        } else if (
                            safetySettings.value.autoQueue ||
                            _uiState.value.upNextQueue.isNotEmpty() ||
                            lastBackgroundMedia?.source == MediaSource.OFFLINE_LOCAL
                        ) {
                            playNextInBackgroundOnly()
                        } else {
                            stopBackgroundPlay()
                        }
                    }
                    BackgroundAudioEvent.NEXT -> {
                        if (_uiState.value.currentMedia != null) {
                            playNext()
                        } else {
                            playNextInBackgroundOnly()
                        }
                    }
                    BackgroundAudioEvent.PREVIOUS -> {
                        val bgPosMs = backgroundPlayback.value.positionMs
                        if (bgPosMs > 3000L) {
                            BackgroundAudioController.seekTo(getApplication(), 0L)
                            return@collect
                        }
                        val activeBgId = backgroundPlayback.value.mediaId
                        val current = _uiState.value.currentMedia
                        val keepOpen = current != null && _uiState.value.playbackMode == PlaybackMode.MP3
                        val targetId = current?.id ?: activeBgId
                        val prevItem: MediaItem? = if (
                            (current?.source == MediaSource.OFFLINE_LOCAL || lastBackgroundMedia?.source == MediaSource.OFFLINE_LOCAL) &&
                            offlineMedia.value.isNotEmpty()
                        ) {
                            val list = offlineMedia.value
                            val idx = list.indexOfFirst { it.id == targetId }
                            val prevIdx = if (idx > 0) idx - 1 else list.lastIndex
                            list[prevIdx].toMediaItem()
                        } else {
                            val visibleFeed = getFilteredFeed()
                            if (visibleFeed.isNotEmpty()) {
                                val idx = visibleFeed.indexOfFirst { it.id == targetId }
                                val prevIdx = if (idx > 0) idx - 1 else visibleFeed.lastIndex
                                visibleFeed[prevIdx]
                            } else current ?: lastBackgroundMedia
                        }
                        if (prevItem != null) {
                            recordWatchHistory(prevItem)
                            if (keepOpen) {
                                _uiState.update {
                                    it.copy(
                                        currentMedia = prevItem,
                                        directStreamFailedVideoId = null,
                                        sponsorSegments = emptyList()
                                    )
                                }
                            }
                            startMp3BackgroundEngine(prevItem, keepPlayerOpen = keepOpen, startPositionMs = 0L)
                        } else {
                            BackgroundAudioController.seekTo(getApplication(), 0L)
                        }
                    }
                }
            }
        }
    }

    fun playNextInBackgroundOnly() {
        val state = _uiState.value
        val activeBgId = backgroundPlayback.value.mediaId
        val nextItem: MediaItem? = when {
            state.upNextQueue.isNotEmpty() -> {
                val first = state.upNextQueue.first()
                _uiState.update { it.copy(upNextQueue = it.upNextQueue.drop(1)) }
                first
            }
            lastBackgroundMedia?.source == MediaSource.OFFLINE_LOCAL && offlineMedia.value.isNotEmpty() -> {
                val offlineList = offlineMedia.value
                val curIdx = offlineList.indexOfFirst { it.id == activeBgId }
                val nextIdx = if (state.shuffleOffline) {
                    offlineList.indices.random()
                } else {
                    (curIdx + 1) % offlineList.size
                }
                offlineList[nextIdx].toMediaItem()
            }
            else -> {
                val visibleFeed = getFilteredFeed()
                if (visibleFeed.isNotEmpty()) {
                    val curIdx = visibleFeed.indexOfFirst { it.id == activeBgId }
                    visibleFeed[(curIdx + 1) % visibleFeed.size]
                } else null
            }
        }
        if (nextItem != null) {
            recordWatchHistory(nextItem)
            startMp3BackgroundEngine(nextItem, keepPlayerOpen = false, startPositionMs = 0L)
        } else {
            stopBackgroundPlay()
        }
    }

    private fun startPeriodicUpdateChecks() {
        periodicUpdateJob?.cancel()
        periodicUpdateJob = viewModelScope.launch {
            dismissedUpdateVersion = settingsStore.dismissedUpdateVersionFlow.firstOrNull()
            val savedLastCheck = settingsStore.lastUpdateCheckMsFlow.firstOrNull()
            if (savedLastCheck != null) {
                _appUpdateState.update { it.copy(lastCheckedAtMs = savedLastCheck) }
            }
            kotlinx.coroutines.delay(1500L)
            var consecutiveFailures = 0
            while (true) {
                val succeeded = runVersionCheckInternal(manual = false)
                val nextDelayMs = if (succeeded) {
                    consecutiveFailures = 0
                    PERIODIC_UPDATE_INTERVAL_MS
                } else {
                    consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(6)
                    val backoffMs = RETRY_BACKOFF_BASE_MS shl (consecutiveFailures - 1)
                    backoffMs.coerceAtMost(PERIODIC_UPDATE_INTERVAL_MS)
                }
                kotlinx.coroutines.delay(nextDelayMs)
            }
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!manual && updateJob?.isActive == true) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            runVersionCheckInternal(manual = manual)
        }
    }

    private suspend fun runVersionCheckInternal(manual: Boolean): Boolean {
        if (manual) {
            dismissedUpdateVersion = null
            settingsStore.saveDismissedUpdateVersion(null)
        }
        _appUpdateState.update {
            it.copy(
                isChecking = true,
                errorMessage = null,
                statusMessage = if (manual) "Checking official server for updates…" else it.statusMessage,
                bannerDismissed = if (manual) false else it.bannerDismissed
            )
        }
        val current = _appUpdateState.value
        val result = appUpdateService.checkForUpdate(
            currentVersion = current.currentVersion,
            currentVersionCode = current.currentVersionCode
        )
        return if (result.ok && result.manifest != null) {
            val nowMs = System.currentTimeMillis()
            settingsStore.saveLastUpdateCheckMs(nowMs)
            val keepDismissed =
                !manual && !result.manifest.mandatory && dismissedUpdateVersion == result.manifest.version
            _appUpdateState.update {
                it.copy(
                    isChecking = false,
                    isUpdateAvailable = result.isUpdateAvailable,
                    manifest = result.manifest,
                    errorMessage = null,
                    lastCheckedAtMs = nowMs,
                    bannerDismissed = keepDismissed,
                    statusMessage = if (result.isUpdateAvailable) {
                        "New version v${result.manifest.version} is available!"
                    } else {
                        "You are on the latest version (v${current.currentVersion})."
                    }
                )
            }
            if (manual && result.isUpdateAvailable) {
                _uiState.update {
                    it.copy(statusBanner = "Update v${result.manifest.version} available — tap What's New.")
                }
            }
            true
        } else {
            _appUpdateState.update {
                it.copy(
                    isChecking = false,
                    errorMessage = if (manual) result.error else null,
                    statusMessage = if (manual) null else it.statusMessage
                )
            }
            false
        }
    }

    fun dismissUpdateBanner() {
        val version = _appUpdateState.value.manifest?.version
        dismissedUpdateVersion = version
        _appUpdateState.update { it.copy(bannerDismissed = true) }
        viewModelScope.launch {
            settingsStore.saveDismissedUpdateVersion(version)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { state ->
            state.copy(
                activeTab = tab,
                // Auto-minimize expanded player when switching to Queue/Offline/AI Bot so it never covers tab content
                isMiniPlayer = if (tab != MainTab.EXPLORE && state.currentMedia != null) true else state.isMiniPlayer
            )
        }
    }

    fun updateSearchQuery(query: String) {
        val safety = safetySettings.value
        _uiState.update {
            it.copy(
                searchQuery = query,
                isSearchActive = if (query.isBlank()) false else it.isSearchActive,
                liveSearchSuggestions = if (query.isBlank()) {
                    ZoneCatalog.countryTrendingSuggestions(safety.countryFilter, safety)
                } else {
                    it.liveSearchSuggestions
                },
                isFetchingLiveSuggestions = query.trim().length >= 2
            )
        }
        liveSuggestJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    liveSearchSuggestions = ZoneCatalog.countryTrendingSuggestions(safety.countryFilter, safety),
                    isFetchingLiveSuggestions = false
                )
            }
            return
        }
        liveSuggestJob = viewModelScope.launch {
            delay(220L)
            val currentSafety = safetySettings.value
            val suggestions = runCatching {
                mediaApi.fetchLiveSuggestions(
                    query = trimmed,
                    countryFilter = currentSafety.countryFilter,
                    safety = currentSafety,
                    hl = currentSafety.appLanguage.code
                )
            }.getOrDefault(ZoneCatalog.countryTrendingSuggestions(currentSafety.countryFilter, currentSafety))
            if (_uiState.value.searchQuery.trim() == trimmed) {
                _uiState.update {
                    it.copy(
                        liveSearchSuggestions = suggestions,
                        isFetchingLiveSuggestions = false
                    )
                }
            }
        }
    }

    fun refreshCountrySuggestions() {
        val safety = safetySettings.value
        val q = _uiState.value.searchQuery.trim()
        if (q.length < 2) {
            _uiState.update {
                it.copy(
                    liveSearchSuggestions = ZoneCatalog.countryTrendingSuggestions(safety.countryFilter, safety),
                    isFetchingLiveSuggestions = false
                )
            }
        } else {
            updateSearchQuery(q)
        }
    }

    fun clearSearch() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                correctedSearchQuery = "",
                originalSearchQuery = "",
                searchSuggestions = emptyList(),
                isSearchActive = false,
                unlistedDirectItem = null,
                durationFilter = DurationFilter.ALL,
                searchSort = SearchSortOption.MOST_RELEVANT
            )
        }
        selectZone(_uiState.value.activeZoneId)
    }

    fun setDurationFilter(filter: DurationFilter) {
        _uiState.update { it.copy(durationFilter = filter) }
    }

    fun setSearchSort(sort: SearchSortOption) {
        _uiState.update { it.copy(searchSort = sort) }
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) {
            fetchSearchFeed(q, sort)
        }
    }

    fun resetSearchFilters() {
        val hadNonDefaultSort = _uiState.value.searchSort != SearchSortOption.MOST_RELEVANT
        val hadCountryOrVerified = safetySettings.value.countryFilter != CountryFilter.ALL ||
            safetySettings.value.verifiedOnly
        if (hadCountryOrVerified) {
            updateSafety {
                it.copy(
                    countryFilter = CountryFilter.ALL,
                    verifiedOnly = false
                )
            }
        }
        _uiState.update {
            it.copy(
                durationFilter = DurationFilter.ALL,
                searchSort = SearchSortOption.MOST_RELEVANT
            )
        }
        val q = _uiState.value.searchQuery.trim()
        if ((hadNonDefaultSort || hadCountryOrVerified) && q.isNotEmpty()) {
            fetchSearchFeed(q, SearchSortOption.MOST_RELEVANT)
        }
    }

    fun submitSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) {
            clearSearch()
            return
        }
        runUserSearchQuery(
            rawQuery = q,
            isVoiceQuery = false,
            voiceAlternatives = emptyList(),
            exactOnly = false
        )
    }

    fun submitVoiceSearch(alternatives: List<String>) {
        val cleaned = alternatives.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val primary = cleaned.firstOrNull() ?: return
        _uiState.update {
            it.copy(
                searchQuery = primary,
                activeTab = MainTab.EXPLORE,
                isSearchActive = true
            )
        }
        runUserSearchQuery(
            rawQuery = primary,
            isVoiceQuery = true,
            voiceAlternatives = cleaned.drop(1).take(4),
            exactOnly = false
        )
    }

    fun searchExactOriginalQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        _uiState.update {
            it.copy(
                searchQuery = q,
                correctedSearchQuery = "",
                originalSearchQuery = q,
                activeTab = MainTab.EXPLORE,
                isSearchActive = true
            )
        }
        runUserSearchQuery(
            rawQuery = q,
            isVoiceQuery = false,
            voiceAlternatives = emptyList(),
            exactOnly = true
        )
    }

    private fun runUserSearchQuery(
        rawQuery: String,
        isVoiceQuery: Boolean,
        voiceAlternatives: List<String>,
        exactOnly: Boolean
    ) {
        val safety = safetySettings.value
        val effectiveZoneId = when {
            safety.lockedCategoryId.isNotBlank() -> safety.lockedCategoryId.trim()
            safety.islamicMode -> "islamic_zone"
            safety.kidsZone -> "cartoon_zone"
            else -> "explore"
        }
        val isDirectYoutubeId = mediaApi.extractDirectVideoId(rawQuery) != null
        if (!isDirectYoutubeId) {
            val safetyCheck = ZoneCatalog.validateSafetySearchQuery(rawQuery, safety, effectiveZoneId)
            if (!safetyCheck.allowed) {
                feedJob?.cancel()
                loadMoreJob?.cancel()
                _uiState.update {
                    it.copy(
                        activeTab = MainTab.EXPLORE,
                        activeZoneId = effectiveZoneId,
                        isSearchActive = true,
                        isMiniPlayer = if (it.currentMedia != null) true else it.isMiniPlayer,
                        correctedSearchQuery = "",
                        originalSearchQuery = rawQuery,
                        searchSuggestions = emptyList(),
                        rawFeed = emptyList(),
                        isLoadingFeed = false,
                        isLoadingMoreFeed = false,
                        hasMoreFeed = false,
                        feedContinuationToken = "",
                        feedError = safetyCheck.reason,
                        statusBanner = safetyCheck.reason
                    )
                }
                return
            }
        }
        _uiState.update {
            it.copy(
                activeTab = MainTab.EXPLORE,
                activeZoneId = effectiveZoneId,
                isSearchActive = true,
                // Auto-minimize any playing video so search results open cleanly without stopping playback
                isMiniPlayer = if (it.currentMedia != null) true else it.isMiniPlayer
            )
        }
        val apiSearchQuery = if (isDirectYoutubeId) {
            rawQuery
        } else {
            val parsed = com.example.util.Batch8DiscoveryManager.parseSearchOperators(rawQuery)
            if (parsed.hasOperators) parsed.apiQuery else rawQuery
        }
        fetchSearchFeed(
            query = apiSearchQuery,
            sortOption = _uiState.value.searchSort,
            isVoiceQuery = isVoiceQuery,
            voiceAlternatives = voiceAlternatives,
            exactOnly = exactOnly
        )
    }

    fun selectZone(zoneId: String) {
        val safety = safetySettings.value
        val lockedId = safety.lockedCategoryId.trim()
        val normalizedZoneId = ZoneCatalog.normalizeZoneId(zoneId)
        if (lockedId.isNotBlank() && normalizedZoneId != lockedId) {
            val lockedZone = ZoneCatalog.findById(lockedId)
            _uiState.update {
                it.copy(
                    activeZoneId = lockedId,
                    statusBanner = "Category Lock ON: Only \"${lockedZone.label}\" is allowed. Unlock in Zones to switch."
                )
            }
            return
        }
        if (safety.islamicMode && normalizedZoneId != "explore" && !ZoneCatalog.findById(normalizedZoneId).isIslamic) {
            _uiState.update {
                it.copy(statusBanner = "Islamic Mode is ON — showing Islamic & Waz categories only.")
            }
            return
        }
        if (safety.kidsZone && normalizedZoneId != "explore" && !ZoneCatalog.findById(normalizedZoneId).isKidsSafe) {
            _uiState.update {
                it.copy(statusBanner = "Kids Safe Zone is ON — showing Kids & Cartoon categories only.")
            }
            return
        }
        _uiState.update {
            it.copy(
                activeZoneId = normalizedZoneId,
                activeTab = MainTab.EXPLORE,
                searchQuery = "",
                correctedSearchQuery = "",
                originalSearchQuery = "",
                searchSuggestions = emptyList(),
                isSearchActive = false,
                unlistedDirectItem = null,
                selectedPlaylistId = null,
                // Keep playing media alive in mini-player when user switches category/zone to browse
                isMiniPlayer = if (it.currentMedia != null) true else it.isMiniPlayer
            )
        }
        val topic = customTopicLock.value.trim()
        if (normalizedZoneId == "explore" && topic.isEmpty()) {
            val restoredSafety = if (!safety.isLocked && safety.countryFilter != CountryFilter.ALL) {
                val updated = safety.copy(countryFilter = CountryFilter.ALL)
                viewModelScope.launch { settingsStore.saveSafetySettings(updated) }
                updated
            } else {
                safety
            }
            loadExploreFeed(safetyOverride = restoredSafety)
        } else {
            val zone = ZoneCatalog.findById(normalizedZoneId)
            val combined = listOf(topic, zone.query).filter { it.isNotBlank() }.joinToString(" ")
            val zoneSort = if (normalizedZoneId == "movie_zone") {
                SearchSortOption.LATEST_UPLOADS
            } else {
                SearchSortOption.MOST_RELEVANT
            }
            fetchSearchFeed(combined, zoneSort, isZoneBrowse = true)
        }
    }

    fun toggleCategoryLock(zoneId: String) {
        val safety = safetySettings.value
        if (safety.isLocked) {
            _uiState.update { it.copy(statusBanner = "Unlock Parental PIN in Safety tab to change Category Lock.") }
            return
        }
        val normalized = ZoneCatalog.normalizeZoneId(zoneId)
        val nextLocked = if (safety.lockedCategoryId == normalized || normalized == "explore") "" else normalized
        updateSafety { it.copy(lockedCategoryId = nextLocked) }
        if (nextLocked.isNotBlank()) {
            _uiState.update { it.copy(activeTab = MainTab.EXPLORE) }
        } else {
            _uiState.update { it.copy(statusBanner = "Category Lock removed. All zones unlocked.") }
            selectZone(_uiState.value.activeZoneId)
        }
    }

    fun updateCustomTopicLock(topic: String) {
        viewModelScope.launch {
            settingsStore.saveCustomTopicLock(topic)
        }
        topicDebounceJob?.cancel()
        topicDebounceJob = viewModelScope.launch {
            delay(350L)
            val effectiveZoneId = safetySettings.value.lockedCategoryId.ifBlank { _uiState.value.activeZoneId }
            val zone = ZoneCatalog.findById(effectiveZoneId)
            val combined = listOf(topic.trim(), if (zone.id == "explore") "" else zone.query)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (combined.isBlank()) {
                loadExploreFeed()
            } else {
                fetchSearchFeed(combined, _uiState.value.searchSort, isZoneBrowse = true)
            }
        }
    }

    fun loadExploreFeed(isRefresh: Boolean = false, safetyOverride: SafetySettings? = null) {
        feedJob?.cancel()
        loadMoreJob?.cancel()
        feedJob = viewModelScope.launch {
            val safety = safetyOverride ?: settingsStore.safetySettingsFlow.first()
            val topic = settingsStore.customTopicLockFlow.first().trim()
            val lockedId = safety.lockedCategoryId.trim()
            if (lockedId.isNotBlank()) {
                val lockedZone = ZoneCatalog.findById(lockedId)
                _uiState.update { it.copy(activeZoneId = lockedId) }
                fetchSearchFeed(
                    query = listOf(topic, lockedZone.query).filter { it.isNotBlank() }.joinToString(" "),
                    sortOption = SearchSortOption.MOST_RELEVANT,
                    isZoneBrowse = true,
                    safetyOverride = safety,
                    topicOverride = topic,
                    isRefresh = isRefresh
                )
                return@launch
            }
            if (safety.islamicMode) {
                val islamicZone = ZoneCatalog.findById("islamic_zone")
                _uiState.update { it.copy(activeZoneId = "islamic_zone") }
                fetchSearchFeed(
                    query = listOf(topic, islamicZone.query).filter { it.isNotBlank() }.joinToString(" "),
                    sortOption = SearchSortOption.MOST_RELEVANT,
                    isZoneBrowse = true,
                    safetyOverride = safety,
                    topicOverride = topic,
                    isRefresh = isRefresh
                )
                return@launch
            }
            if (safety.kidsZone) {
                val kidsZone = ZoneCatalog.findById("cartoon_zone")
                _uiState.update { it.copy(activeZoneId = "cartoon_zone") }
                fetchSearchFeed(
                    query = listOf(topic, kidsZone.query).filter { it.isNotBlank() }.joinToString(" "),
                    sortOption = SearchSortOption.MOST_RELEVANT,
                    isZoneBrowse = true,
                    safetyOverride = safety,
                    topicOverride = topic,
                    isRefresh = isRefresh
                )
                return@launch
            }
            if (topic.isNotEmpty()) {
                fetchSearchFeed(
                    query = topic,
                    sortOption = SearchSortOption.MOST_RELEVANT,
                    isZoneBrowse = true,
                    safetyOverride = safety,
                    topicOverride = topic,
                    isRefresh = isRefresh
                )
                return@launch
            }
            val excludeSnapshot = _uiState.value.rawFeed.map { it.id }.takeLast(120).toSet()
            if (isRefresh && _uiState.value.rawFeed.isNotEmpty()) {
                paginationTracker.recordPreviousFeedForRefresh(_uiState.value.rawFeed)
            }
            val session = paginationTracker.beginNewSession(
                isTrending = true,
                searchHint = null,
                sortOption = SearchSortOption.MOST_RELEVANT,
                isZoneBrowse = false,
                isRefresh = isRefresh
            )
            val keepWarmCachedFeed = !isRefresh && _uiState.value.rawFeed.isNotEmpty()
            _uiState.update {
                it.copy(
                    rawFeed = if (keepWarmCachedFeed) it.rawFeed else emptyList(),
                    correctedSearchQuery = "",
                    originalSearchQuery = "",
                    searchSuggestions = emptyList(),
                    isLoadingFeed = !keepWarmCachedFeed,
                    isLoadingMoreFeed = false,
                    feedContinuationToken = "",
                    feedPage = 0,
                    feedRefreshSeed = session.refreshSeed,
                    hasMoreFeed = true,
                    feedError = null
                )
            }
            val pageResult = runCatching {
                mediaApi.fetchTrendingPage(
                    continuationToken = "",
                    page = 0,
                    refreshSeed = session.refreshSeed,
                    hl = safety.appLanguage.code,
                    countryFilter = safety.countryFilter,
                    verifiedOnly = safety.verifiedOnly,
                    excludeIds = excludeSnapshot,
                    forceFresh = isRefresh
                )
            }.getOrNull()
            if (!paginationTracker.isSessionActive(session.sessionId)) return@launch
            val filteredItems = ZoneCatalog.rankAndFilterByAuthenticity(
                items = pageResult?.items.orEmpty()
                    .distinctBy { it.id }
                    .filter { ZoneCatalog.matchesZoneCategory(it, "explore", topic, safety) },
                verifiedOnly = safety.verifiedOnly,
                countryFilter = safety.countryFilter
            )
            val items = if (isRefresh) paginationTracker.filterFreshForRefresh(filteredItems) else filteredItems
            val effectiveItems = items.ifEmpty { if (keepWarmCachedFeed) _uiState.value.rawFeed else emptyList() }
            val nextCont = pageResult?.continuationToken.orEmpty().trim()
            val hasMore = pageResult?.hasMore ?: effectiveItems.isNotEmpty()
            val commit = paginationTracker.commitInitialPage(
                sessionId = session.sessionId,
                items = effectiveItems,
                nextContinuation = nextCont,
                hasMore = hasMore
            )
            if (!commit.applied) return@launch
            _uiState.update {
                it.copy(
                    rawFeed = effectiveItems,
                    isLoadingFeed = false,
                    feedContinuationToken = commit.continuationToken,
                    feedPage = commit.page,
                    hasMoreFeed = commit.hasMore,
                    feedSourceLabel = pageResult?.source.orEmpty().ifBlank { it.feedSourceLabel },
                    feedError = if (effectiveItems.isEmpty()) "Could not load trending feed. Tap Fresh Feed or try Search." else null
                )
            }
            if (items.isNotEmpty()) {
                collectLatestMoviesNatokForAutoShift(items)
                viewModelScope.launch(Dispatchers.IO) {
                    writeExploreFeedCache(exploreCacheFile(), items.take(24))
                }
                prefetchTopFeedStreamsInBackground(items, maxCount = 6, prewarmHeadCount = 3)
            }
        }
    }

    /**
     * Foreground-only Smart Refresh for Movie Zone (movie_zone) latest uploads:
     * Uses a timestamped last-fetch cooldown (3 minutes) to prevent redundant API calls.
     */
    fun smartRefreshNewMoviesIfStale(cooldownMs: Long = 180_000L) {
        val state = _uiState.value
        val effectiveZoneId = safetySettings.value.lockedCategoryId.trim().ifBlank { state.activeZoneId }
        if (state.isSearchActive || effectiveZoneId != "movie_zone") return
        if (state.isLoadingFeed) return
        val now = System.currentTimeMillis()
        if (lastNewMoviesFetchAtMs > 0L && (now - lastNewMoviesFetchAtMs) < cooldownMs) {
            return
        }
        refreshFeed()
    }

    fun refreshFeed() {
        val state = _uiState.value
        val q = state.searchQuery.trim()
        if (state.isSearchActive && q.isNotEmpty()) {
            fetchSearchFeed(q, state.searchSort, isZoneBrowse = false, isRefresh = true)
            return
        }
        val safety = safetySettings.value
        val topic = customTopicLock.value.trim()
        val effectiveZoneId = safety.lockedCategoryId.trim().ifBlank { state.activeZoneId }
        if (effectiveZoneId == "explore" && topic.isEmpty() && !safety.islamicMode && !safety.kidsZone) {
            loadExploreFeed(isRefresh = true)
        } else {
            val zone = ZoneCatalog.findById(effectiveZoneId)
            val combined = listOf(topic, if (zone.id == "explore") "" else zone.query)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (combined.isBlank()) {
                loadExploreFeed(isRefresh = true)
            } else {
                fetchSearchFeed(combined, SearchSortOption.MOST_RELEVANT, isZoneBrowse = true, isRefresh = true)
            }
        }
    }

    fun loadMoreFeed() {
        val lease = paginationTracker.tryBeginLoadMore(maxPage = 40)
        if (lease == null) {
            if (_uiState.value.feedPage >= 40) {
                _uiState.update { it.copy(hasMoreFeed = false) }
            }
            return
        }
        val stateSnapshot = _uiState.value
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreFeed = true) }
            try {
                val safety = safetySettings.value
                val topic = customTopicLock.value.trim()
                val effectiveZoneId = safety.lockedCategoryId.trim().ifBlank { stateSnapshot.activeZoneId }
                val seenIds = lease.seenIdsSnapshot
                stateSnapshot.rawFeed.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
                val collected = mutableListOf<MediaItem>()
                var effectivePage = lease.nextPage
                var nextCont = lease.continuationToken
                var lastSource = stateSnapshot.feedSourceLabel

                suspend fun fetchStep(stepPage: Int, stepCont: String): String {
                    val result = if (lease.isTrending && lease.searchHint.isNullOrBlank()) {
                        runCatching {
                            mediaApi.fetchTrendingPage(
                                continuationToken = stepCont,
                                page = stepPage,
                                refreshSeed = lease.refreshSeed,
                                hl = safety.appLanguage.code,
                                countryFilter = safety.countryFilter,
                                verifiedOnly = safety.verifiedOnly
                            )
                        }.getOrNull()
                    } else {
                        val hint = lease.searchHint.orEmpty().ifBlank {
                            ZoneCatalog.findById(effectiveZoneId).query.ifBlank { "bangla hindi trending" }
                        }
                        runCatching {
                            mediaApi.searchVideosPage(
                                query = hint,
                                sortOption = lease.sortOption,
                                continuationToken = stepCont,
                                page = stepPage,
                                refreshSeed = lease.refreshSeed,
                                hl = safety.appLanguage.code,
                                countryFilter = safety.countryFilter,
                                verifiedOnly = safety.verifiedOnly
                            )
                        }.getOrNull()
                    }
                    if (!paginationTracker.isSessionActive(lease.sessionId)) return ""
                    if (result != null) {
                        lastSource = result.source
                        result.items
                            .filter { ZoneCatalog.matchesZoneCategory(it, effectiveZoneId, topic, safety) }
                            .forEach { item ->
                                if (item.id.isNotBlank() && seenIds.add(item.id)) {
                                    collected.add(item)
                                }
                            }
                        return result.continuationToken.trim()
                    }
                    return ""
                }

                val prevCont = nextCont
                nextCont = fetchStep(effectivePage, prevCont)
                if (!paginationTracker.isSessionActive(lease.sessionId)) return@launch
                var continuationBroken = prevCont.isBlank() || nextCont.isBlank() || nextCont == prevCont || collected.isEmpty()

                // If strict custom filtering or an exhausted continuation yielded < 4 unseen items, rotate 1 more page
                if (collected.size < 4 && effectivePage < 39) {
                    effectivePage += 1
                    val rotatedCont = fetchStep(effectivePage, "")
                    if (!paginationTracker.isSessionActive(lease.sessionId)) return@launch
                    if (rotatedCont.isNotBlank()) nextCont = rotatedCont
                    if (collected.size < 4) continuationBroken = true
                }

                // Zero-stall broken-chain recovery: rotate up to 3 distinct anchor video IDs from the feed
                // to fetch Related Videos whenever YouTube continuation ends or stalls.
                if ((continuationBroken || collected.size < 4) && stateSnapshot.rawFeed.isNotEmpty()) {
                    val anchors = paginationTracker.nextRelatedAnchors(
                        allIds = stateSnapshot.rawFeed.map { it.id },
                        count = 3
                    )
                    for (anchorId in anchors) {
                        if (collected.size >= 6) break
                        val related = runCatching {
                            mediaApi.fetchRelatedVideos(anchorId, region = safety.countryFilter.gl.ifBlank { "BD" })
                        }.getOrNull()
                        if (!paginationTracker.isSessionActive(lease.sessionId)) return@launch
                        related?.items.orEmpty()
                            .filter { ZoneCatalog.matchesZoneCategory(it, effectiveZoneId, topic, safety) }
                            .forEach { item ->
                                if (item.id.isNotBlank() && seenIds.add(item.id)) {
                                    collected.add(item)
                                }
                            }
                        val relToken = related?.continuationToken.orEmpty().trim()
                        if (nextCont.isBlank() && relToken.isNotBlank()) {
                            nextCont = relToken
                        }
                    }
                }

                val rankedCollected = ZoneCatalog.rankAndFilterByAuthenticity(
                    items = collected,
                    verifiedOnly = safety.verifiedOnly,
                    countryFilter = safety.countryFilter,
                    query = lease.searchHint.orEmpty()
                )
                val hasMore = effectivePage < 40 && (rankedCollected.isNotEmpty() || nextCont.isNotBlank() || effectivePage < 30)
                val commit = paginationTracker.commitLoadMorePage(
                    sessionId = lease.sessionId,
                    addedItems = rankedCollected,
                    nextContinuation = nextCont,
                    effectivePage = effectivePage,
                    hasMore = hasMore
                )
                if (!commit.applied) return@launch

                _uiState.update { cur ->
                    val curSeen = cur.rawFeed.map { it.id }.toSet()
                    val dedupedNew = rankedCollected.filter { it.id !in curSeen }
                    cur.copy(
                        rawFeed = if (dedupedNew.isNotEmpty()) cur.rawFeed + dedupedNew else cur.rawFeed,
                        isLoadingMoreFeed = false,
                        feedContinuationToken = commit.continuationToken,
                        feedPage = commit.page,
                        feedSourceLabel = lastSource,
                        hasMoreFeed = commit.hasMore
                    )
                }
            } catch (e: CancellationException) {
                paginationTracker.releaseLoadMore(lease.sessionId)
                throw e
            } catch (_: Throwable) {
                paginationTracker.releaseLoadMore(lease.sessionId)
                if (paginationTracker.isSessionActive(lease.sessionId)) {
                    _uiState.update { it.copy(isLoadingMoreFeed = false) }
                }
            }
        }
    }

    private fun fetchSearchFeed(
        query: String,
        sortOption: SearchSortOption,
        isZoneBrowse: Boolean = false,
        safetyOverride: SafetySettings? = null,
        topicOverride: String? = null,
        isRefresh: Boolean = false,
        isVoiceQuery: Boolean = false,
        voiceAlternatives: List<String> = emptyList(),
        exactOnly: Boolean = false
    ) {
        feedJob?.cancel()
        loadMoreJob?.cancel()
        feedJob = viewModelScope.launch {
            val safety = safetyOverride ?: safetySettings.value
            val effectiveZoneId = safety.lockedCategoryId.trim().ifBlank { _uiState.value.activeZoneId }
            val topic = (topicOverride ?: customTopicLock.value).trim()
            val zone = ZoneCatalog.findById(effectiveZoneId)
            val directVideoId = mediaApi.extractDirectVideoId(query)
            val isDirectYoutubeId = directVideoId != null
            val zoneAnchor = if (zone.id != "explore") {
                zone.keywords.firstOrNull().orEmpty()
            } else {
                ""
            }
            val safetyHint = if (isDirectYoutubeId) {
                query
            } else {
                buildString {
                    append(query)
                    if (topic.isNotEmpty() && !query.contains(topic, ignoreCase = true)) append(" $topic")
                    if (!isZoneBrowse && zoneAnchor.isNotEmpty() && !query.contains(zoneAnchor, ignoreCase = true)) {
                        append(" $zoneAnchor")
                    }
                    if (safety.kidsZone && !query.contains("kids", ignoreCase = true) && !query.contains("cartoon", ignoreCase = true)) {
                        append(" kids cartoon")
                    }
                    if (safety.islamicMode &&
                        !query.contains("islamic", ignoreCase = true) &&
                        !query.contains("waz", ignoreCase = true) &&
                        !query.contains("dua", ignoreCase = true) &&
                        !query.contains("quran", ignoreCase = true)
                    ) {
                        append(" islamic waz")
                    }
                }
            }
            val session = paginationTracker.beginNewSession(
                isTrending = false,
                searchHint = safetyHint,
                sortOption = sortOption,
                isZoneBrowse = isZoneBrowse,
                isRefresh = isRefresh
            )
            _uiState.update {
                it.copy(
                    rawFeed = emptyList(),
                    correctedSearchQuery = if (isZoneBrowse) "" else it.correctedSearchQuery,
                    originalSearchQuery = if (isZoneBrowse) "" else query,
                    searchSuggestions = if (isZoneBrowse) emptyList() else it.searchSuggestions,
                    unlistedDirectItem = if (isZoneBrowse || !isDirectYoutubeId) null else it.unlistedDirectItem,
                    isLoadingFeed = true,
                    isLoadingMoreFeed = false,
                    feedContinuationToken = "",
                    feedPage = 0,
                    feedRefreshSeed = session.refreshSeed,
                    hasMoreFeed = true,
                    feedError = null
                )
            }
            val pageResult = runCatching {
                mediaApi.searchVideosPage(
                    query = safetyHint,
                    sortOption = sortOption,
                    continuationToken = "",
                    page = 0,
                    refreshSeed = session.refreshSeed,
                    hl = safety.appLanguage.code,
                    countryFilter = safety.countryFilter,
                    verifiedOnly = safety.verifiedOnly,
                    isVoiceQuery = isVoiceQuery && !isZoneBrowse,
                    voiceAlternatives = if (isZoneBrowse) emptyList() else voiceAlternatives,
                    exactOnly = exactOnly || isZoneBrowse
                )
            }.getOrNull()
            if (!paginationTracker.isSessionActive(session.sessionId)) return@launch
            val rawIncoming = pageResult?.items.orEmpty().distinctBy { it.id }
            val itemsWithDirect = if (isDirectYoutubeId) {
                val matchedDirect = rawIncoming.firstOrNull { it.id == directVideoId }
                    ?: runCatching { mediaApi.fetchVideoById(directVideoId) }.getOrNull()
                    ?: MediaItem(
                        id = directVideoId,
                        title = "YouTube Video ($directVideoId)",
                        channel = "Unlisted / Direct Link",
                        thumbnailUrl = "https://i.ytimg.com/vi/$directVideoId/hqdefault.jpg",
                        source = MediaSource.YOUTUBE
                    )
                val combined = (listOf(matchedDirect) + rawIncoming.filterNot { it.id == directVideoId })
                    .distinctBy { it.id }
                ZoneCatalog.rankAndFilterByAuthenticity(
                    items = combined,
                    verifiedOnly = false,
                    countryFilter = CountryFilter.ALL,
                    query = ""
                )
            } else {
                ZoneCatalog.rankAndFilterByAuthenticity(
                    items = rawIncoming.filter { ZoneCatalog.matchesZoneCategory(it, effectiveZoneId, topic, safety) },
                    verifiedOnly = safety.verifiedOnly,
                    countryFilter = safety.countryFilter,
                    query = if (isZoneBrowse) "" else query
                )
            }
            val items = itemsWithDirect
            val nextCont = pageResult?.continuationToken.orEmpty().trim()
            val hasMore = pageResult?.hasMore ?: (items.size >= 4)
            val commit = paginationTracker.commitInitialPage(
                sessionId = session.sessionId,
                items = items,
                nextContinuation = nextCont,
                hasMore = hasMore
            )
            if (!commit.applied) return@launch
            val resolvedCorrection = if (!isZoneBrowse) {
                pageResult?.correctedQuery.orEmpty().trim().takeIf {
                    it.isNotBlank() && !it.equals(query, ignoreCase = true)
                }.orEmpty()
            } else ""
            val resolvedSuggestions = if (!isZoneBrowse) {
                pageResult?.suggestions.orEmpty().filterNot {
                    it.equals(query, ignoreCase = true) ||
                        it.equals(resolvedCorrection, ignoreCase = true) ||
                        ZoneCatalog.matchesCrossCountryBleed(it, safety.countryFilter, query)
                }.take(5)
            } else emptyList()
            collectLatestMoviesNatokForAutoShift(items)
            val finalFeedItems = if (isZoneBrowse && _uiState.value.activeZoneId == "movie_zone") {
                mergeAutoShiftedNewMovies(items)
            } else {
                items
            }
            val directControlItem = if (!isZoneBrowse && isDirectYoutubeId) {
                finalFeedItems.firstOrNull { it.id == directVideoId } ?: finalFeedItems.firstOrNull()
            } else null
            _uiState.update {
                it.copy(
                    rawFeed = finalFeedItems,
                    correctedSearchQuery = resolvedCorrection,
                    originalSearchQuery = if (isZoneBrowse) "" else query,
                    searchSuggestions = resolvedSuggestions,
                    unlistedDirectItem = directControlItem,
                    isLoadingFeed = false,
                    feedContinuationToken = commit.continuationToken,
                    feedPage = commit.page,
                    hasMoreFeed = commit.hasMore,
                    feedSourceLabel = pageResult?.source.orEmpty(),
                    feedError = if (finalFeedItems.isEmpty()) {
                        if (isDirectYoutubeId) {
                            "That YouTube video was blocked by your active safety/zone rules or unavailable."
                        } else {
                            "No videos matched \"$query\"."
                        }
                    } else null
                )
            }
            if (finalFeedItems.isNotEmpty()) {
                prefetchTopFeedStreamsInBackground(finalFeedItems, maxCount = 6, prewarmHeadCount = 3)
            }
            if (isZoneBrowse && _uiState.value.activeZoneId == "movie_zone") {
                lastNewMoviesFetchAtMs = System.currentTimeMillis()
                if (finalFeedItems.isNotEmpty()) {
                    autoVerifyTopNewMoviesInBackground(finalFeedItems.take(4))
                }
            }
        }
    }

    // Playlist CRUD & Playback
    fun openPlaylist(playlistId: Long?) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId) }
    }

    fun requestAddToPlaylist(item: MediaItem) {
        _uiState.update { it.copy(addToPlaylistTarget = item) }
    }

    fun dismissAddToPlaylist() {
        _uiState.update { it.copy(addToPlaylistTarget = null) }
    }

    fun createPlaylist(name: String, initialMedia: MediaItem? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val newId = playlistRepo.createPlaylist(clean)
            if (initialMedia != null) {
                playlistRepo.addMediaToPlaylist(newId, initialMedia)
                _uiState.update {
                    it.copy(
                        addToPlaylistTarget = null,
                        statusBanner = "Created \"$clean\" and added ${initialMedia.title.take(28)}."
                    )
                }
            } else {
                _uiState.update { it.copy(statusBanner = "Created playlist \"$clean\".") }
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            playlistRepo.renamePlaylist(playlistId, clean)
            _uiState.update { it.copy(statusBanner = "Renamed playlist to \"$clean\".") }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            playlistRepo.deletePlaylist(playlistId)
            _uiState.update { state ->
                state.copy(
                    selectedPlaylistId = if (state.selectedPlaylistId == playlistId) null else state.selectedPlaylistId,
                    statusBanner = "Deleted playlist."
                )
            }
        }
    }

    fun addMediaToPlaylist(playlistId: Long, playlistName: String, item: MediaItem) {
        viewModelScope.launch {
            val added = playlistRepo.addMediaToPlaylist(playlistId, item)
            _uiState.update {
                it.copy(
                    addToPlaylistTarget = null,
                    statusBanner = if (added) {
                        "Added to \"$playlistName\"."
                    } else {
                        "Already in \"$playlistName\"."
                    }
                )
            }
        }
    }

    fun removeItemFromPlaylist(itemId: Long) {
        viewModelScope.launch {
            playlistRepo.removePlaylistItem(itemId)
        }
    }

    fun movePlaylistItem(playlist: PlaylistWithItems, index: Int, direction: Int) {
        val ordered = playlist.orderedItems
        val targetIndex = index + direction
        if (index !in ordered.indices || targetIndex !in ordered.indices) return
        viewModelScope.launch {
            playlistRepo.swapItemsOrder(ordered[index], ordered[targetIndex])
        }
    }

    fun playPlaylistSequentially(playlist: PlaylistWithItems, startIndex: Int = 0) {
        val ordered = playlist.orderedItems.map { it.toMediaItem() }
        if (ordered.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Playlist \"${playlist.playlist.name}\" is empty.") }
            return
        }
        val safeIdx = startIndex.coerceIn(0, ordered.lastIndex)
        val first = ordered[safeIdx]
        val remaining = ordered.drop(safeIdx + 1)
        val isAudioOnly = first.mimeType?.startsWith("audio/", ignoreCase = true) == true
        val targetMode = if (isAudioOnly) PlaybackMode.MP3 else _uiState.value.playbackMode
        recordWatchHistory(first)
        _uiState.update {
            it.copy(
                currentMedia = first,
                directStreamFailedVideoId = null,
                playbackMode = targetMode,
                sponsorSegments = emptyList(),
                upNextQueue = remaining,
                isMiniPlayer = false,
                activeTab = MainTab.EXPLORE,
                statusBanner = "Playing \"${playlist.playlist.name}\" (${ordered.size} items)"
            )
        }
        if (targetMode == PlaybackMode.MP3) {
            startMp3BackgroundEngine(first, keepPlayerOpen = true)
        } else {
            BackgroundAudioController.stop(getApplication())
            val activeLang = _uiState.value.autoDubState.language
            if (activeLang != DubbingLanguage.OFF) {
                startAutoDubGeneration(first, activeLang)
            }
        }
    }

    fun playPlaylistShuffled(playlist: PlaylistWithItems) {
        val shuffled = playlist.orderedItems.map { it.toMediaItem() }.shuffled()
        if (shuffled.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Playlist \"${playlist.playlist.name}\" is empty.") }
            return
        }
        val first = shuffled.first()
        val isAudioOnly = first.mimeType?.startsWith("audio/", ignoreCase = true) == true
        val targetMode = if (isAudioOnly) PlaybackMode.MP3 else _uiState.value.playbackMode
        recordWatchHistory(first)
        _uiState.update {
            it.copy(
                currentMedia = first,
                directStreamFailedVideoId = null,
                playbackMode = targetMode,
                sponsorSegments = emptyList(),
                upNextQueue = shuffled.drop(1),
                isMiniPlayer = false,
                activeTab = MainTab.EXPLORE,
                statusBanner = "Shuffling \"${playlist.playlist.name}\" (${shuffled.size} items)"
            )
        }
        if (targetMode == PlaybackMode.MP3) {
            startMp3BackgroundEngine(first, keepPlayerOpen = true)
        } else {
            BackgroundAudioController.stop(getApplication())
            val activeLang = _uiState.value.autoDubState.language
            if (activeLang != DubbingLanguage.OFF) {
                startAutoDubGeneration(first, activeLang)
            }
        }
    }

    fun cyclePlaybackSpeed() {
        val steps = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val current = safetySettings.value.playbackSpeed
        val next = steps.firstOrNull { it > current + 0.01f } ?: steps.first()
        updateSafety { it.copy(playbackSpeed = next) }
        BackgroundAudioController.setSpeed(getApplication(), next)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerEndOfVideo = false,
                    statusBanner = "Sleep Timer turned off."
                )
            }
            return
        }
        startSleepTimerCountdown(minutes * 60, "Sleep Timer set for $minutes min.")
    }

    fun setSleepTimerEndOfVideo(enabled: Boolean) {
        sleepTimerJob?.cancel()
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepTimerEndOfVideo = enabled,
                statusBanner = if (enabled) {
                    "Sleep Timer: will pause at the end of this video."
                } else {
                    "Sleep Timer turned off."
                }
            )
        }
    }

    fun extendSleepTimerMinutes(extraMinutes: Int = 5) {
        val current = _uiState.value.sleepTimerRemainingSec ?: 0
        val nextTotal = (current + extraMinutes * 60).coerceAtLeast(60)
        startSleepTimerCountdown(nextTotal, "Sleep Timer extended (+$extraMinutes min).")
    }

    private fun startSleepTimerCountdown(totalSec: Int, banner: String) {
        sleepTimerJob?.cancel()
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = totalSec,
                sleepTimerEndOfVideo = false,
                statusBanner = banner
            )
        }
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                kotlinx.coroutines.delay(1000L)
                remaining--
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (BackgroundAudioController.state.value.isPlaying) {
                BackgroundAudioController.togglePlayPause(getApplication())
            }
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerEndOfVideo = false,
                    sleepTimerPauseTick = System.nanoTime(),
                    statusBanner = "Sleep Timer finished — playback paused."
                )
            }
        }
    }

    private fun recordWatchHistory(item: MediaItem) {
        if (com.example.util.Batch5PrivacyManager.loadSettings(getApplication()).incognitoMode) {
            return
        }
        viewModelScope.launch {
            runCatching { watchHistoryDao.recordWatch(WatchHistoryEntity.fromMediaItem(item)) }
        }
    }

    fun removeHistoryItem(mediaId: String) {
        viewModelScope.launch {
            watchHistoryDao.deleteById(mediaId)
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            watchHistoryDao.clearAll()
            _uiState.update { it.copy(statusBanner = "Watch history cleared.") }
        }
    }

    fun playAllOffline(items: List<OfflineMediaEntity>) {
        if (items.isEmpty()) return
        val mediaList = items.map { it.toMediaItem() }.let { list ->
            if (_uiState.value.shuffleOffline) list.shuffled() else list
        }
        val first = mediaList.first()
        val isAudioOnly = first.mimeType?.startsWith("audio/", ignoreCase = true) == true
        val targetMode = if (isAudioOnly) PlaybackMode.MP3 else _uiState.value.playbackMode
        recordWatchHistory(first)
        _uiState.update {
            it.copy(
                currentMedia = first,
                directStreamFailedVideoId = null,
                playbackMode = targetMode,
                sponsorSegments = emptyList(),
                upNextQueue = mediaList.drop(1),
                isMiniPlayer = false,
                activeTab = MainTab.EXPLORE,
                statusBanner = if (it.shuffleOffline) {
                    "Shuffling ${mediaList.size} offline file(s)"
                } else {
                    "Playing ${mediaList.size} offline file(s) sequentially"
                }
            )
        }
        if (targetMode == PlaybackMode.MP3) {
            startMp3BackgroundEngine(first, keepPlayerOpen = true)
        } else {
            BackgroundAudioController.stop(getApplication())
            val activeLang = _uiState.value.autoDubState.language
            if (activeLang != DubbingLanguage.OFF) {
                startAutoDubGeneration(first, activeLang)
            }
        }
    }

    fun playMedia(item: MediaItem, preferredMode: PlaybackMode? = null) {
        refreshThermalGuard()
        val isAudioOnly = item.mimeType?.startsWith("audio/", ignoreCase = true) == true
        val targetMode = preferredMode ?: if (isAudioOnly) PlaybackMode.MP3 else _uiState.value.playbackMode
        val changedMedia = _uiState.value.currentMedia?.id != item.id
        val wasFailedSameMedia = !changedMedia && _uiState.value.directStreamFailedVideoId == item.id
        val resolvedStartMs = if (item.startPositionMs > 0L) {
            item.startPositionMs.coerceAtLeast(0L)
        } else if (changedMedia || wasFailedSameMedia) {
            (recentPlaybackPositionsMs[item.id] ?: 0L).coerceAtLeast(0L)
        } else {
            lastKnownPlaybackPositionMs.coerceAtLeast(recentPlaybackPositionsMs[item.id] ?: 0L)
        }
        if (changedMedia || wasFailedSameMedia) {
            summaryJob?.cancel()
            movieVerifyJob?.cancel()
            directStreamJob?.cancel()
            activeDirectStreamVideoId = null
            lastKnownPlaybackPositionMs = resolvedStartMs
            lastKnownForegroundPlaying = false
        }
        // 0ms Instant Cache Hit: if background preloader already resolved this YouTube video, launch DIRECT_STREAM immediately!
        val instantCachedMedia = if (targetMode == PlaybackMode.MP4 && item.source == MediaSource.YOUTUBE && !wasFailedSameMedia) {
            mediaApi.getCachedStreamFor(item.id, preferAudioOnly = false)?.let { cached ->
                buildDirectMediaFromStreams(item, cached, resolvedStartMs)
            }
        } else null
        // Only cancel background feed prefetch sockets when cache missed so user's tapped video gets 100% network priority
        if (instantCachedMedia == null) {
            feedPrefetchJob?.cancel()
        }
        val launchMedia = instantCachedMedia ?: if (resolvedStartMs > 0L && item.startPositionMs <= 0L) {
            item.copy(startPositionMs = resolvedStartMs)
        } else {
            item
        }

        recordWatchHistory(item)
        _uiState.update {
            it.copy(
                currentMedia = launchMedia,
                directStreamFailedVideoId = null,
                isDirectStreamLoading = targetMode == PlaybackMode.MP4 && launchMedia.source == MediaSource.YOUTUBE,
                streamRetryAttempt = 0,
                streamStateFeedback = "",
                playbackMode = targetMode,
                sponsorSegments = emptyList(),
                isMiniPlayer = false,
                activeTab = MainTab.EXPLORE,
                mirrorProbeStatus = com.example.data.MirrorProbeStatus(),
                videoSummaryState = if (changedMedia) {
                    val cacheKey = "${item.id}_${safetySettings.value.appLanguage.name}"
                    videoSummaryCache[cacheKey]?.copy(isExpanded = false, isLoading = false, error = null)
                        ?: VideoSummaryState()
                } else {
                    it.videoSummaryState
                },
                movieVerificationState = if (changedMedia) {
                    movieVerificationCache[item.id]?.copy(isExpanded = false, isLoading = false, error = null)
                        ?: MovieVerificationState(videoId = item.id)
                } else {
                    it.movieVerificationState
                }
            )
        }
        if (targetMode == PlaybackMode.MP3) {
            dubJob?.cancel()
            sponsorJob?.cancel()
            directStreamJob?.cancel()
            activeDirectStreamVideoId = null
            val bg = backgroundPlayback.value
            if (bg.error == null &&
                (bg.isActive || bg.isPreparing) &&
                bg.mediaId == item.id &&
                resolvedStartMs <= 0L
            ) {
                lastBackgroundMedia = launchMedia
                return
            }
            startMp3BackgroundEngine(launchMedia, keepPlayerOpen = true, startPositionMs = resolvedStartMs)
        } else {
            mp3EngineJob?.cancel()
            BackgroundAudioController.stop(getApplication())
            val activeLang = _uiState.value.autoDubState.language
            if (activeLang != DubbingLanguage.OFF) {
                startAutoDubGeneration(launchMedia, activeLang)
            }
            if (launchMedia.source == MediaSource.YOUTUBE) {
                retryDirectStream(launchMedia, silent = !wasFailedSameMedia, fastStartup = true)
                prewarmUpcomingVideosAfter(item.id)
            } else if (instantCachedMedia != null) {
                // Already started in 0ms from background cache — pre-warm next 2 videos!
                prewarmUpcomingVideosAfter(item.id)
            }
            if (item.source == MediaSource.YOUTUBE) {
                scheduleWifiSmartPlaybackBackup(item)
            }
        }
    }

    private fun prewarmUpcomingVideosAfter(activeVideoId: String) {
        val state = _uiState.value
        val feed = state.rawFeed
        val curIdx = feed.indexOfFirst { it.id == activeVideoId }
        val nextFromFeed = if (curIdx >= 0) {
            feed.drop(curIdx + 1).take(3)
        } else {
            feed.filter { it.id != activeVideoId }.take(3)
        }
        val appCtx = getApplication<android.app.Application>()
        val isWifi = runCatching { mediaApi.isUnmeteredWifi(appCtx) }.getOrDefault(false)
        val downKbps = runCatching {
            val cm = appCtx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            caps?.linkDownstreamBandwidthKbps ?: 0
        }.getOrDefault(0)
        // Scale background next-video loading across 2G / 3G / 4G / 5G / Wi-Fi
        val maxTargets = when {
            isWifi || downKbps >= 10_000 -> 3
            downKbps >= 3_000 -> 2
            else -> 1 // 3G and 2G still pre-resolve next 1 video safely
        }
        val headPrewarmLimit = when {
            isWifi || downKbps >= 10_000 -> 2
            downKbps >= 1_000 -> 1
            else -> 0 // 2G: URL metadata only (0 heavy head bytes so active video never stalls)
        }
        val targets = (state.upNextQueue.take(2) + nextFromFeed)
            .filter { it.id != activeVideoId && it.source == MediaSource.YOUTUBE && UrlSecurity.isValidYouTubeId(it.id) }
            .distinctBy { it.id }
            .take(maxTargets)
        if (targets.isEmpty()) return
        upcomingPrewarmJob?.cancel()
        upcomingPrewarmJob = viewModelScope.launch(Dispatchers.IO) {
            delay(if (isWifi || downKbps >= 10_000) 1800L else 2800L)
            if (_uiState.value.currentMedia?.id != activeVideoId) return@launch
            if (_uiState.value.isDirectStreamLoading) {
                delay(2400L)
                if (_uiState.value.currentMedia?.id != activeVideoId || _uiState.value.isDirectStreamLoading) return@launch
            }
            for ((idx, nextItem) in targets.withIndex()) {
                if (_uiState.value.currentMedia?.id != activeVideoId) break
                if (_uiState.value.isDirectStreamLoading) break
                val snap = _thermalGuard.value
                val s = safetySettings.value
                val streams = mediaApi.getCachedStreamFor(nextItem.id)
                    ?: runCatching {
                        mediaApi.fetchDirectStreams(
                            videoId = nextItem.id,
                            fastStartup = true,
                            forceFresh = false,
                            maxPreferredHeightPx = snap.effectiveMaxHeightPx,
                            preferSmooth1080p = s.smooth1080pEnabled && s.hdClarity
                        )
                    }.getOrNull()
                if (streams != null && streams.videoCandidates.isNotEmpty()) {
                    if (idx < headPrewarmLimit) {
                        runCatching { mediaApi.prewarmVideoStreamHead(nextItem.id, streams) }
                    }
                    _uiState.update { st ->
                        val updated = (st.prebufferedVideoIds + nextItem.id).toList().takeLast(40).toSet()
                        st.copy(prebufferedVideoIds = updated)
                    }
                }
            }
        }
    }

    /**
     * Wi-Fi Smart Playback Backup: when watching a YouTube video on unmetered Wi-Fi,
     * waits 6 seconds to confirm active viewing and silently buffers a local offline backup copy
     * so playback stays uninterrupted on network drops or future replays.
     */
    private fun scheduleWifiSmartPlaybackBackup(item: MediaItem) {
        wifiBackupJob?.cancel()
        if (item.source != MediaSource.YOUTUBE || !UrlSecurity.isValidYouTubeId(item.id)) return
        if (item.durationText.equals("LIVE", ignoreCase = true)) return
        if (item.durationSec > 5400L) return // skip ultra-long 90m+ streams from auto background backup
        if (wifiBackedUpIds.contains(item.id)) return
        if (offlineMedia.value.any { it.id == item.id }) return

        wifiBackupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(6_000L)
            if (_uiState.value.currentMedia?.id != item.id) return@launch
            if (_uiState.value.isDownloading) return@launch
            val appCtx = getApplication<Application>()
            if (!mediaApi.isUnmeteredWifi(appCtx)) return@launch
            if (offlineMedia.value.any { it.id == item.id }) return@launch
            wifiBackedUpIds.add(item.id)
            runCatching {
                val backupRes = mediaApi.downloadMedia(
                    context = appCtx,
                    item = item,
                    format = "mp4",
                    destination = com.example.model.DownloadDestination.OFFLINE_APP,
                    quality = DownloadQuality.SD_360,
                    onProgress = { /* silent background Wi-Fi backup */ }
                )
                if (backupRes.ok && backupRes.offlineEntity != null) {
                    offlineRepo.saveEntity(backupRes.offlineEntity)
                }
            }
        }
    }

    fun switchPlaybackMode(mode: PlaybackMode, startPositionMs: Long = 0L) {
        val current = _uiState.value.currentMedia
        val resumeMs = startPositionMs.coerceAtLeast(0L)
        if (current == null) {
            _uiState.update { it.copy(playbackMode = mode, directStreamFailedVideoId = null, isDirectStreamLoading = false) }
            return
        }
        if (mode == PlaybackMode.MP3) {
            dubJob?.cancel()
            sponsorJob?.cancel()
            directStreamJob?.cancel()
            activeDirectStreamVideoId = null
            _uiState.update {
                it.copy(
                    playbackMode = mode,
                    directStreamFailedVideoId = null,
                    isDirectStreamLoading = false,
                    streamRetryAttempt = 0,
                    streamStateFeedback = "",
                    mirrorProbeStatus = com.example.data.MirrorProbeStatus(),
                    currentMedia = current.copy(startPositionMs = resumeMs)
                )
            }
            startMp3BackgroundEngine(current, keepPlayerOpen = true, startPositionMs = resumeMs)
        } else {
            mp3EngineJob?.cancel()
            val instantCached = if (current.source == MediaSource.YOUTUBE) {
                mediaApi.getCachedStreamFor(current.id, preferAudioOnly = false)?.let { cached ->
                    buildDirectMediaFromStreams(current, cached, resumeMs)
                }
            } else null
            val updatedCurrent = instantCached ?: current.copy(startPositionMs = resumeMs)
            _uiState.update {
                it.copy(
                    playbackMode = mode,
                    directStreamFailedVideoId = null,
                    isDirectStreamLoading = updatedCurrent.source == MediaSource.YOUTUBE,
                    streamRetryAttempt = 0,
                    streamStateFeedback = "",
                    prebufferedVideoIds = if (instantCached != null) {
                        (it.prebufferedVideoIds + current.id).toList().takeLast(40).toSet()
                    } else {
                        it.prebufferedVideoIds
                    },
                    mirrorProbeStatus = com.example.data.MirrorProbeStatus(),
                    currentMedia = updatedCurrent
                )
            }
            BackgroundAudioController.stop(getApplication())
            if (updatedCurrent.source == MediaSource.YOUTUBE) {
                retryDirectStream(updatedCurrent, silent = true, fastStartup = true)
            } else if (instantCached != null) {
                prewarmUpcomingVideosAfter(current.id)
            }
        }
    }

    fun closePlayer(stopBackgroundAudio: Boolean = true) {
        _uiState.value.currentMedia?.id?.let { activeId ->
            if (lastKnownPlaybackPositionMs > 1_500L) {
                recentPlaybackPositionsMs[activeId] = lastKnownPlaybackPositionMs
            }
        }
        dubJob?.cancel()
        summaryJob?.cancel()
        sponsorJob?.cancel()
        directStreamJob?.cancel()
        activeDirectStreamVideoId = null
        lastKnownPlaybackPositionMs = 0L
        lastKnownForegroundPlaying = false
        if (stopBackgroundAudio) {
            mp3EngineJob?.cancel()
            lastBackgroundMedia = null
            BackgroundAudioController.stop(getApplication())
        }
        _uiState.update {
            it.copy(
                currentMedia = null,
                directStreamFailedVideoId = null,
                isDirectStreamLoading = false,
                streamRetryAttempt = 0,
                streamStateFeedback = "",
                sponsorSegments = emptyList(),
                isMiniPlayer = false,
                mirrorProbeStatus = com.example.data.MirrorProbeStatus(),
                videoSummaryState = VideoSummaryState(),
                autoDubState = it.autoDubState.copy(
                    isLoading = false,
                    muteOriginalAudio = false,
                    cues = emptyList(),
                    statusText = null,
                    errorText = null
                )
            )
        }
    }

    fun startBackgroundPlay(item: MediaItem, startPositionMs: Long = 0L) {
        val bgState = backgroundPlayback.value
        val ui = _uiState.value
        if (ui.playbackMode == PlaybackMode.MP3 &&
            bgState.error == null &&
            (bgState.isActive || bgState.isPreparing) &&
            bgState.mediaId == item.id
        ) {
            lastBackgroundMedia = item
            closePlayer(stopBackgroundAudio = false)
            return
        }
        startMp3BackgroundEngine(item, keepPlayerOpen = false, startPositionMs = startPositionMs)
    }

    fun reopenBackgroundPlayer() {
        val bg = backgroundPlayback.value
        val target = lastBackgroundMedia
            ?: _uiState.value.currentMedia
            ?: bg.mediaId.takeIf { it.isNotBlank() }?.let { id ->
                MediaItem(
                    id = id,
                    title = bg.title.ifBlank { "Background Audio" },
                    channel = bg.channel.ifBlank { "Background Stream" },
                    thumbnailUrl = if (UrlSecurity.isValidYouTubeId(id)) {
                        "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                    } else "",
                    durationText = MediaApiClient.formatDuration(bg.durationMs / 1000L),
                    durationSec = bg.durationMs / 1000L,
                    source = MediaSource.YOUTUBE
                )
            }
            ?: return
        _uiState.update {
            it.copy(
                currentMedia = target,
                playbackMode = PlaybackMode.MP3,
                isMiniPlayer = false,
                activeTab = MainTab.EXPLORE
            )
        }
    }

    private fun startMp3BackgroundEngine(
        item: MediaItem,
        keepPlayerOpen: Boolean,
        startPositionMs: Long = 0L
    ) {
        mp3EngineJob?.cancel()
        lastBackgroundMedia = item
        val speed = safetySettings.value.playbackSpeed
        mp3EngineJob = viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = null) }
            if (item.source == MediaSource.OFFLINE_LOCAL && !item.localFilePath.isNullOrBlank()) {
                if (!keepPlayerOpen) closePlayer(stopBackgroundAudio = false)
                BackgroundAudioController.start(
                    context = getApplication(),
                    title = item.title,
                    channel = item.channel,
                    sourceUrlOrPath = item.localFilePath,
                    mediaId = item.id,
                    startPositionMs = startPositionMs,
                    playbackSpeed = speed
                )
                return@launch
            }
            val cachedAudioStreams = mediaApi.getCachedStreamFor(item.id, preferAudioOnly = true)
            val preloadedItemUrls = buildList {
                val au = item.audioUrl?.trim().orEmpty()
                if (au.startsWith("http")) add(au)
                item.streamCandidates.forEach { u ->
                    if (u.startsWith("http") && none { it == u }) add(u)
                }
            }
            val streams = if (cachedAudioStreams != null) {
                cachedAudioStreams
            } else if (preloadedItemUrls.isNotEmpty()) {
                val defaultUa = item.streamUserAgents.firstOrNull().orEmpty()
                val audioUrls = listOfNotNull(item.audioUrl?.trim()?.takeIf { it.startsWith("http") })
                val videoUrls = item.streamCandidates.filter { it.startsWith("http") && it !in audioUrls }
                com.example.data.StreamUrlsResult(
                    streamUrl = preloadedItemUrls.first(),
                    audioUrl = audioUrls.firstOrNull(),
                    audioCandidates = audioUrls.map {
                        if (defaultUa.isNotBlank()) {
                            com.example.data.StreamCandidate(
                                url = it,
                                mimeType = "audio/mp4",
                                isAudioOnly = true,
                                qualityLabel = "Audio",
                                userAgent = defaultUa
                            )
                        } else {
                            com.example.data.StreamCandidate(
                                url = it,
                                mimeType = "audio/mp4",
                                isAudioOnly = true,
                                qualityLabel = "Audio"
                            )
                        }
                    },
                    videoCandidates = videoUrls.mapIndexed { idx, u ->
                        val ua = item.streamUserAgents.getOrNull(idx).orEmpty()
                        if (ua.isNotBlank()) {
                            com.example.data.StreamCandidate(
                                url = u,
                                mimeType = "video/mp4",
                                isAudioOnly = false,
                                qualityLabel = "Stream",
                                userAgent = ua
                            )
                        } else {
                            com.example.data.StreamCandidate(
                                url = u,
                                mimeType = "video/mp4",
                                isAudioOnly = false,
                                qualityLabel = "Stream"
                            )
                        }
                    }
                )
            } else {
                val snap = _thermalGuard.value
                val s = safetySettings.value
                mediaApi.fetchDirectStreams(
                    videoId = item.id,
                    fastStartup = true,
                    preferAudioOnly = true,
                    maxPreferredHeightPx = snap.effectiveMaxHeightPx,
                    preferSmooth1080p = s.smooth1080pEnabled && s.hdClarity,
                    onMirrorProbeStatus = { probe ->
                        _uiState.update { it.copy(mirrorProbeStatus = probe) }
                    }
                )
            }
            // Prioritize high-bitrate M4A/AAC audio candidates, then MP4 video candidates as reliable fallback.
            // Skip redundant HEAD probing here because BackgroundAudioService's AudioStreamPreloader
            // already validates & prebuffers 500KB with instant candidate failover.
            val orderedCandidates = (streams.audioCandidates + streams.videoCandidates).distinctBy { it.url }
            val primary = orderedCandidates.firstOrNull()
            if (primary != null) {
                // Single-audio-engine guard: never launch background audio if user switched back to MP4 or closed player
                if (keepPlayerOpen && (_uiState.value.playbackMode != PlaybackMode.MP3 || _uiState.value.currentMedia?.id != item.id)) {
                    return@launch
                }
                if (!keepPlayerOpen) closePlayer(stopBackgroundAudio = false)
                val fallbacks = orderedCandidates.filter { it.url != primary.url }.take(8)
                BackgroundAudioController.start(
                    context = getApplication(),
                    title = item.title,
                    channel = item.channel,
                    sourceUrlOrPath = primary.url,
                    userAgent = primary.userAgent,
                    mediaId = item.id,
                    fallbackUrls = fallbacks.map { it.url },
                    fallbackUserAgents = fallbacks.map { it.userAgent },
                    startPositionMs = startPositionMs,
                    playbackSpeed = speed
                )
                _uiState.update { it.copy(statusBanner = null) }
            } else {
                BackgroundAudioController.update {
                    BackgroundPlaybackState(
                        isActive = false,
                        isPlaying = false,
                        isPreparing = false,
                        mediaId = item.id,
                        title = item.title,
                        channel = item.channel,
                        positionMs = startPositionMs.coerceAtLeast(0L),
                        durationMs = 0L,
                        error = "Audio stream unavailable for this video right now. Tap Retry or switch to MP4."
                    )
                }
                _uiState.update { state ->
                    if (!keepPlayerOpen && item.source == MediaSource.YOUTUBE) {
                        state.copy(
                            currentMedia = item,
                            playbackMode = PlaybackMode.MP3,
                            isMiniPlayer = false,
                            activeTab = MainTab.EXPLORE
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun toggleBackgroundPlayPause() {
        val bg = backgroundPlayback.value
        if (bg.error != null || (!bg.isActive && !bg.isPreparing)) {
            val target = lastBackgroundMedia ?: _uiState.value.currentMedia
            if (target != null) {
                val keepOpen = _uiState.value.currentMedia != null && _uiState.value.playbackMode == PlaybackMode.MP3
                startMp3BackgroundEngine(target, keepPlayerOpen = keepOpen, startPositionMs = bg.positionMs)
                return
            }
        }
        BackgroundAudioController.togglePlayPause(getApplication())
    }

    fun stopBackgroundPlay() {
        mp3EngineJob?.cancel()
        lastBackgroundMedia = null
        BackgroundAudioController.stop(getApplication())
    }

    fun cycleFaceBlurMode() {
        val next = when (safetySettings.value.faceBlurMode) {
            FaceBlurMode.OFF -> FaceBlurMode.WOMEN_FACES
            FaceBlurMode.WOMEN_FACES -> FaceBlurMode.MEN_FACES
            FaceBlurMode.MEN_FACES -> FaceBlurMode.ALL_FACES
            FaceBlurMode.ALL_FACES -> FaceBlurMode.FULL_BLUR
            FaceBlurMode.FULL_BLUR -> FaceBlurMode.OFF
        }
        applyFaceBlurMode(next)
    }

    fun toggleWomenFaceBlur() {
        val cur = safetySettings.value.faceBlurMode
        // Targeted gender toggles strictly exit FULL_BLUR and never activate full-frame blur
        val currentMenEnabled = if (cur.isFullFrameBlurEnabled) false else cur.isMenBlurEnabled
        val nextWomenEnabled = if (cur.isFullFrameBlurEnabled) true else !cur.isWomenBlurEnabled
        val next = FaceBlurMode.fromGenderTogglesStrict(
            isWomenBlurEnabled = nextWomenEnabled,
            isMenBlurEnabled = currentMenEnabled
        )
        applyFaceBlurMode(next)
    }

    fun toggleMenFaceBlur() {
        val cur = safetySettings.value.faceBlurMode
        // Targeted gender toggles strictly exit FULL_BLUR and never activate full-frame blur
        val currentWomenEnabled = if (cur.isFullFrameBlurEnabled) false else cur.isWomenBlurEnabled
        val nextMenEnabled = if (cur.isFullFrameBlurEnabled) true else !cur.isMenBlurEnabled
        val next = FaceBlurMode.fromGenderTogglesStrict(
            isWomenBlurEnabled = currentWomenEnabled,
            isMenBlurEnabled = nextMenEnabled
        )
        applyFaceBlurMode(next)
    }

    fun applyFaceBlurMode(mode: FaceBlurMode) {
        updateSafety { it.copy(faceBlurMode = mode) }
    }

    fun toggleAutoSponsorSkip() {
        updateSafety { it.copy(autoSponsorSkip = false) }
        sponsorJob?.cancel()
        _uiState.update { it.copy(sponsorSegments = emptyList()) }
    }

    fun toggleBilingualCaptions() {
        val next = !safetySettings.value.bilingualCaptions
        updateSafety { it.copy(bilingualCaptions = next) }
    }

    fun toggleBlockShorts() {
        val next = !safetySettings.value.blockShorts
        updateSafety { it.copy(blockShorts = next) }
    }

    fun toggleBlockFakeVideos() {
        val next = !safetySettings.value.blockFakeVideos
        updateSafety { it.copy(blockFakeVideos = next) }
    }

    fun toggleBlockTrailers() {
        val next = !safetySettings.value.blockTrailers
        updateSafety { it.copy(blockTrailers = next) }
    }

    fun toggleBlockRoasting() {
        val next = !safetySettings.value.blockRoasting
        updateSafety { it.copy(blockRoasting = next) }
    }

    fun toggleBlockExplainClickbait() {
        val next = !safetySettings.value.blockExplainClickbait
        updateSafety { it.copy(blockExplainClickbait = next) }
    }

    fun updateVideoQuality(mode: VideoQualityMode, autoRecover: Boolean, locked: Boolean) {
        updateSafety {
            it.copy(
                videoQualityMode = mode,
                autoRecoverResolution = autoRecover,
                isResolutionLocked = locked
            )
        }
    }

    fun allowCurrentShieldBlockedOnce() {
        val curId = _uiState.value.currentMedia?.id
        if (!curId.isNullOrBlank()) {
            shieldAllowedOnceIds.add(curId)
        }
        _activeShieldBlock.value = null
    }

    fun clearShieldBlockForNextVideo() {
        shieldAiJob?.cancel()
        _activeShieldBlock.value = null
    }

    fun runPlaytimeShieldAiScan(item: MediaItem, liveFrame: Bitmap? = null) {
        val safety = safetySettings.value
        if (item.id.isBlank() || item.id in shieldAllowedOnceIds) {
            if (liveFrame != null && !liveFrame.isRecycled) liveFrame.recycle()
            return
        }
        if (!safety.blockExplainClickbait && !safety.blockFakeVideos) {
            if (liveFrame != null && !liveFrame.isRecycled) liveFrame.recycle()
            return
        }
        shieldAiJob?.cancel()
        shieldAiJob = viewModelScope.launch {
            try {
                val earlyCaption = _uiState.value.autoDubState.cues
                    .take(6)
                    .joinToString(" ") { cue -> cue.originalText.ifBlank { cue.dubbedText } }
                    .take(500)
                val frames = if (liveFrame != null && !liveFrame.isRecycled) listOf(liveFrame) else emptyList()
                val verdict = contentShieldAi.analyzePlayback(
                    item = item,
                    earlyCaptionSnippet = earlyCaption,
                    liveFrames = frames
                ) ?: return@launch
                if (_uiState.value.currentMedia?.id != item.id || item.id in shieldAllowedOnceIds) return@launch
                val shouldBlock = verdict.shouldBlock && when (verdict.category) {
                    ShieldBlockCategory.FAKE_THUMBNAIL -> safety.blockFakeVideos
                    ShieldBlockCategory.TRAILER -> safety.blockTrailers
                    ShieldBlockCategory.ROAST -> safety.blockRoasting
                    ShieldBlockCategory.EXPLAIN_RECAP, ShieldBlockCategory.CLICKBAIT_HOOK ->
                        safety.blockExplainClickbait || (safety.blockFakeVideos && verdict.confidence >= 0.90f)
                    ShieldBlockCategory.SAFE -> false
                }
                if (shouldBlock) {
                    _activeShieldBlock.value = verdict.category to verdict.reasonBn.ifBlank { verdict.category.labelBn }
                }
            } finally {
                if (liveFrame != null && !liveFrame.isRecycled) liveFrame.recycle()
            }
        }
    }

    fun togglePriorityChannel(channelName: String) {
        val clean = channelName.trim()
        if (clean.isEmpty()) return
        val current = safetySettings.value.priorityChannels
        val exists = current.any { it.equals(clean, ignoreCase = true) }
        val updated = if (exists) {
            current.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        } else {
            current + clean
        }
        updateSafety { it.copy(priorityChannels = updated) }
        _uiState.update {
            it.copy(
                statusBanner = if (exists) "Removed \"$clean\" from Priority Feed."
                else "Pinned \"$clean\" to Priority Feed — their videos load first!"
            )
        }
    }

    fun toggleSubscribeChannel(channelName: String) {
        val clean = channelName.trim()
        if (clean.isEmpty()) return
        val current = safetySettings.value.subscribedChannels
        val exists = current.any { it.equals(clean, ignoreCase = true) }
        val updated = if (exists) {
            current.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        } else {
            current + clean
        }
        updateSafety { it.copy(subscribedChannels = updated) }
        _uiState.update {
            it.copy(
                statusBanner = if (exists) "Unsubscribed from $clean"
                else "Subscribed to $clean (saved locally — no login needed)"
            )
        }
    }

    fun browseSubscribedChannel(channelName: String) {
        val clean = channelName.trim()
        if (clean.isEmpty()) return
        _uiState.update { it.copy(activeTab = MainTab.EXPLORE) }
        updateSearchQuery(clean)
        submitSearch()
    }

    private fun loadSponsorSegmentsFor(item: MediaItem) {
        sponsorJob?.cancel()
        _uiState.update { it.copy(sponsorSegments = emptyList()) }
    }

    @Volatile
    private var lastKnownPlaybackPositionMs: Long = 0L

    @Volatile
    private var lastKnownForegroundPlaying: Boolean = false

    private fun clearPlaybackResume(mediaId: String) {
        recentPlaybackPositionsMs.remove(mediaId)
        persistPlaybackPositionsIfDue(force = true)
    }

    fun reportPlaybackProgress(mediaId: String, positionMs: Long, isPlaying: Boolean) {
        val current = _uiState.value.currentMedia
        val knownDurMs = if (current?.id == mediaId && current.durationSec > 0) {
            current.durationSec * 1000L
        } else {
            0L
        }
        if (knownDurMs > 0L && positionMs >= (knownDurMs * 95L) / 100L) {
            clearPlaybackResume(mediaId)
        } else if (positionMs > 1_500L) {
            recentPlaybackPositionsMs[mediaId] = positionMs
            persistPlaybackPositionsIfDue(force = !isPlaying)
        }
        if (current?.id == mediaId) {
            if (positionMs >= 0L) lastKnownPlaybackPositionMs = positionMs
            lastKnownForegroundPlaying = isPlaying
        }
    }

    fun isCurrentlyPlayingAnyEngine(): Boolean {
        val ui = _uiState.value
        if (ui.currentMedia == null) return backgroundPlayback.value.isPlaying
        return if (ui.playbackMode == PlaybackMode.MP3) {
            backgroundPlayback.value.isPlaying || backgroundPlayback.value.isPreparing
        } else {
            lastKnownForegroundPlaying
        }
    }

    /**
     * Smoothly hands off active MP4/PiP playback to background MP3 audio when the device screen
     * turns off so only ONE audio engine plays (zero dual audio) with full lock-screen controls.
     */
    fun handoffCurrentVideoToMp3ForScreenOff() {
        val ui = _uiState.value
        val media = ui.currentMedia ?: return
        if (ui.playbackMode == PlaybackMode.MP3) {
            // MP3 mode already runs in BackgroundAudioService with PARTIAL_WAKE_LOCK; nothing to duplicate.
            return
        }
        val resumeMs = lastKnownPlaybackPositionMs.coerceAtLeast(media.startPositionMs)
        switchPlaybackMode(PlaybackMode.MP3, resumeMs)
    }

    fun setMiniPlayer(minimized: Boolean) {
        _uiState.update {
            if (it.currentMedia == null) it.copy(isMiniPlayer = false)
            else it.copy(isMiniPlayer = minimized)
        }
    }

    fun toggleMiniPlayer() {
        _uiState.update { it.copy(isMiniPlayer = !it.isMiniPlayer) }
    }

    fun playNext() {
        val state = _uiState.value
        var selectedNext: MediaItem? = null
        var updatedQueueOverride: List<MediaItem>? = null
        if (state.upNextQueue.isNotEmpty()) {
            selectedNext = state.upNextQueue.first()
            updatedQueueOverride = state.upNextQueue.drop(1)
        } else {
            val current = state.currentMedia
            val offlineList = offlineMedia.value
            if (current?.source == MediaSource.OFFLINE_LOCAL && offlineList.isNotEmpty()) {
                val currentIdx = offlineList.indexOfFirst { it.id == current.id }
                val nextIdx = if (state.shuffleOffline) {
                    offlineList.indices.random()
                } else {
                    (currentIdx + 1) % offlineList.size
                }
                selectedNext = offlineList[nextIdx].toMediaItem()
            } else {
                val visibleFeed = getFilteredFeed()
                if (visibleFeed.isNotEmpty()) {
                    val idx = visibleFeed.indexOfFirst { it.id == current?.id }
                    selectedNext = visibleFeed[(idx + 1) % visibleFeed.size]
                }
            }
        }

        if (selectedNext != null) {
            transitionToResolvedTrack(
                target = selectedNext,
                upNextQueueOverride = updatedQueueOverride
            )
        }
    }

    fun playPrevious() {
        val state = _uiState.value
        val current = state.currentMedia
        val currentId = current?.id
        var selectedPrev: MediaItem? = null

        val offlineList = offlineMedia.value
        if (current?.source == MediaSource.OFFLINE_LOCAL && offlineList.isNotEmpty()) {
            val currentIdx = offlineList.indexOfFirst { it.id == currentId }
            val prevIdx = if (currentIdx <= 0) offlineList.lastIndex else currentIdx - 1
            selectedPrev = offlineList[prevIdx].toMediaItem()
        } else {
            val historyItems = watchHistory.value
                .filter { it.mediaId != currentId }
            if (historyItems.isNotEmpty()) {
                selectedPrev = historyItems.first().toMediaItem()
            } else {
                val visibleFeed = getFilteredFeed()
                if (visibleFeed.isNotEmpty()) {
                    val idx = visibleFeed.indexOfFirst { it.id == currentId }
                    val prevIdx = if (idx <= 0) visibleFeed.lastIndex else idx - 1
                    selectedPrev = visibleFeed[prevIdx]
                }
            }
        }

        if (selectedPrev != null) {
            transitionToResolvedTrack(target = selectedPrev)
        }
    }

    private fun transitionToResolvedTrack(
        target: MediaItem,
        upNextQueueOverride: List<MediaItem>? = null,
        statusBannerOverride: String? = null
    ) {
        feedPrefetchJob?.cancel()
        directStreamJob?.cancel()
        activeDirectStreamVideoId = null
        lastKnownPlaybackPositionMs = target.startPositionMs.coerceAtLeast(0L)
        lastKnownForegroundPlaying = false

        val isMp3Mode = _uiState.value.playbackMode == PlaybackMode.MP3
        val instantCachedMedia = if (!isMp3Mode && target.source == MediaSource.YOUTUBE) {
            mediaApi.getCachedStreamFor(target.id, preferAudioOnly = false)?.let { cached ->
                buildDirectMediaFromStreams(target, cached, target.startPositionMs)
            }
        } else null
        val launchMedia = instantCachedMedia ?: target

        recordWatchHistory(target)
        _uiState.update { st ->
            st.copy(
                currentMedia = launchMedia,
                directStreamFailedVideoId = null,
                isDirectStreamLoading = !isMp3Mode && launchMedia.source == MediaSource.YOUTUBE,
                streamRetryAttempt = 0,
                streamStateFeedback = "",
                prebufferedVideoIds = if (instantCachedMedia != null) {
                    (st.prebufferedVideoIds + target.id).toList().takeLast(40).toSet()
                } else {
                    st.prebufferedVideoIds
                },
                sponsorSegments = emptyList(),
                mirrorProbeStatus = com.example.data.MirrorProbeStatus(),
                upNextQueue = upNextQueueOverride ?: st.upNextQueue,
                statusBanner = statusBannerOverride ?: st.statusBanner
            )
        }

        if (isMp3Mode) {
            startMp3BackgroundEngine(target, keepPlayerOpen = true, startPositionMs = target.startPositionMs)
        } else {
            mp3EngineJob?.cancel()
            BackgroundAudioController.stop(getApplication())
            val activeLang = _uiState.value.autoDubState.language
            if (activeLang != DubbingLanguage.OFF) {
                startAutoDubGeneration(launchMedia, activeLang)
            }
            if (launchMedia.source == MediaSource.YOUTUBE) {
                retryDirectStream(target, silent = true, fastStartup = true)
            } else if (instantCachedMedia != null) {
                prewarmUpcomingVideosAfter(target.id)
            }
            if (target.source == MediaSource.YOUTUBE) {
                scheduleWifiSmartPlaybackBackup(target)
            }
        }
    }

    fun onVideoEnded() {
        val state = _uiState.value
        state.currentMedia?.id?.let { clearPlaybackResume(it) }
        if (state.sleepTimerEndOfVideo) {
            sleepTimerJob?.cancel()
            if (BackgroundAudioController.state.value.isPlaying) {
                BackgroundAudioController.togglePlayPause(getApplication())
            }
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerEndOfVideo = false,
                    sleepTimerPauseTick = System.nanoTime(),
                    statusBanner = "Sleep Timer: paused at end of video."
                )
            }
            return
        }
        val current = state.currentMedia
        val visibleFeed = getFilteredFeed()
        if (safetySettings.value.autoQueue && current?.source != MediaSource.OFFLINE_LOCAL && visibleFeed.isNotEmpty()) {
            val curIdx = visibleFeed.indexOfFirst { it.id == current?.id }
            var candidate: MediaItem? = null
            for (step in 1..visibleFeed.size) {
                val item = visibleFeed[(curIdx + step) % visibleFeed.size]
                if (item.id != current?.id && state.upNextQueue.none { it.id == item.id }) {
                    candidate = item
                    break
                }
            }
            if (candidate != null) {
                if (state.upNextQueue.isNotEmpty()) {
                    val nextToPlay = state.upNextQueue.first()
                    transitionToResolvedTrack(
                        target = nextToPlay,
                        upNextQueueOverride = state.upNextQueue.drop(1) + candidate,
                        statusBannerOverride = "Auto-Queue added \"${candidate.title}\" to Up Next."
                    )
                } else {
                    val candIdx = visibleFeed.indexOfFirst { it.id == candidate.id }
                    var followingCandidate: MediaItem? = null
                    for (step in 1..visibleFeed.size) {
                        val item = visibleFeed[(candIdx + step) % visibleFeed.size]
                        if (item.id != candidate.id && item.id != current?.id) {
                            followingCandidate = item
                            break
                        }
                    }
                    transitionToResolvedTrack(
                        target = candidate,
                        upNextQueueOverride = listOfNotNull(followingCandidate),
                        statusBannerOverride = if (followingCandidate != null) {
                            "Auto-Queue playing \"${candidate.title}\" • Next: \"${followingCandidate.title}\""
                        } else {
                            "Auto-Queue playing \"${candidate.title}\""
                        }
                    )
                }
                return
            }
        }

        if (state.upNextQueue.isNotEmpty() || current?.source == MediaSource.OFFLINE_LOCAL) {
            playNext()
        } else {
            _uiState.update {
                it.copy(
                    statusBanner = "Video finished — tap Next, scroll to browse, or search another video."
                )
            }
        }
    }

    // --- Auto Video Dubbing & Bilingual Captions Engine ---
    fun setAutoDubLanguage(language: DubbingLanguage) {
        dubJob?.cancel()
        if (language == DubbingLanguage.OFF) {
            _uiState.update {
                it.copy(
                    autoDubState = it.autoDubState.copy(
                        language = DubbingLanguage.OFF,
                        isLoading = false,
                        muteOriginalAudio = false,
                        cues = emptyList(),
                        statusText = null,
                        errorText = null
                    )
                )
            }
            return
        }
        val preferredGender = safetySettings.value.dubVoiceGender
        val preferredSpeed = safetySettings.value.dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        val media = _uiState.value.currentMedia
        if (media == null) {
            _uiState.update {
                it.copy(
                    autoDubState = it.autoDubState.copy(
                        language = language,
                        voiceGender = preferredGender,
                        voiceSpeed = preferredSpeed,
                        muteOriginalAudio = true
                    )
                )
            }
            return
        }
        startAutoDubGeneration(media, language)
    }

    fun updateDubVoiceGender(gender: DubVoiceGender) {
        updateSafety { it.copy(dubVoiceGender = gender) }
        _uiState.update { state ->
            val remappedCues = state.autoDubState.cues.mapIndexed { idx, cue ->
                val resolvedGender = AiAssistantClient.detectCueSpeakerGender(
                    text = cue.dubbedText.ifBlank { cue.originalText },
                    index = idx,
                    preferred = gender
                )
                cue.copy(
                    dubbedText = AiAssistantClient.stripSpeakerGenderTag(cue.dubbedText),
                    speakerGender = resolvedGender
                )
            }
            state.copy(
                autoDubState = state.autoDubState.copy(
                    voiceGender = gender,
                    cues = remappedCues
                )
            )
        }
    }

    fun updateDubVoiceSpeed(speed: Float) {
        val safeRaw = speed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        val stepped = (kotlin.math.round(safeRaw * 20f) / 20f).coerceIn(0.5f, 2.0f)
        updateSafety { it.copy(dubVoiceSpeed = stepped) }
        _uiState.update { state ->
            state.copy(
                autoDubState = state.autoDubState.copy(voiceSpeed = stepped)
            )
        }
    }

    fun toggleVideoSummaryExpanded() {
        val current = _uiState.value.currentMedia
        val existing = _uiState.value.videoSummaryState
        val willExpand = !existing.isExpanded
        if (!willExpand) {
            _uiState.update { state ->
                state.copy(videoSummaryState = state.videoSummaryState.copy(isExpanded = false))
            }
            return
        }
        if (current == null) {
            _uiState.update { state ->
                state.copy(videoSummaryState = state.videoSummaryState.copy(isExpanded = true))
            }
            return
        }
        val lang = safetySettings.value.appLanguage
        val cacheKey = "${current.id}_${lang.name}"
        val cached = videoSummaryCache[cacheKey]
        if (cached != null) {
            _uiState.update { state ->
                state.copy(videoSummaryState = cached.copy(isExpanded = true, isLoading = false, error = null))
            }
            return
        }
        val alreadyLoadedForVideo = existing.videoId == current.id && existing.overview.isNotBlank() && existing.error.isNullOrBlank()
        _uiState.update { state ->
            state.copy(videoSummaryState = state.videoSummaryState.copy(isExpanded = true))
        }
        if (!alreadyLoadedForVideo && !existing.isLoading) {
            summarizeCurrentVideo(forceRefresh = false)
        }
    }

    fun summarizeCurrentVideo(forceRefresh: Boolean = true) {
        val media = _uiState.value.currentMedia ?: return
        val lang = safetySettings.value.appLanguage
        val cacheKey = "${media.id}_${lang.name}"
        if (!forceRefresh) {
            val cached = videoSummaryCache[cacheKey]
            if (cached != null) {
                _uiState.update {
                    it.copy(videoSummaryState = cached.copy(isExpanded = true, isLoading = false, error = null))
                }
                return
            }
        }
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    videoSummaryState = it.videoSummaryState.copy(
                        videoId = media.id,
                        isExpanded = true,
                        isLoading = true,
                        error = null
                    )
                )
            }
            try {
                val captions = if (media.source == MediaSource.YOUTUBE || UrlSecurity.isValidYouTubeId(media.id)) {
                    runCatching { mediaApi.fetchVideoCaptions(media.id) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val summary = geminiDubService.analyzeVideoSummary(
                    media = media,
                    captions = captions,
                    language = lang,
                    customAiTrainingNotes = customAiTrainingNotes
                )
                videoSummaryCache[cacheKey] = summary
                if (_uiState.value.currentMedia?.id == media.id) {
                    _uiState.update {
                        it.copy(videoSummaryState = summary.copy(isExpanded = true, isLoading = false, error = null))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("TubeViewModel", "Video summary AI analysis timed out for ${media.id}", e)
                if (_uiState.value.currentMedia?.id == media.id) {
                    _uiState.update {
                        it.copy(
                            videoSummaryState = it.videoSummaryState.copy(
                                videoId = media.id,
                                isExpanded = true,
                                isLoading = false,
                                error = "AI analysis timed out. Please tap Retry Analysis."
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TubeViewModel", "Video summary AI analysis failed for ${media.id}", e)
                if (_uiState.value.currentMedia?.id == media.id) {
                    _uiState.update {
                        it.copy(
                            videoSummaryState = it.videoSummaryState.copy(
                                videoId = media.id,
                                isExpanded = true,
                                isLoading = false,
                                error = e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                                    ?: "Could not analyze this video right now. Tap Retry Analysis."
                            )
                        )
                    }
                }
            }
        }
    }

    private fun collectLatestMoviesNatokForAutoShift(items: List<MediaItem>) {
        synchronized(discoveredLatestMoviesNatok) {
            for (item in items) {
                if (item.id.isNotBlank() && ZoneCatalog.isLatestMovieOrNatok(item)) {
                    discoveredLatestMoviesNatok[item.id] = item
                }
            }
            if (discoveredLatestMoviesNatok.size > 60) {
                val trimKeys = discoveredLatestMoviesNatok.keys.take(discoveredLatestMoviesNatok.size - 50)
                trimKeys.forEach { discoveredLatestMoviesNatok.remove(it) }
            }
        }
    }

    private fun mergeAutoShiftedNewMovies(primaryItems: List<MediaItem>): List<MediaItem> {
        val merged = LinkedHashMap<String, MediaItem>()
        primaryItems.forEach { if (it.id.isNotBlank()) merged[it.id] = it }
        synchronized(discoveredLatestMoviesNatok) {
            discoveredLatestMoviesNatok.values.forEach { item ->
                if (item.id.isNotBlank() && !merged.containsKey(item.id)) {
                    merged[item.id] = item
                }
            }
        }
        fun trustRank(item: MediaItem): Int {
            val audit = movieVerificationCache[item.id]
            val chRep = audit?.channelReputation ?: movieAuthenticityService.getChannelReputation(item.channel)
            if (chRep?.status == com.example.model.ChannelTrustStatus.FAKE_UPLOADER_CHANNEL) return -3
            if (audit?.verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE || audit?.isNonMovieBlogOrVlog == true) return -2
            if (audit?.verdict == MovieVerifyVerdict.VERIFIED_REAL) return 3
            return 0
        }
        return merged.values
            .sortedWith(
                compareByDescending<MediaItem> { trustRank(it) }
                    .thenByDescending { it.uploadedTimestamp }
                    .thenByDescending { it.authenticityScore }
            )
    }

    private fun autoVerifyTopNewMoviesInBackground(items: List<MediaItem>) {
        batchVerifyJob?.cancel()
        batchVerifyJob = viewModelScope.launch(Dispatchers.IO) {
            val lang = safetySettings.value.appLanguage
            for (item in items) {
                if (movieVerificationCache.containsKey(item.id)) continue
                try {
                    val result = movieAuthenticityService.verifyMovieAuthenticity(item, lang)
                    movieVerificationCache[item.id] = result
                    _uiState.update { state ->
                        val nextMap = state.cardVerifications.toMutableMap()
                        nextMap[item.id] = result
                        state.copy(
                            cardVerifications = nextMap,
                            movieVerificationState = if (state.currentMedia?.id == item.id) {
                                result.copy(isExpanded = state.movieVerificationState.isExpanded)
                            } else {
                                state.movieVerificationState
                            }
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Best-effort silent background verification
                }
            }
        }
    }

    fun toggleMovieVerifyExpanded() {
        val current = _uiState.value.currentMedia
        val existing = _uiState.value.movieVerificationState
        val willExpand = !existing.isExpanded
        if (!willExpand) {
            _uiState.update { it.copy(movieVerificationState = it.movieVerificationState.copy(isExpanded = false)) }
            return
        }
        if (current == null) {
            _uiState.update { it.copy(movieVerificationState = it.movieVerificationState.copy(isExpanded = true)) }
            return
        }
        val cached = movieVerificationCache[current.id]
        if (cached != null && cached.verdict != MovieVerifyVerdict.UNKNOWN) {
            _uiState.update {
                it.copy(movieVerificationState = cached.copy(isExpanded = true, isLoading = false, error = null))
            }
            return
        }
        _uiState.update { it.copy(movieVerificationState = it.movieVerificationState.copy(videoId = current.id, isExpanded = true)) }
        if (!existing.isLoading) {
            verifyCurrentMovie(forceRefresh = false)
        }
    }

    fun verifyCurrentMovie(forceRefresh: Boolean = true) {
        val media = _uiState.value.currentMedia ?: return
        if (!forceRefresh) {
            val cached = movieVerificationCache[media.id]
            if (cached != null && cached.verdict != MovieVerifyVerdict.UNKNOWN) {
                _uiState.update {
                    it.copy(movieVerificationState = cached.copy(isExpanded = true, isLoading = false, error = null))
                }
                return
            }
        }
        movieVerifyJob?.cancel()
        movieVerifyJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    movieVerificationState = it.movieVerificationState.copy(
                        videoId = media.id,
                        isExpanded = true,
                        isLoading = true,
                        error = null
                    )
                )
            }
            try {
                val res = movieAuthenticityService.verifyMovieAuthenticity(
                    item = media,
                    language = safetySettings.value.appLanguage,
                    forceRefresh = forceRefresh
                )
                movieVerificationCache[media.id] = res
                _uiState.update { state ->
                    val nextMap = state.cardVerifications.toMutableMap()
                    nextMap[media.id] = res
                    state.copy(
                        cardVerifications = nextMap,
                        movieVerificationState = if (state.currentMedia?.id == media.id) {
                            res.copy(isExpanded = true, isLoading = false, error = null)
                        } else {
                            state.movieVerificationState
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_uiState.value.currentMedia?.id == media.id) {
                    _uiState.update {
                        it.copy(
                            movieVerificationState = it.movieVerificationState.copy(
                                videoId = media.id,
                                isExpanded = true,
                                isLoading = false,
                                error = e.localizedMessage ?: "Verification failed. Tap to retry."
                            )
                        )
                    }
                }
            }
        }
    }

    fun verifyCardMovie(item: MediaItem, forceRefresh: Boolean = false) {
        if (!forceRefresh) {
            val cached = movieVerificationCache[item.id]
            if (cached != null && cached.verdict != MovieVerifyVerdict.UNKNOWN && !cached.isLoading) {
                _uiState.update { state ->
                    val nextMap = state.cardVerifications.toMutableMap()
                    nextMap[item.id] = cached
                    state.copy(cardVerifications = nextMap)
                }
                return
            }
        }
        _uiState.update { state ->
            val nextMap = state.cardVerifications.toMutableMap()
            val prev = nextMap[item.id]
            nextMap[item.id] = (prev ?: MovieVerificationState(videoId = item.id)).copy(isLoading = true)
            state.copy(cardVerifications = nextMap)
        }
        viewModelScope.launch {
            try {
                val res = movieAuthenticityService.verifyMovieAuthenticity(
                    item = item,
                    language = safetySettings.value.appLanguage,
                    forceRefresh = forceRefresh
                )
                movieVerificationCache[item.id] = res
                _uiState.update { state ->
                    val nextMap = state.cardVerifications.toMutableMap()
                    nextMap[item.id] = res
                    state.copy(
                        cardVerifications = nextMap,
                        movieVerificationState = if (state.currentMedia?.id == item.id) {
                            res.copy(isExpanded = state.movieVerificationState.isExpanded, isLoading = false, error = null)
                        } else {
                            state.movieVerificationState
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { state ->
                    val nextMap = state.cardVerifications.toMutableMap()
                    nextMap.remove(item.id)
                    state.copy(cardVerifications = nextMap)
                }
            }
        }
    }

    fun openReportFakeDialog(item: MediaItem) {
        _uiState.update { it.copy(reportFakeTarget = item) }
    }

    fun dismissReportFakeDialog() {
        _uiState.update { it.copy(reportFakeTarget = null) }
    }

    fun submitCommunityFakeReport(
        item: MediaItem,
        reasonCode: CommunityFakeReasonCode,
        note: String,
        runReAuditNow: Boolean
    ) {
        viewModelScope.launch {
            val res = movieAuthenticityService.submitCommunityFakeReport(
                item = item,
                reasonCode = reasonCode,
                note = note
            )
            if (!res.ok) {
                _uiState.update {
                    it.copy(
                        reportFakeTarget = null,
                        statusBanner = res.error ?: "Could not submit fake report right now."
                    )
                }
                return@launch
            }
            val reasonSummary = "Viewer reported (${reasonCode.name.lowercase().replace('_', ' ')})."
            val patched = movieAuthenticityService.patchCachedMovieCommunityReport(
                item = item,
                communityFakeReports = res.communityFakeReports,
                communityFlagged = res.communityFlagged,
                channelStatus = res.channelStatus,
                reasonSummary = reasonSummary
            )
            movieVerificationCache[item.id] = patched
            val shouldReAudit = res.communityFlagged || runReAuditNow
            val bannerText = when {
                res.communityFlagged ->
                    "Community Flagged (${res.communityFakeReports} reports): starting automatic AI forensic re-audit…"
                shouldReAudit ->
                    "Fake report saved — running fresh AI forensic re-audit…"
                else ->
                    "Fake report recorded for \"${item.title.take(44)}\"."
            }
            _uiState.update { state ->
                val nextMap = state.cardVerifications.toMutableMap()
                nextMap[item.id] = patched
                state.copy(
                    reportFakeTarget = null,
                    reportedFakeVideoIds = state.reportedFakeVideoIds + item.id,
                    cardVerifications = nextMap,
                    movieVerificationState = if (state.currentMedia?.id == item.id) {
                        patched.copy(isExpanded = state.movieVerificationState.isExpanded, isLoading = false, error = null)
                    } else {
                        state.movieVerificationState
                    },
                    statusBanner = bannerText
                )
            }
            if (shouldReAudit) {
                verifyCardMovie(item, forceRefresh = true)
            }
        }
    }

    fun updateCountryFilter(country: CountryFilter) {
        updateSafety { it.copy(countryFilter = country) }
    }

    fun updateAppLanguage(language: AppLanguage) {
        updateSafety { it.copy(appLanguage = language) }
    }

    fun toggleVerifiedOnly() {
        updateSafety { it.copy(verifiedOnly = !it.verifiedOnly) }
    }

    fun toggleAutoDubMuteOriginal(mute: Boolean) {
        _uiState.update {
            it.copy(autoDubState = it.autoDubState.copy(muteOriginalAudio = mute))
        }
    }

    fun toggleAutoDubSubtitles(show: Boolean) {
        _uiState.update {
            it.copy(autoDubState = it.autoDubState.copy(showSubtitles = show))
        }
    }

    fun toggleAutoDubVoice(enabled: Boolean) {
        _uiState.update {
            it.copy(autoDubState = it.autoDubState.copy(voiceEnabled = enabled))
        }
    }

    private fun startAutoDubGeneration(media: MediaItem, language: DubbingLanguage) {
        dubJob?.cancel()
        val voiceGender = safetySettings.value.dubVoiceGender
        val voiceSpeed = safetySettings.value.dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        dubJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    autoDubState = it.autoDubState.copy(
                        language = language,
                        voiceGender = voiceGender,
                        voiceSpeed = voiceSpeed,
                        muteOriginalAudio = true,
                        isLoading = true,
                        cues = emptyList(),
                        statusText = "Extracting video captions…",
                        errorText = null
                    )
                )
            }
            try {
                val captions = if (media.source == MediaSource.YOUTUBE) {
                    mediaApi.fetchVideoCaptions(media.id)
                } else {
                    emptyList()
                }
                if (captions.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            autoDubState = it.autoDubState.copy(
                                statusText = "Translating ${captions.size} lines in chunks to ${language.shortLabel}…"
                            )
                        )
                    }
                    val chunkedCues = com.example.util.FreeSubtitleTranslator.translateInChunks(
                        captions = captions,
                        targetLanguage = language,
                        voiceGender = voiceGender,
                        chunkSize = 10
                    ) { accumulated, done, total ->
                        _uiState.update {
                            it.copy(
                                autoDubState = it.autoDubState.copy(
                                    language = language,
                                    voiceGender = voiceGender,
                                    voiceSpeed = it.autoDubState.voiceSpeed,
                                    muteOriginalAudio = true,
                                    isLoading = done < total,
                                    isSyncedCaptions = true,
                                    cues = accumulated,
                                    statusText = if (done < total) {
                                        "Live Dub (${language.shortLabel}) • $done/$total lines ready"
                                    } else {
                                        "Auto Dub (${language.shortLabel} • ${voiceGender.label}) • $total synced lines"
                                    },
                                    errorText = null
                                )
                            )
                        }
                    }
                    if (chunkedCues.isNotEmpty()) {
                        return@launch
                    }
                }
                _uiState.update {
                    it.copy(
                        autoDubState = it.autoDubState.copy(
                            statusText = if (captions.isNotEmpty()) {
                                "Translating ${captions.size} lines to ${language.shortLabel} with TRICK A4IF AI…"
                            } else {
                                "Creating ${language.shortLabel} AI voice dubbing script…"
                            }
                        )
                    )
                }
                val (isSynced, rawDubbedCues) = geminiDubService.generateDubbedTrack(
                    videoTitle = media.title,
                    channelName = media.channel,
                    durationSec = effectiveDurationSec(media),
                    targetLanguage = language,
                    captions = captions
                )
                val dubbedCues = rawDubbedCues.mapIndexed { idx, cue ->
                    val detected = if (voiceGender == DubVoiceGender.AUTO && (cue.speakerGender == "male" || cue.speakerGender == "female")) {
                        val tagged = AiAssistantClient.detectCueSpeakerGender(cue.dubbedText, idx, DubVoiceGender.AUTO)
                        if (cue.dubbedText.contains("[Female]", ignoreCase = true) || cue.dubbedText.contains("[Male]", ignoreCase = true)) {
                            tagged
                        } else {
                            cue.speakerGender
                        }
                    } else {
                        AiAssistantClient.detectCueSpeakerGender(cue.dubbedText, idx, voiceGender)
                    }
                    cue.copy(
                        dubbedText = AiAssistantClient.stripSpeakerGenderTag(cue.dubbedText),
                        speakerGender = detected
                    )
                }
                _uiState.update {
                    it.copy(
                        autoDubState = it.autoDubState.copy(
                            language = language,
                            voiceGender = voiceGender,
                            voiceSpeed = it.autoDubState.voiceSpeed,
                            muteOriginalAudio = true,
                            isLoading = false,
                            isSyncedCaptions = isSynced,
                            cues = dubbedCues,
                            statusText = if (isSynced) {
                                "Auto Dub (${language.shortLabel} • ${voiceGender.label}) • ${dubbedCues.size} synced lines"
                            } else {
                                "AI Narrated Dub (${language.shortLabel} • ${voiceGender.label}) • ${dubbedCues.size} segments"
                            },
                            errorText = null
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        autoDubState = it.autoDubState.copy(
                            isLoading = false,
                            statusText = null,
                            errorText = "Auto Dubbing timed out. Tap a language to retry."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        autoDubState = it.autoDubState.copy(
                            isLoading = false,
                            statusText = null,
                            errorText = e.localizedMessage ?: "Auto dubbing failed. Try again."
                        )
                    )
                }
            }
        }
    }

    fun retryDirectStream(media: MediaItem, silent: Boolean = false, fastStartup: Boolean = false) {
        // NEVER self-cancel an already in-flight direct/proxy stream fetch for the same video!
        if (silent && directStreamJob?.isActive == true && activeDirectStreamVideoId == media.id) {
            return
        }
        directStreamJob?.cancel()
        activeDirectStreamVideoId = media.id
        directStreamJob = viewModelScope.launch {
            try {
                if (!fastStartup) {
                    com.example.service.PrewarmedVideoHeadCache.invalidate(media.id)
                }
                val maxAutoAttempts = com.example.data.StreamRetryPolicy.DEFAULT_MAX_AUTO_RETRIES
                _uiState.update {
                    it.copy(
                        directStreamFailedVideoId = null,
                        isDirectStreamLoading = true,
                    streamRetryAttempt = 0,
                    streamMaxAutoRetries = maxAutoAttempts,
                    streamStateFeedback = ""
                )
            }
            var streams = com.example.data.StreamUrlsResult(null, null)
            var attempt = 0
            while (attempt < maxAutoAttempts) {
                if (_uiState.value.currentMedia?.id != media.id || _uiState.value.playbackMode != PlaybackMode.MP4) {
                    return@launch
                }
                if (attempt > 0) {
                    val backoffMs = com.example.data.StreamRetryPolicy.computeBackoffMs(attempt)
                    val attemptLabel = "Retrying ${attempt + 1}/$maxAutoAttempts • Rotating mirrors…"
                    _uiState.update {
                        it.copy(
                            streamRetryAttempt = attempt,
                            streamStateFeedback = "",
                            mirrorProbeStatus = com.example.data.MirrorProbeStatus(
                                phase = com.example.data.MirrorProbePhase.FAILOVER,
                                label = attemptLabel,
                                attempt = attempt + 1,
                                totalAttempts = maxAutoAttempts,
                                detail = "Backoff ${backoffMs}ms before rotated mirror retry"
                            )
                        )
                    }
                    delay(backoffMs)
                    if (_uiState.value.currentMedia?.id != media.id || _uiState.value.playbackMode != PlaybackMode.MP4) {
                        return@launch
                    }
                }
                val currentAttempt = attempt
                val thermalSnapshot = refreshThermalGuard()
                val currentSafety = safetySettings.value
                streams = runCatching {
                    mediaApi.fetchDirectStreams(
                        videoId = media.id,
                        forceFresh = currentAttempt > 0 || !fastStartup,
                        fastStartup = currentAttempt == 0 && fastStartup,
                        retryAttempt = currentAttempt,
                        maxPreferredHeightPx = thermalSnapshot.effectiveMaxHeightPx,
                        preferSmooth1080p = currentSafety.smooth1080pEnabled && currentSafety.hdClarity,
                        onMirrorProbeStatus = { probe ->
                            if (
                                _uiState.value.currentMedia?.id == media.id &&
                                _uiState.value.playbackMode == PlaybackMode.MP4 &&
                                activeDirectStreamVideoId == media.id
                            ) {
                                _uiState.update {
                                    if (
                                        it.currentMedia?.id == media.id &&
                                        it.playbackMode == PlaybackMode.MP4 &&
                                        activeDirectStreamVideoId == media.id
                                    ) {
                                        it.copy(
                                            mirrorProbeStatus = probe,
                                            streamStateFeedback = ""
                                        )
                                    } else {
                                        it
                                    }
                                }
                            }
                        }
                    )
                    }.getOrNull() ?: com.example.data.StreamUrlsResult(null, null)

                    if (_uiState.value.currentMedia?.id != media.id || _uiState.value.playbackMode != PlaybackMode.MP4) {
                        return@launch
                    }

                    val hasFoundStream = streams.streamUrl != null ||
                        streams.videoCandidates.isNotEmpty() ||
                        streams.audioUrl != null
                    if (hasFoundStream) {
                        break
                    }
                    // On bot-blocked datacenter IPs without a healthy cloud relay, perform 1 fast rotated
                    // fallback retry and then exit cleanly instead of stalling across all 3 attempts.
                    if (streams.botBlocked && !mediaApi.hasHealthyCloudRelay() && attempt >= 1) {
                        break
                    }
                    attempt += 1
                }

                // Trust 5-layer ranked candidates immediately — NativeDspMediaPlayer runs fast parallel 4KB OkHttp
                // pre-validation and automatically fails over across all candidates in <2.5s if any mirror is slow.
                val probedVideoPrimary = streams.streamUrl ?: streams.videoCandidates.firstOrNull()?.url

                if (_uiState.value.currentMedia?.id != media.id || _uiState.value.playbackMode != PlaybackMode.MP4) {
                    return@launch
                }

                if (
                    silent &&
                    fastStartup &&
                    lastKnownForegroundPlaying &&
                    !safetySettings.value.faceBlurMode.needsFaceDetection
                ) {
                    // Video is already playing in YouTubeWebPlayer; never tear down & flash black to swap engines
                    _uiState.update {
                        it.copy(
                            isDirectStreamLoading = false,
                            streamRetryAttempt = 0,
                            streamStateFeedback = "",
                            mirrorProbeStatus = com.example.data.MirrorProbeStatus()
                        )
                    }
                    prewarmUpcomingVideosAfter(media.id)
                    return@launch
                }

                val liveResumeMs = maxOf(
                    media.startPositionMs,
                    if (_uiState.value.currentMedia?.id == media.id) lastKnownPlaybackPositionMs else 0L
                )

                if (probedVideoPrimary != null) {
                    val directMedia = buildDirectMediaFromStreams(media, streams, liveResumeMs)
                    if (directMedia != null) {
                        _uiState.update {
                            it.copy(
                                currentMedia = directMedia,
                                directStreamFailedVideoId = null,
                                isDirectStreamLoading = false,
                                streamRetryAttempt = 0,
                                streamStateFeedback = "",
                                prebufferedVideoIds = (it.prebufferedVideoIds + media.id).toList().takeLast(40).toSet(),
                                mirrorProbeStatus = com.example.data.MirrorProbeStatus()
                            )
                        }
                    }
                    // Pre-warm the next 2–3 videos in queue/feed + their video heads so tapping Next opens instantly!
                    prewarmUpcomingVideosAfter(media.id)
                } else {
                    // Stay strictly in PlaybackMode.MP4 even if only audio candidates came back — never auto-switch MP4 to MP3
                    _uiState.update {
                        it.copy(
                            directStreamFailedVideoId = media.id,
                            isDirectStreamLoading = false,
                            streamRetryAttempt = 0,
                            streamStateFeedback = "",
                            mirrorProbeStatus = com.example.data.MirrorProbeStatus()
                        )
                    }
                }
            } finally {
                if (activeDirectStreamVideoId == media.id) {
                    activeDirectStreamVideoId = null
                    _uiState.update {
                        it.copy(
                            isDirectStreamLoading = false,
                            streamStateFeedback = ""
                        )
                    }
                }
            }
        }
    }

    fun addToQueue(item: MediaItem, forceAllowDuplicate: Boolean = false) {
        val guardOn = com.example.util.Batch7AudioManager.loadSettings(getApplication()).duplicateQueueGuard
        if (!forceAllowDuplicate && guardOn && _uiState.value.upNextQueue.any { it.id == item.id }) {
            _uiState.update { it.copy(pendingDuplicateQueueItem = item) }
            return
        }
        val nextQueue = _uiState.value.upNextQueue + item
        persistBatch7QueueIfEnabled(nextQueue)
        _uiState.update {
            it.copy(
                upNextQueue = nextQueue,
                pendingDuplicateQueueItem = null,
                statusBanner = "Added to Up Next: ${item.title}"
            )
        }
    }

    fun confirmDuplicateQueueAdd() {
        val item = _uiState.value.pendingDuplicateQueueItem ?: return
        addToQueue(item, forceAllowDuplicate = true)
    }

    fun dismissDuplicateQueuePrompt() {
        _uiState.update { it.copy(pendingDuplicateQueueItem = null) }
    }

    /** #63 Replace queue with real shuffled Liked tracks and start playing first item. */
    fun shuffleLikedMix(tracks: List<MediaItem>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        val first = shuffled.first()
        val rest = shuffled.drop(1)
        persistBatch7QueueIfEnabled(rest)
        _uiState.update {
            it.copy(
                upNextQueue = rest,
                statusBanner = "Playing shuffled Liked mix (${shuffled.size} tracks)"
            )
        }
        playMedia(first)
    }

    fun removeFromQueue(index: Int) {
        _uiState.update { state ->
            if (index !in state.upNextQueue.indices) state
            else {
                val next = state.upNextQueue.filterIndexed { i, _ -> i != index }
                persistBatch7QueueIfEnabled(next)
                state.copy(upNextQueue = next)
            }
        }
    }

    fun clearQueue() {
        persistBatch7QueueIfEnabled(emptyList())
        _uiState.update { it.copy(upNextQueue = emptyList()) }
    }

    fun replaceQueue(items: List<MediaItem>) {
        persistBatch7QueueIfEnabled(items)
        _uiState.update { it.copy(upNextQueue = items) }
    }

    fun enqueueBatch(items: List<MediaItem>) {
        if (items.isEmpty()) return
        _uiState.update { state ->
            val existingIds = state.upNextQueue.map { it.id }.toSet()
            val added = items.distinctBy { it.id }.filterNot { it.id in existingIds }
            val next = state.upNextQueue + added
            persistBatch7QueueIfEnabled(next)
            state.copy(
                upNextQueue = next,
                statusBanner = "Added ${added.size} item(s) to Up Next Queue"
            )
        }
    }

    private fun persistBatch7QueueIfEnabled(items: List<MediaItem>) {
        if (com.example.util.Batch7AudioManager.loadSettings(getApplication()).autoRestoreQueue) {
            com.example.util.Batch7AudioManager.saveQueue(getApplication(), items)
        }
    }

    fun toggleShuffleOffline() {
        _uiState.update { it.copy(shuffleOffline = !it.shuffleOffline) }
    }

    private fun collectPreResolvedCandidates(
        item: MediaItem,
        wantAudio: Boolean,
        quality: DownloadQuality
    ): List<com.example.data.StreamCandidate> {
        val active = _uiState.value.currentMedia
        val sources = buildList {
            add(item)
            if (active != null && active.id == item.id && active !== item) add(active)
        }
        val preResolved = mutableListOf<com.example.data.StreamCandidate>()
        val seen = HashSet<String>()
        for (src in sources) {
            if (wantAudio) {
                val audioUrl = src.audioUrl
                if (!audioUrl.isNullOrBlank() &&
                    audioUrl.startsWith("https://") &&
                    !DownloadFormatResolver.isHlsCandidate(audioUrl, null) &&
                    DownloadFormatResolver.isAudioCandidate(
                        audioUrl,
                        DownloadFormatResolver.inferMimeFromUrl(audioUrl),
                        true
                    ) &&
                    seen.add(audioUrl)
                ) {
                    val inferredMime = DownloadFormatResolver.inferMimeFromUrl(audioUrl)
                        .takeIf { it.startsWith("audio/") } ?: "audio/mp4"
                    preResolved.add(
                        com.example.data.StreamCandidate(
                            url = audioUrl,
                            mimeType = inferredMime,
                            isAudioOnly = true,
                            qualityLabel = "Audio"
                        )
                    )
                }
                src.streamCandidates.forEachIndexed { idx, candUrl ->
                    if (candUrl.startsWith("https://") &&
                        DownloadFormatResolver.isAudioCandidate(candUrl, null, false) &&
                        seen.add(candUrl)
                    ) {
                        val ua = src.streamUserAgents.getOrNull(idx)
                        val inferredMime = DownloadFormatResolver.inferMimeFromUrl(candUrl)
                            .takeIf { it.startsWith("audio/") } ?: "audio/mp4"
                        preResolved.add(
                            com.example.data.StreamCandidate(
                                url = candUrl,
                                mimeType = inferredMime,
                                isAudioOnly = true,
                                qualityLabel = "Audio",
                                userAgent = ua ?: "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L) gzip"
                            )
                        )
                    }
                }
            } else {
                val streamUrl = src.streamUrl
                if (!streamUrl.isNullOrBlank() &&
                    streamUrl.startsWith("https://") &&
                    !DownloadFormatResolver.isAudioCandidate(streamUrl, src.mimeType, false) &&
                    seen.add(streamUrl)
                ) {
                    val inferredMime = src.mimeType?.takeIf { it.startsWith("video/") }
                        ?: DownloadFormatResolver.inferMimeFromUrl(streamUrl).takeIf { it.startsWith("video/") }
                        ?: "video/mp4"
                    preResolved.add(
                        com.example.data.StreamCandidate(
                            url = streamUrl,
                            mimeType = inferredMime,
                            isAudioOnly = false,
                            qualityLabel = quality.label
                        )
                    )
                }
                src.streamCandidates.forEachIndexed { idx, candUrl ->
                    if (candUrl.startsWith("https://") &&
                        !DownloadFormatResolver.isAudioCandidate(candUrl, null, false) &&
                        seen.add(candUrl)
                    ) {
                        val ua = src.streamUserAgents.getOrNull(idx)
                        val inferredMime = DownloadFormatResolver.inferMimeFromUrl(candUrl)
                            .takeIf { it.startsWith("video/") } ?: "video/mp4"
                        preResolved.add(
                            com.example.data.StreamCandidate(
                                url = candUrl,
                                mimeType = inferredMime,
                                isAudioOnly = false,
                                qualityLabel = quality.label,
                                userAgent = ua ?: "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L) gzip"
                            )
                        )
                    }
                }
            }
        }
        return preResolved
    }

    private fun updateDownloadTask(
        taskId: String,
        bannerMessage: String? = null,
        completedPlayable: MediaItem? = null,
        persistNow: Boolean = false,
        transform: (DownloadQueueTask) -> DownloadQueueTask
    ) {
        var latestQueue: List<DownloadQueueTask> = emptyList()
        _uiState.update { state ->
            val updatedList = state.downloadQueue.map { task ->
                if (task.taskId == taskId) transform(task) else task
            }
            latestQueue = updatedList
            val anyRunning = updatedList.any { it.status == DownloadTaskStatus.DOWNLOADING }
            state.copy(
                downloadQueue = updatedList,
                isDownloading = anyRunning,
                lastDownloadedMedia = completedPlayable ?: state.lastDownloadedMedia,
                statusBanner = bannerMessage ?: state.statusBanner
            )
        }
        if (persistNow) {
            persistDownloadQueueAsync(latestQueue)
        }
    }

    fun getCachedDownloadFormats(videoId: String): com.example.data.StreamUrlsResult? =
        mediaApi.getCachedStreamFor(videoId, preferAudioOnly = false)

    fun downloadMedia(
        item: MediaItem,
        format: String,
        destinationOverride: DownloadDestination? = null,
        qualityOverride: DownloadQuality? = null,
        qualityLabelOverride: String? = null
    ) {
        val normFormat = if (format.equals("mp3", ignoreCase = true)) "mp3" else "mp4"
        val quality = qualityOverride ?: safetySettings.value.downloadQuality
        val label = qualityLabelOverride?.takeIf { it.isNotBlank() }
            ?: if (normFormat == "mp3") "Audio" else quality.label
        val existing = _uiState.value.downloadQueue.firstOrNull {
            it.item.id == item.id && it.format.equals(normFormat, ignoreCase = true)
        }
        if (existing != null) {
            when (existing.status) {
                DownloadTaskStatus.DOWNLOADING, DownloadTaskStatus.QUEUED -> {
                    _uiState.update {
                        it.copy(statusBanner = "Already in Download Queue — ${item.title.take(30)}")
                    }
                    return
                }
                DownloadTaskStatus.PAUSED -> {
                    resumeDownload(existing.taskId)
                    return
                }
                DownloadTaskStatus.FAILED, DownloadTaskStatus.CANCELLED -> {
                    retryDownload(existing.taskId)
                    return
                }
                DownloadTaskStatus.COMPLETED -> {
                    // Remove stale completed entry and enqueue fresh copy
                    _uiState.update { state ->
                        state.copy(downloadQueue = state.downloadQueue.filterNot { it.taskId == existing.taskId })
                    }
                }
            }
        }

        val taskId = "${item.id}_${normFormat}_${System.currentTimeMillis()}"
        val newTask = DownloadQueueTask(
            taskId = taskId,
            item = item,
            format = normFormat,
            qualityLabel = label,
            qualityOverride = if (normFormat == "mp4") qualityOverride else null,
            destinationOverride = destinationOverride,
            status = DownloadTaskStatus.QUEUED,
            statusMessage = if (destinationOverride == DownloadDestination.GALLERY_FILES) {
                "Queued for Gallery ($label)…"
            } else {
                "Queued ($label)…"
            }
        )
        _uiState.update { state ->
            state.copy(
                downloadQueue = listOf(newTask) + state.downloadQueue.take(24),
                statusBanner = if (destinationOverride == DownloadDestination.GALLERY_FILES) {
                    "Saving $label to Gallery — ${item.title.take(30)}"
                } else {
                    "Added to Download Queue: $label — ${item.title.take(30)}"
                }
            )
        }
        persistDownloadQueueAsync(_uiState.value.downloadQueue)
        pumpDownloadQueue()
    }

    private fun pumpDownloadQueue() {
        val currentQueue = _uiState.value.downloadQueue
        val activeCount = currentQueue.count { it.status == DownloadTaskStatus.DOWNLOADING }
        val limit = com.example.util.Batch4Manager
            .loadSettings(getApplication())
            .maxConcurrentDownloads
            .coerceIn(1, 3)
        val availableSlots = (limit - activeCount).coerceAtLeast(0)
        if (availableSlots <= 0) return

        val toStart = currentQueue
            .filter { it.status == DownloadTaskStatus.QUEUED }
            .sortedBy { it.createdAtMs }
            .take(availableSlots)

        for (task in toStart) {
            launchDownloadTask(task)
        }
    }

    fun refreshDownloadQueueConcurrency() {
        pumpDownloadQueue()
    }

    private fun launchDownloadTask(initialTask: DownloadQueueTask) {
        val taskId = initialTask.taskId
        if (activeDownloadJobs[taskId]?.isActive == true) return

        val control = DownloadControlSignal()
        activeDownloadControls[taskId] = control

        val shortTitle = initialTask.item.title.take(30)
        val wantAudio = initialTask.format.equals("mp3", ignoreCase = true)
        val quality = initialTask.qualityOverride ?: safetySettings.value.downloadQuality
        val label = initialTask.qualityLabel

        updateDownloadTask(
            taskId = taskId,
            bannerMessage = if (initialTask.downloadedBytes > 0L) {
                "Resuming $label (${initialTask.progressPercent}%) — $shortTitle…"
            } else {
                "Downloading $label — $shortTitle…"
            }
        ) { t ->
            t.copy(
                status = DownloadTaskStatus.DOWNLOADING,
                statusMessage = if (t.downloadedBytes > 0L) "Resuming from ${MediaApiClient.formatSize(t.downloadedBytes)}…" else "Connecting…"
            )
        }

        val job = viewModelScope.launch {
            var lastCheckpointBytes = initialTask.downloadedBytes
            try {
                val preResolved = collectPreResolvedCandidates(initialTask.item, wantAudio, quality)
                val result = mediaApi.downloadMedia(
                    context = getApplication(),
                    item = initialTask.item,
                    format = initialTask.format,
                    destination = initialTask.destinationOverride ?: safetySettings.value.downloadDestination,
                    quality = quality,
                    preResolvedCandidates = preResolved,
                    onProgress = { pct ->
                        updateDownloadTask(taskId) { t ->
                            if (t.status != DownloadTaskStatus.DOWNLOADING) t
                            else t.copy(
                                progressPercent = pct.coerceIn(0, 99),
                                statusMessage = "Downloading $label ($pct%)…"
                            )
                        }
                    },
                    onMirrorProbeStatus = { probe ->
                        _uiState.update { it.copy(mirrorProbeStatus = probe) }
                    },
                    control = control,
                    resumeFromFilePath = initialTask.partialFilePath,
                    resumeUrl = initialTask.resumableUrl,
                    resumeUserAgent = initialTask.resumableUserAgent,
                    resumeContentType = initialTask.resumableContentType,
                    resumeTotalBytes = initialTask.totalBytes,
                    onByteProgress = { downloaded, total, pct ->
                        val shouldCheckpoint = (downloaded - lastCheckpointBytes) >= 1_572_864L
                        if (shouldCheckpoint) {
                            lastCheckpointBytes = downloaded
                        }
                        updateDownloadTask(taskId, persistNow = shouldCheckpoint) { t ->
                            if (t.status != DownloadTaskStatus.DOWNLOADING) t
                            else t.copy(
                                downloadedBytes = downloaded.coerceAtLeast(t.downloadedBytes),
                                totalBytes = total.coerceAtLeast(t.totalBytes),
                                progressPercent = pct.coerceIn(0, 99),
                                statusMessage = "Downloading $label ($pct%)…"
                            )
                        }
                    },
                    onPartialFileReady = { partPath ->
                        updateDownloadTask(taskId, persistNow = true) { t ->
                            if (t.partialFilePath == partPath) t else t.copy(partialFilePath = partPath)
                        }
                    }
                )

                when {
                    result.cancelled || control.isCancelled() -> {
                        if (result.partialFilePath.isNotBlank()) {
                            runCatching { File(result.partialFilePath).delete() }
                        }
                        _uiState.update { state ->
                            val nextQueue = state.downloadQueue.filterNot { it.taskId == taskId }
                            state.copy(
                                downloadQueue = nextQueue,
                                isDownloading = nextQueue.any { it.status == DownloadTaskStatus.DOWNLOADING },
                                statusBanner = "Cancelled download: $shortTitle"
                            )
                        }
                        persistDownloadQueueAsync(_uiState.value.downloadQueue)
                    }
                    result.paused || control.isPaused() -> {
                        updateDownloadTask(
                            taskId = taskId,
                            bannerMessage = "Paused: $shortTitle (${result.message})",
                            persistNow = true
                        ) { t ->
                            val bytes = result.downloadedBytes.coerceAtLeast(t.downloadedBytes)
                            val total = result.totalBytes.coerceAtLeast(t.totalBytes)
                            val pct = if (total > 0L) ((bytes * 100L) / total).toInt().coerceIn(0, 99) else t.progressPercent
                            t.copy(
                                status = DownloadTaskStatus.PAUSED,
                                progressPercent = pct,
                                downloadedBytes = bytes,
                                totalBytes = total,
                                partialFilePath = result.partialFilePath.ifBlank { t.partialFilePath },
                                resumableUrl = result.resumableUrl.ifBlank { t.resumableUrl },
                                resumableUserAgent = result.resumableUserAgent.ifBlank { t.resumableUserAgent },
                                resumableContentType = result.resumableContentType.ifBlank { t.resumableContentType },
                                statusMessage = result.message.ifBlank { "Paused" }
                            )
                        }
                    }
                    result.ok && result.offlineEntity != null -> {
                        offlineRepo.saveEntity(result.offlineEntity)
                        val playable = result.offlineEntity.toMediaItem()
                        updateDownloadTask(
                            taskId = taskId,
                            bannerMessage = result.message,
                            completedPlayable = playable,
                            persistNow = true
                        ) { t ->
                            t.copy(
                                status = DownloadTaskStatus.COMPLETED,
                                progressPercent = 100,
                                downloadedBytes = result.offlineEntity.sizeBytes.coerceAtLeast(t.downloadedBytes),
                                totalBytes = result.offlineEntity.sizeBytes.coerceAtLeast(t.totalBytes),
                                partialFilePath = "",
                                resumableUrl = "",
                                completedMedia = playable,
                                statusMessage = result.message
                            )
                        }
                    }
                    else -> {
                        updateDownloadTask(
                            taskId = taskId,
                            bannerMessage = result.message,
                            persistNow = true
                        ) { t ->
                            t.copy(
                                status = DownloadTaskStatus.FAILED,
                                statusMessage = result.message.ifBlank { "Download failed" }
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                updateDownloadTask(
                    taskId = taskId,
                    bannerMessage = "Download failed: ${e.message ?: "Network error"}"
                ) { t ->
                    t.copy(
                        status = DownloadTaskStatus.FAILED,
                        statusMessage = e.message ?: "Download failed"
                    )
                }
            } finally {
                activeDownloadJobs.remove(taskId)
                activeDownloadControls.remove(taskId)
                pumpDownloadQueue()
            }
        }
        activeDownloadJobs[taskId] = job
    }

    fun pauseDownload(taskId: String) {
        activeDownloadControls[taskId]?.pause()
        updateDownloadTask(taskId, persistNow = true) { t ->
            if (t.status == DownloadTaskStatus.DOWNLOADING || t.status == DownloadTaskStatus.QUEUED) {
                t.copy(
                    status = DownloadTaskStatus.PAUSED,
                    statusMessage = "Pausing…"
                )
            } else {
                t
            }
        }
        pumpDownloadQueue()
    }

    fun resumeDownload(taskId: String) {
        val target = _uiState.value.downloadQueue.firstOrNull { it.taskId == taskId } ?: return
        if (target.status != DownloadTaskStatus.PAUSED && target.status != DownloadTaskStatus.FAILED) return
        updateDownloadTask(taskId, persistNow = true) { t ->
            t.copy(
                status = DownloadTaskStatus.QUEUED,
                statusMessage = if (t.downloadedBytes > 0L) "Resuming…" else "Queued…"
            )
        }
        pumpDownloadQueue()
    }

    fun retryDownload(taskId: String) {
        val target = _uiState.value.downloadQueue.firstOrNull { it.taskId == taskId } ?: return
        if (target.partialFilePath.isNotBlank()) {
            runCatching { File(target.partialFilePath).delete() }
        }
        updateDownloadTask(taskId, persistNow = true) { t ->
            t.copy(
                status = DownloadTaskStatus.QUEUED,
                progressPercent = 0,
                downloadedBytes = 0L,
                totalBytes = 0L,
                partialFilePath = "",
                resumableUrl = "",
                resumableUserAgent = "",
                resumableContentType = "",
                statusMessage = "Retrying…"
            )
        }
        pumpDownloadQueue()
    }

    fun cancelDownload(taskId: String) {
        val target = _uiState.value.downloadQueue.firstOrNull { it.taskId == taskId }
        activeDownloadControls.remove(taskId)?.cancel()
        activeDownloadJobs.remove(taskId)?.cancel()
        if (target != null && target.partialFilePath.isNotBlank()) {
            runCatching { File(target.partialFilePath).delete() }
        }
        _uiState.update { state ->
            val nextQueue = state.downloadQueue.filterNot { it.taskId == taskId }
            state.copy(
                downloadQueue = nextQueue,
                isDownloading = nextQueue.any { it.status == DownloadTaskStatus.DOWNLOADING },
                statusBanner = if (target != null && target.status != DownloadTaskStatus.COMPLETED) {
                    "Removed from Download Queue: ${target.item.title.take(28)}"
                } else {
                    state.statusBanner
                }
            )
        }
        persistDownloadQueueAsync(_uiState.value.downloadQueue)
        pumpDownloadQueue()
    }

    fun clearCompletedDownloads() {
        _uiState.update { state ->
            state.copy(
                downloadQueue = state.downloadQueue.filterNot {
                    it.status == DownloadTaskStatus.COMPLETED ||
                        it.status == DownloadTaskStatus.FAILED ||
                        it.status == DownloadTaskStatus.CANCELLED
                }
            )
        }
        persistDownloadQueueAsync(_uiState.value.downloadQueue)
    }

    fun importLocalFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Importing ${uris.size} local file(s)…") }
            val count = offlineRepo.importLocalUris(getApplication(), uris)
            _uiState.update {
                it.copy(
                    statusBanner = if (count > 0) "Imported $count media file(s) to Offline Library."
                    else "Could not import selected files."
                )
            }
        }
    }

    private fun stopPlaybackIfDeleted(deletedIds: Set<String>) {
        if (deletedIds.isEmpty()) return
        val current = _uiState.value.currentMedia
        if (current != null && current.source == MediaSource.OFFLINE_LOCAL && current.id in deletedIds) {
            closePlayer(stopBackgroundAudio = true)
        }
        val bgId = backgroundPlayback.value.mediaId
        if (bgId.isNotBlank() && bgId in deletedIds) {
            stopBackgroundPlay()
        }
        _uiState.update { state ->
            val filteredQueue = state.upNextQueue.filterNot {
                it.source == MediaSource.OFFLINE_LOCAL && it.id in deletedIds
            }
            if (filteredQueue.size == state.upNextQueue.size) state
            else state.copy(upNextQueue = filteredQueue)
        }
    }

    fun deleteOfflineItem(entity: OfflineMediaEntity) {
        viewModelScope.launch {
            stopPlaybackIfDeleted(setOf(entity.id))
            offlineRepo.deleteEntity(entity)
            _uiState.update { it.copy(statusBanner = "Removed ${entity.title} from Offline Library.") }
        }
    }

    fun deleteOfflineItems(entities: List<OfflineMediaEntity>) {
        if (entities.isEmpty()) return
        viewModelScope.launch {
            val ids = entities.map { it.id }.toSet()
            stopPlaybackIfDeleted(ids)
            val removedCount = offlineRepo.deleteEntities(entities)
            _uiState.update {
                it.copy(statusBanner = "Removed $removedCount file(s) from Offline Library.")
            }
        }
    }

    fun exportOfflineItem(entity: OfflineMediaEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Exporting ${entity.title.take(30)} to Downloads…") }
            val result = offlineRepo.exportEntityToDeviceStorage(getApplication(), entity)
            _uiState.update {
                it.copy(
                    statusBanner = if (result.ok) {
                        "Exported (${MediaApiClient.formatSize(result.totalBytes)}) to ${result.locationLabel}"
                    } else {
                        result.error ?: "Could not export file."
                    }
                )
            }
        }
    }

    fun exportOfflineLibraryBackup(items: List<OfflineMediaEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Backing up ${items.size} offline file(s) to device storage…") }
            val result = offlineRepo.exportLibraryBackupToDeviceStorage(getApplication(), items)
            _uiState.update {
                it.copy(
                    statusBanner = if (result.ok) {
                        "Backed up ${result.exportedCount} file(s) (${MediaApiClient.formatSize(result.totalBytes)}) to ${result.locationLabel}"
                    } else {
                        result.error ?: "Backup export failed."
                    }
                )
            }
        }
    }

    fun updateSafety(transform: (SafetySettings) -> SafetySettings) {
        val prev = safetySettings.value
        val updated = transform(prev)
        viewModelScope.launch {
            settingsStore.saveSafetySettings(updated)
        }
        val islamicTurnedOn = !prev.islamicMode && updated.islamicMode
        val kidsTurnedOn = !prev.kidsZone && updated.kidsZone
        val lockChanged = prev.lockedCategoryId != updated.lockedCategoryId
        val discoveryFilterChanged = prev.countryFilter != updated.countryFilter ||
            prev.verifiedOnly != updated.verifiedOnly ||
            prev.appLanguage != updated.appLanguage ||
            prev.safe18Plus != updated.safe18Plus

        if (lockChanged && updated.lockedCategoryId.isNotBlank()) {
            val lockedZone = ZoneCatalog.findById(updated.lockedCategoryId)
            _uiState.update {
                it.copy(
                    activeZoneId = lockedZone.id,
                    isSearchActive = false,
                    searchQuery = "",
                    statusBanner = "Category Locked: Only \"${lockedZone.label}\" will be shown."
                )
            }
            fetchSearchFeed(lockedZone.query, SearchSortOption.MOST_RELEVANT, isZoneBrowse = true, safetyOverride = updated)
        } else if (islamicTurnedOn) {
            val currentZone = ZoneCatalog.findById(_uiState.value.activeZoneId)
            val targetZone = if (currentZone.isIslamic) currentZone else ZoneCatalog.findById("islamic_zone")
            _uiState.update {
                it.copy(
                    activeZoneId = targetZone.id,
                    isSearchActive = false,
                    searchQuery = "",
                    statusBanner = "Islamic Mode ON — loading Islamic Waz, Dua Mahfil & Tafsir."
                )
            }
            fetchSearchFeed(targetZone.query, SearchSortOption.MOST_RELEVANT, isZoneBrowse = true, safetyOverride = updated)
        } else if (kidsTurnedOn) {
            val currentZone = ZoneCatalog.findById(_uiState.value.activeZoneId)
            val targetZone = if (currentZone.isKidsSafe && currentZone.id != "explore") currentZone else ZoneCatalog.findById("cartoon_zone")
            _uiState.update {
                it.copy(
                    activeZoneId = targetZone.id,
                    isSearchActive = false,
                    searchQuery = "",
                    statusBanner = "Kids Zone ON — loading Kids Safe cartoons & learning."
                )
            }
            fetchSearchFeed(targetZone.query, SearchSortOption.MOST_RELEVANT, isZoneBrowse = true, safetyOverride = updated)
        } else if (discoveryFilterChanged) {
            val state = _uiState.value
            val q = state.searchQuery.trim()
            val countryChanged = prev.countryFilter != updated.countryFilter
            _uiState.update {
                it.copy(
                    liveSearchSuggestions = ZoneCatalog.countryTrendingSuggestions(updated.countryFilter, updated),
                    statusBanner = if (countryChanged) {
                        "${updated.countryFilter.flag} Switched to ${updated.countryFilter.label} feed & suggestions"
                    } else {
                        it.statusBanner
                    }
                )
            }
            if (state.isSearchActive && q.isNotEmpty()) {
                fetchSearchFeed(q, state.searchSort, isZoneBrowse = false, safetyOverride = updated)
            } else {
                val effectiveZoneId = updated.lockedCategoryId.trim().ifBlank { state.activeZoneId }
                val topic = customTopicLock.value.trim()
                if (effectiveZoneId == "explore" && topic.isEmpty() && !updated.islamicMode && !updated.kidsZone) {
                    loadExploreFeed(isRefresh = true, safetyOverride = updated)
                } else {
                    val zone = ZoneCatalog.findById(effectiveZoneId)
                    val combined = listOf(topic, if (zone.id == "explore") "" else zone.query)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    if (combined.isBlank()) {
                        loadExploreFeed(isRefresh = true)
                    } else {
                        fetchSearchFeed(combined, SearchSortOption.MOST_RELEVANT, isZoneBrowse = true, safetyOverride = updated)
                    }
                }
            }
        }

        // Whenever targeted gender face blur is enabled (from player bar OR Safety Drawer),
        // auto-upgrade an active YouTube MP4 embed to Direct MP4 so ML Kit can scan live frames
        // without ever falling back to full-frame blur.
        if (prev.faceBlurMode != updated.faceBlurMode &&
            updated.faceBlurMode.needsFaceDetection &&
            !updated.faceBlurMode.isFullFrameBlurEnabled
        ) {
            val active = _uiState.value.currentMedia
            if (active != null && active.source == MediaSource.YOUTUBE && _uiState.value.playbackMode == PlaybackMode.MP4) {
                retryDirectStream(active, silent = true)
            }
        }
    }

    fun refreshThermalGuard(safetyOverride: SafetySettings = safetySettings.value): ThermalGuardSnapshot {
        val snapshot = com.example.security.ThermalGuardMonitor.readSnapshot(
            context = getApplication(),
            thermalGuardEnabled = safetyOverride.thermalGuardEnabled,
            hdClarity = safetyOverride.hdClarity,
            smooth1080pEnabled = safetyOverride.smooth1080pEnabled
        )
        _thermalGuard.value = snapshot
        return snapshot
    }

    fun toggleVideoFillCrop() {
        updateSafety { it.copy(videoFillCrop = !it.videoFillCrop) }
    }

    fun runDeviceHealthAudit() {
        viewModelScope.launch(Dispatchers.IO) {
            val report = com.example.security.DeviceHealthSecurityAuditor.runAudit(
                context = getApplication(),
                safety = safetySettings.value,
                cloudflareActive = mediaApi.hasHealthyCloudRelay()
            )
            _deviceHealthAudit.value = report
        }
    }

    /**
     * Executes genuine background remediation for user-facing health issues (mirror/bot-block resets,
     * AI cooldown resets, idle audio error clear, temp file cleanup, stalled download recovery, and
     * Firestore Worker URL sync), then re-runs the real audit and reports honest before/after status.
     */
    fun fixUserDeviceHealthIssues(onDone: (String) -> Unit = {}) {
        if (_isUserHealthFixing.value) return
        viewModelScope.launch {
            _isUserHealthFixing.value = true
            _userHealthFixFeedback.value = null
            try {
                val app = getApplication<Application>()
                val beforeReport = _deviceHealthAudit.value ?: withContext(Dispatchers.IO) {
                    com.example.security.DeviceHealthSecurityAuditor.runAudit(
                        context = app,
                        safety = safetySettings.value,
                        cloudflareActive = mediaApi.hasHealthyCloudRelay()
                    )
                }
                val beforeWarns = beforeReport.checks.count { it.status == com.example.security.AuditCheckStatus.WARN }

                val actionsTaken = mutableListOf<String>()
                val clearedMirrors = mediaApi.clearAllCooldownsAndResetMirrors()
                mediaApi.resetDirectIpBotBlock()
                if (clearedMirrors > 0) actionsTaken += "reset $clearedMirrors route(s)"

                val clearedAi = aiClient.clearProviderCooldowns()
                if (clearedAi > 0) actionsTaken += "cleared $clearedAi AI cooldown(s)"

                if (!BackgroundAudioController.state.value.isPlaying &&
                    !BackgroundAudioController.state.value.error.isNullOrBlank()
                ) {
                    BackgroundAudioController.update { it.copy(error = null, isPreparing = false) }
                    actionsTaken += "cleared idle audio error"
                }

                val recoveredDownloads = recoverStalledAndFailedDownloads()
                if (recoveredDownloads > 0) actionsTaken += "recovered $recoveredDownloads download(s)"

                val cleanedFiles = withContext(Dispatchers.IO) { cleanStaleTempMediaCacheFiles() }
                if (cleanedFiles > 0) actionsTaken += "deleted $cleanedFiles temp file(s)"

                val syncedWorkerUrl = withContext(Dispatchers.IO) {
                    runCatching {
                        val dbId = app.getString(com.example.R.string.firestore_database_id)
                        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
                        com.example.config.EndpointsConfig.syncFromFirestore(app, db)
                    }.getOrDefault("")
                }
                if (syncedWorkerUrl.isNotBlank()) {
                    mediaApi.configureCloudflareEdge(
                        url = syncedWorkerUrl,
                        enabled = true
                    )
                    actionsTaken += "synced Worker endpoint"
                }

                val isOnline = beforeReport.networkTransportLabel != "Offline"
                if (isOnline) {
                    withContext(Dispatchers.IO) {
                        mediaApi.warmUpStartupNetwork()
                    }
                    refreshCloudflareRelaySnapshot(clearStaleProbe = true)
                }

                val afterReport = withContext(Dispatchers.IO) {
                    com.example.security.DeviceHealthSecurityAuditor.runAudit(
                        context = app,
                        safety = safetySettings.value,
                        cloudflareActive = mediaApi.hasHealthyCloudRelay()
                    )
                }
                _deviceHealthAudit.value = afterReport

                val remainingWarns = afterReport.checks.filter { it.status == com.example.security.AuditCheckStatus.WARN }
                val resolvedCount = (beforeWarns - remainingWarns.size).coerceAtLeast(0)
                val userActionHints = remainingWarns.map { check ->
                    when (check.id) {
                        "network_security" -> "connect Wi-Fi or mobile data"
                        "device_lock" -> "enable screen lock in Android Settings"
                        "storage_health" -> "free device storage manually"
                        "thermal_health" -> "let device cool down"
                        "ram_health" -> "close heavy background apps"
                        "os_patch" -> "update Android OS"
                        "apk_integrity" -> "reinstall official APK"
                        "debugger_check" -> "detach USB debugger"
                        else -> check.title.lowercase()
                    }
                }.distinct()

                val feedback = buildString {
                    if (actionsTaken.isNotEmpty()) {
                        append("Done: ${actionsTaken.joinToString(", ")}. ")
                    } else {
                        append("Background routes refreshed (no stale caches found). ")
                    }
                    if (remainingWarns.isEmpty()) {
                        append("All checks healthy (${afterReport.overallScore}/100).")
                    } else {
                        if (resolvedCount > 0) append("Resolved $resolvedCount warning(s). ")
                        append("${remainingWarns.size} warning(s) need your action: ${userActionHints.joinToString(", ")}.")
                    }
                }.trim()

                _userHealthFixFeedback.value = feedback
                onDone(feedback)
            } finally {
                _isUserHealthFixing.value = false
            }
        }
    }

    fun handlePinSubmit(pin: String): String? {
        if (!Regex("^\\d{4}$").matches(pin)) {
            return "Enter a 4-digit numeric PIN."
        }
        val current = safetySettings.value
        val hash = UrlSecurity.hashPin(pin)
        return when {
            !current.hasPin -> {
                updateSafety { it.copy(pinHash = hash, isLocked = true) }
                null
            }
            current.isLocked -> {
                if (hash == current.pinHash) {
                    updateSafety { it.copy(isLocked = false) }
                    null
                } else {
                    "Incorrect PIN."
                }
            }
            else -> {
                updateSafety { it.copy(pinHash = hash, isLocked = true) }
                null
            }
        }
    }

    fun updateAiConfig(config: AiConfig) {
        viewModelScope.launch {
            settingsStore.saveAiConfig(config)
        }
    }

    fun testAiApiKey(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val res = aiClient.testConnection(aiConfig.value)
            onResult(res.getOrElse { it.localizedMessage ?: "API key test failed." })
        }
    }

    fun sendAiPrompt(promptText: String, attachment: AiMediaAttachment? = null) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() && attachment == null) return

        val effectivePrompt = trimmed.ifBlank {
            when (attachment?.type) {
                AiAttachmentType.VIDEO -> "Analyze this video and explain what is happening in detail."
                AiAttachmentType.PHOTO -> "Analyze this photo and explain everything you see in detail."
                null -> return
            }
        }

        val currentLimit = _dailyAiChatLimit.value
        val usedToday = userAiMemoryStore.getDailyAiUsedCount()
        _dailyAiUsedCount.value = usedToday
        if (currentLimit > 0 && usedToday >= currentLimit) {
            val isBn = safetySettings.value.appLanguage == AppLanguage.BN
            val limitMsg = if (isBn) {
                "আজকের ফ্রি AI চ্যাট লিমিট ($currentLimit/$currentLimit) শেষ হয়ে গেছে। আগামীকাল আবার ফ্রি লিমিট রিসেট হবে (অ্যাডমিন TRICK A4IF চাইলে লিমিট বাড়াতে পারবেন)।"
            } else {
                "You've reached today's free AI chat limit ($currentLimit/$currentLimit). Your free quota resets tomorrow automatically (Admin TRICK A4IF can adjust this limit anytime)."
            }
            val userMsg = AiChatMessage(
                id = "u_${System.currentTimeMillis()}",
                isUser = true,
                text = effectivePrompt,
                attachmentLabel = attachment?.summaryLabel,
                attachmentType = attachment?.type?.name?.lowercase()
            )
            val limitReply = AiChatMessage(
                id = "limit_${System.currentTimeMillis()}",
                isUser = false,
                text = limitMsg,
                providerBadge = "Free Daily Quota"
            )
            _uiState.update {
                it.copy(
                    aiMessages = it.aiMessages + userMsg + limitReply,
                    isAiLoading = false,
                    aiError = null
                )
            }
            return
        }

        aiJob?.cancel()
        val priorHistory = _uiState.value.aiMessages
        val userMsg = AiChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = effectivePrompt,
            attachmentLabel = attachment?.summaryLabel,
            attachmentType = attachment?.type?.name?.lowercase()
        )
        _uiState.update {
            it.copy(
                aiMessages = it.aiMessages + userMsg,
                isAiLoading = true,
                aiError = null
            )
        }

        aiJob = viewModelScope.launch {
            try {
                val safety = safetySettings.value
                val zone = ZoneCatalog.findById(_uiState.value.activeZoneId)
                val intent = if (attachment != null && AiAssistantClient.classifyAiIntent(effectivePrompt) == AiIntent.CASUAL_CHAT) {
                    AiIntent.CASUAL_CHAT
                } else {
                    AiAssistantClient.classifyAiIntent(effectivePrompt)
                }

                val candidates: List<MediaItem> = if (intent == AiIntent.CASUAL_CHAT) {
                    emptyList()
                } else {
                    val searchTarget = AiAssistantClient.extractMediaSearchQuery(effectivePrompt)
                    val safetyHint = buildString {
                        append(searchTarget)
                        if (safety.kidsZone) append(" kids safe")
                        if (safety.islamicMode) append(" islamic")
                    }
                    var rawItems = runCatching {
                        mediaApi.searchVideosPage(
                            query = safetyHint,
                            hl = safety.appLanguage.code,
                            countryFilter = safety.countryFilter,
                            verifiedOnly = false
                        ).items
                    }.getOrDefault(emptyList())

                    // Smart second-pass search if country/strict filter returned empty
                    if (rawItems.isEmpty() && searchTarget.isNotBlank()) {
                        rawItems = runCatching {
                            mediaApi.searchVideosPage(
                                query = searchTarget,
                                hl = "en",
                                countryFilter = CountryFilter.ALL,
                                verifiedOnly = false
                            ).items
                        }.getOrDefault(emptyList())
                    }

                    val relaxedSafety = safety.copy(verifiedOnly = false)
                    val safeItems = rawItems.filter { ZoneCatalog.passesSafetyFilter(it, relaxedSafety) }
                    val ranked = ZoneCatalog.rankAndFilterByAuthenticity(
                        items = safeItems.ifEmpty { rawItems },
                        verifiedOnly = false,
                        countryFilter = safety.countryFilter,
                        query = searchTarget
                    )
                    val cleanItems = ranked.filterNot { ZoneCatalog.isNoiseOrClickbait(it.title) }
                    (if (cleanItems.isNotEmpty()) cleanItems else ranked).take(6)
                }

                val memoryPrompt = userAiMemoryStore.buildSystemMemoryPrompt(_userAiMemory.value)
                val (reply, providerBadge) = aiClient.generateRichReply(
                    config = aiConfig.value,
                    activeZoneLabel = zone.label,
                    userPrompt = effectivePrompt,
                    candidates = candidates,
                    intent = intent,
                    language = safety.appLanguage,
                    customAiTrainingNotes = customAiTrainingNotes,
                    countryFilter = safety.countryFilter,
                    conversationHistory = priorHistory,
                    userMemoryPrompt = memoryPrompt,
                    attachedFrames = attachment?.frames.orEmpty(),
                    attachmentDescription = attachment?.summaryLabel,
                    creatorAdminContext = creatorAdminContext
                )

                val assistantMsg = AiChatMessage(
                    id = "a_${System.currentTimeMillis()}",
                    isUser = false,
                    text = reply,
                    candidates = if (intent == AiIntent.CASUAL_CHAT) emptyList() else candidates,
                    providerBadge = providerBadge
                )
                val nextMessages = _uiState.value.aiMessages + assistantMsg
                _uiState.update {
                    it.copy(
                        aiMessages = nextMessages,
                        isAiLoading = false
                    )
                }

                // Increment free daily usage + continuously train per-user AI memory & persist history in background
                viewModelScope.launch(Dispatchers.IO) {
                    val nextUsed = userAiMemoryStore.incrementDailyAiUsage()
                    _dailyAiUsedCount.value = nextUsed
                    val updatedProfile = userAiMemoryStore.learnFromExchange(
                        userPrompt = effectivePrompt,
                        aiReply = reply,
                        mediaItems = candidates
                    )
                    _userAiMemory.value = updatedProfile
                    userAiMemoryStore.saveChatHistory(nextMessages)
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isAiLoading = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAiLoading = false,
                        aiError = e.message ?: "AI request failed. Please try again."
                    )
                }
            }
        }
    }

    fun cancelAiRequest() {
        aiJob?.cancel()
        _uiState.update { it.copy(isAiLoading = false) }
    }

    fun clearAiChat() {
        aiJob?.cancel()
        _uiState.update {
            it.copy(
                aiMessages = emptyList(),
                isAiLoading = false,
                aiError = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            userAiMemoryStore.clearChatHistory()
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null, lastDownloadedMedia = null) }
    }

    fun getFilteredFeed(): List<MediaItem> {
        val state = _uiState.value
        val safety = safetySettings.value
        val topic = customTopicLock.value

        val baseList = if (state.isSearchActive && state.searchQuery.isNotBlank()) {
            ZoneCatalog.filterAndRankSearchResults(
                items = state.rawFeed,
                query = state.correctedSearchQuery.ifBlank { state.searchQuery },
                safety = safety,
                activeZoneId = state.activeZoneId,
                customTopicLock = topic
            )
        } else {
            val zoneScoped = state.rawFeed.filter {
                ZoneCatalog.matchesZoneCategory(it, state.activeZoneId, topic, safety)
            }
            if (state.activeZoneId == "explore" && safety.countryFilter != CountryFilter.ALL) {
                ZoneCatalog.rankAndFilterByAuthenticity(
                    items = zoneScoped,
                    verifiedOnly = safety.verifiedOnly,
                    countryFilter = safety.countryFilter
                )
            } else {
                zoneScoped
            }
        }

        // Apply Shorts Blocker (hides Shorts only when user explicitly enables Shorts Blocker)
        val shortsFiltered = if (safety.blockShorts && state.activeZoneId != "shorts") {
            baseList.filterNot { item ->
                val sec = effectiveDurationSec(item)
                val t = item.title.lowercase()
                item.isShort || (sec in 1L..60L) || t.contains("#shorts") || t.contains("#short")
            }
        } else {
            baseList
        }

        // Apply TRICK A4IF Content Shield (Fake/Dummy, Trailers, Roasting, Explain/Clickbait)
        val shieldFilteredResult = ContentShieldFilter.filterItems(
            items = shortsFiltered,
            safety = safety,
            activeZoneId = state.activeZoneId,
            verdictLookup = { id -> contentShieldAi.getCachedVerdict(id) }
        )
        if (_shieldBlockedStats.value != shieldFilteredResult.stats) {
            _shieldBlockedStats.value = shieldFilteredResult.stats
        }
        val shieldFiltered = shieldFilteredResult.allowed

        // Apply Duration Filter (<5m, 5-20m, >20m)
        val durationFiltered = when (state.durationFilter) {
            DurationFilter.ALL -> shieldFiltered
            DurationFilter.SHORT -> shieldFiltered.filter { item ->
                val sec = effectiveDurationSec(item)
                sec in 1L..299L
            }
            DurationFilter.MEDIUM -> shortsFiltered.filter { item ->
                val sec = effectiveDurationSec(item)
                sec in 300L..1200L
            }
            DurationFilter.LONG -> shortsFiltered.filter { item ->
                val sec = effectiveDurationSec(item)
                sec > 1200L
            }
        }

        // Apply Sort Order
        val sorted = when (state.searchSort) {
            SearchSortOption.MOST_RELEVANT -> durationFiltered
            SearchSortOption.LATEST_UPLOADS -> durationFiltered.sortedByDescending { it.uploadedTimestamp }
            SearchSortOption.MOST_VIEWED -> durationFiltered.sortedByDescending { it.viewsCount }
        }

        // Priority Feed System: boost videos from pinned priority channels to the top
        if (safety.priorityChannels.isEmpty()) return sorted
        val prioritySet = safety.priorityChannels.map { it.lowercase() }.toSet()
        val (priorityItems, regularItems) = sorted.partition { it.channel.lowercase() in prioritySet }
        return priorityItems + regularItems
    }

    fun runAdminLiveDebugProbe(
        config: com.example.firebase.AppControllerConfig,
        repository: com.example.firebase.AdminControllerRepository? = null
    ) {
        if (_isAdminDebugRunning.value) return
        viewModelScope.launch {
            _isAdminDebugRunning.value = true
            try {
                val report = com.example.security.DeviceHealthSecurityAuditor.runLiveFeatureDebugger(
                    context = getApplication(),
                    mediaApiClient = mediaApi,
                    aiClient = aiClient,
                    adminConfig = config,
                    adminRepository = repository,
                    downloadQueue = _uiState.value.downloadQueue
                )
                _adminLiveDebugReport.value = report
            } finally {
                _isAdminDebugRunning.value = false
            }
        }
    }

    private suspend fun syncWorkerEndpointReal(
        repository: com.example.firebase.AdminControllerRepository?
    ): String {
        val app = getApplication<Application>()
        return withContext(Dispatchers.IO) {
            val synced = runCatching {
                if (repository != null) {
                    repository.syncEndpointsFromFirestore()
                } else {
                    val dbId = app.getString(com.example.R.string.firestore_database_id)
                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
                    com.example.config.EndpointsConfig.syncFromFirestore(app, db)
                }
            }.getOrDefault("")
            if (synced.isNotBlank()) {
                mediaApi.configureCloudflareEdge(url = synced, enabled = true)
            }
            synced
        }
    }

    private suspend fun applyRemediationForIssue(
        issueId: String,
        repository: com.example.firebase.AdminControllerRepository?
    ): String {
        return when (issueId) {
            "network_dns" -> {
                val cleared = mediaApi.clearAllCooldownsAndResetMirrors()
                val syncedUrl = syncWorkerEndpointReal(repository)
                mediaApi.warmUpStartupNetwork()
                refreshCloudflareRelaySnapshot(clearStaleProbe = true)
                if (syncedUrl.isNotBlank()) {
                    "Reset $cleared route(s), synced Worker URL & re-warmed network."
                } else {
                    "Reset $cleared route(s) & re-warmed network. Worker URL is still unset in Firestore (app_config/endpoints)."
                }
            }
            "yt_streams" -> {
                val cleared = mediaApi.clearAllCooldownsAndResetMirrors()
                mediaApi.resetDirectIpBotBlock()
                val res = mediaApi.fetchDirectStreams(
                    videoId = "dQw4w9WgXcQ",
                    fastStartup = true,
                    preferAudioOnly = false,
                    forceFresh = true
                )
                val count = res.videoCandidates.size + res.audioCandidates.size
                "Cleared bot shield & $cleared mirror(s); probe returned $count stream(s)."
            }
            "mp3_engine" -> {
                val cleared = mediaApi.clearAllCooldownsAndResetMirrors()
                if (!BackgroundAudioController.state.value.isPlaying &&
                    !BackgroundAudioController.state.value.error.isNullOrBlank()
                ) {
                    BackgroundAudioController.update { it.copy(error = null, isPreparing = false) }
                }
                val res = mediaApi.fetchDirectStreams(
                    videoId = "dQw4w9WgXcQ",
                    fastStartup = true,
                    preferAudioOnly = true,
                    forceFresh = true
                )
                "Reset $cleared mirror(s) & idle audio error; probe returned ${res.audioCandidates.size} audio stream(s)."
            }
            "ai_pool" -> {
                val cleared = aiClient.clearProviderCooldowns()
                aiClient.warmUpZeroKeyModels()
                "Cleared cooldowns on $cleared AI provider(s) & refreshed zero-key model list."
            }
            "firebase_sync" -> {
                val syncedUrl = syncWorkerEndpointReal(repository)
                val ok = if (repository != null) {
                    repository.verifyCurrentSessionWithFirebase()
                } else false
                when {
                    ok && syncedUrl.isNotBlank() -> "Verified Admin session & synced Firestore Worker URL."
                    ok -> "Verified Admin session; Firestore activeWorkerUrl is still empty."
                    syncedUrl.isNotBlank() -> "Synced Firestore Worker URL; Admin sign-in/email verification needed for write access."
                    else -> "Firebase re-sync ran but no active session or activeWorkerUrl was returned (check internet & Admin sign-in)."
                }
            }
            "storage_gallery" -> {
                val recovered = recoverStalledAndFailedDownloads()
                val cleanedTmp = withContext(Dispatchers.IO) { cleanStaleTempMediaCacheFiles() }
                "Recovered $recovered stalled/failed download(s) and cleaned $cleanedTmp temp cache file(s)."
            }
            "blazeface_tflite" -> {
                val (faceOk, genderOk, sdkOk) = withContext(Dispatchers.IO) {
                    val f = runCatching {
                        getApplication<Application>().assets.open("blaze_face_short_range.tflite").use { it.available() > 100_000 }
                    }.getOrDefault(false)
                    val g = runCatching {
                        getApplication<Application>().assets.open("model_gender_q.tflite").use { it.available() > 10_000 }
                    }.getOrDefault(false)
                    val s = runCatching {
                        Class.forName("com.google.mediapipe.tasks.vision.facedetector.FaceDetector")
                        true
                    }.getOrDefault(false)
                    Triple(f, g, s)
                }
                if (faceOk && genderOk && sdkOk) {
                    "Verified Face + Gender .tflite models & MediaPipe runtime."
                } else {
                    "Missing asset/runtime (face=$faceOk, gender=$genderOk, mediaPipe=$sdkOk) — cannot auto-fix; reinstall APK."
                }
            }
            else -> {
                mediaApi.clearAllCooldownsAndResetMirrors()
                "Applied general route reset."
            }
        }
    }

    private fun recoverStalledAndFailedDownloads(): Int {
        var recovered = 0
        _uiState.update { state ->
            val updated = state.downloadQueue.map { task ->
                val isStuckActive = task.status == DownloadTaskStatus.DOWNLOADING &&
                    activeDownloadJobs[task.taskId]?.isActive != true
                if (task.status == DownloadTaskStatus.FAILED || isStuckActive) {
                    recovered++
                    task.copy(
                        status = DownloadTaskStatus.QUEUED,
                        statusMessage = "Auto-recovered — queued…"
                    )
                } else {
                    task
                }
            }
            state.copy(downloadQueue = updated)
        }
        if (recovered > 0) {
            persistDownloadQueueAsync(_uiState.value.downloadQueue)
            pumpDownloadQueue()
        }
        return recovered
    }

    private fun cleanStaleTempMediaCacheFiles(): Int {
        val ctx = getApplication<Application>()
        val cutoff = System.currentTimeMillis() - 12L * 60L * 60L * 1000L
        var removed = 0
        listOfNotNull(ctx.cacheDir, ctx.filesDir).forEach { root ->
            root.listFiles()?.forEach { f ->
                val name = f.name.lowercase()
                if (f.isFile && (name.endsWith(".part") || name.endsWith(".tmp")) && f.lastModified() < cutoff) {
                    if (runCatching { f.delete() }.getOrDefault(false)) removed++
                }
            }
        }
        return removed
    }

    fun fixAdminFeatureIssue(
        issueId: String,
        config: com.example.firebase.AppControllerConfig,
        repository: com.example.firebase.AdminControllerRepository? = null,
        onDone: (String) -> Unit = {}
    ) {
        if (_isAdminDebugRunning.value) return
        viewModelScope.launch {
            _isAdminDebugRunning.value = true
            try {
                val beforeIssues = _adminLiveDebugReport.value?.let { it.warnCount + it.errorCount }
                val actionSummary = applyRemediationForIssue(issueId, repository)
                val report = com.example.security.DeviceHealthSecurityAuditor.runLiveFeatureDebugger(
                    context = getApplication(),
                    mediaApiClient = mediaApi,
                    aiClient = aiClient,
                    adminConfig = config,
                    adminRepository = repository,
                    downloadQueue = _uiState.value.downloadQueue
                )
                _adminLiveDebugReport.value = report
                val afterIssues = report.warnCount + report.errorCount
                val resolvedNote = if (beforeIssues != null) {
                    val resolved = (beforeIssues - afterIssues).coerceAtLeast(0)
                    "Resolved $resolved; $afterIssues remaining"
                } else {
                    "${report.passCount}/${report.items.size} healthy"
                }
                onDone("$actionSummary Re-probed: $resolvedNote.")
            } finally {
                _isAdminDebugRunning.value = false
            }
        }
    }

    fun autoFixAllAdminFeatureIssues(
        config: com.example.firebase.AppControllerConfig,
        repository: com.example.firebase.AdminControllerRepository? = null,
        onDone: (String) -> Unit = {}
    ) {
        if (_isAdminDebugRunning.value) return
        viewModelScope.launch {
            _isAdminDebugRunning.value = true
            try {
                val beforeIssues = _adminLiveDebugReport.value?.let { it.warnCount + it.errorCount }
                val currentItems = _adminLiveDebugReport.value?.items
                    ?.filter { it.status != com.example.security.AdminFeatureProbeStatus.PASS && it.canAutoFix }
                    ?.map { it.id }
                    ?.ifEmpty { null }
                    ?: listOf("network_dns", "yt_streams", "mp3_engine", "ai_pool", "firebase_sync", "storage_gallery")
                currentItems.forEach { id ->
                    applyRemediationForIssue(id, repository)
                }
                val report = com.example.security.DeviceHealthSecurityAuditor.runLiveFeatureDebugger(
                    context = getApplication(),
                    mediaApiClient = mediaApi,
                    aiClient = aiClient,
                    adminConfig = config,
                    adminRepository = repository,
                    downloadQueue = _uiState.value.downloadQueue
                )
                _adminLiveDebugReport.value = report
                val afterIssues = report.warnCount + report.errorCount
                val resultLine = if (afterIssues == 0) {
                    "All ${report.passCount} checks healthy after re-probe."
                } else {
                    val resolved = if (beforeIssues != null) (beforeIssues - afterIssues).coerceAtLeast(0) else 0
                    "Ran ${currentItems.size} fix action(s): resolved $resolved, $afterIssues still need attention."
                }
                onDone(resultLine)
            } finally {
                _isAdminDebugRunning.value = false
            }
        }
    }

    fun fixDegradedMirror(
        mirrorKey: String,
        onDone: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val cleared = mediaApi.clearAllCooldownsAndResetMirrors(specificKey = mirrorKey)
            mediaApi.warmUpStartupNetwork()
            onDone("Reset $mirrorKey ($cleared state(s) cleared) & re-probed mirrors.")
        }
    }

    private fun effectiveDurationSec(item: MediaItem): Long {
        return if (item.durationSec > 0L) item.durationSec
        else MediaApiClient.parseDurationTextToSec(item.durationText)
    }

    override fun onCleared() {
        super.onCleared()
        feedJob?.cancel()
        loadMoreJob?.cancel()
        topicDebounceJob?.cancel()
        liveSuggestJob?.cancel()
        directStreamJob?.cancel()
        startupWarmupJob?.cancel()
        feedPrefetchJob?.cancel()
        upcomingPrewarmJob?.cancel()
        aiJob?.cancel()
        sleepTimerJob?.cancel()
        dubJob?.cancel()
        summaryJob?.cancel()
        sponsorJob?.cancel()
        updateJob?.cancel()
        periodicUpdateJob?.cancel()
        mp3EngineJob?.cancel()
        // Pause (never cancel!) active downloads on ViewModel exit so partial .part files are preserved for next launch
        activeDownloadControls.values.forEach { it.pause() }
        activeDownloadControls.clear()
        DownloadQueuePersistenceStore.saveQueue(
            context = getApplication(),
            tasks = _uiState.value.downloadQueue,
            forceDownloadingToPaused = true
        )
        activeDownloadJobs.values.forEach { it.cancel() }
        activeDownloadJobs.clear()
    }

    companion object {
        private const val PERIODIC_UPDATE_INTERVAL_MS = 6L * 60L * 60L * 1000L
        private const val RETRY_BACKOFF_BASE_MS = 5L * 60L * 1000L
        private const val EXPLORE_CACHE_TTL_MS = 12L * 60L * 60L * 1000L

        internal fun writeExploreFeedCache(file: File, items: List<MediaItem>) {
            runCatching {
                val arr = JSONArray()
                items.take(24).forEach { item ->
                    if (item.id.isNotBlank() && item.title.isNotBlank()) {
                        arr.put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("title", item.title)
                                put("channel", item.channel)
                                put("thumbnailUrl", item.thumbnailUrl)
                                put("durationText", item.durationText)
                                put("durationSec", item.durationSec)
                                put("viewsText", item.viewsText)
                                put("viewsCount", item.viewsCount)
                                put("uploadedTimestamp", item.uploadedTimestamp)
                                put("isShort", item.isShort)
                                put("isVerifiedChannel", item.isVerifiedChannel)
                                put("isOfficialChannel", item.isOfficialChannel)
                                put("authenticityScore", item.authenticityScore)
                            }
                        )
                    }
                }
                val root = JSONObject().apply {
                    put("savedAtMs", System.currentTimeMillis())
                    put("items", arr)
                }
                file.parentFile?.mkdirs()
                file.writeText(root.toString())
            }
        }

        internal fun readExploreFeedCache(
            file: File,
            nowMs: Long = System.currentTimeMillis()
        ): List<MediaItem> = runCatching {
            if (!file.exists() || !file.isFile) return emptyList()
            val root = JSONObject(file.readText())
            val savedAt = root.optLong("savedAtMs", 0L)
            if (savedAt <= 0L || nowMs - savedAt > EXPLORE_CACHE_TTL_MS) return emptyList()
            val arr = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    add(
                        MediaItem(
                            id = id,
                            title = title,
                            channel = obj.optString("channel", "YouTube"),
                            thumbnailUrl = obj.optString("thumbnailUrl", ""),
                            durationText = obj.optString("durationText", ""),
                            durationSec = obj.optLong("durationSec", 0L),
                            viewsText = obj.optString("viewsText", ""),
                            viewsCount = obj.optLong("viewsCount", 0L),
                            uploadedTimestamp = obj.optLong("uploadedTimestamp", 0L),
                            source = MediaSource.YOUTUBE,
                            isShort = obj.optBoolean("isShort", false),
                            isVerifiedChannel = obj.optBoolean("isVerifiedChannel", false),
                            isOfficialChannel = obj.optBoolean("isOfficialChannel", false),
                            authenticityScore = obj.optInt("authenticityScore", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
