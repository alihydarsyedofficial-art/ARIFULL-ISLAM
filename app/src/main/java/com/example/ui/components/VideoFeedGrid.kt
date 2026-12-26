package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.firebase.AppControllerConfig
import com.example.firebase.AppFeatureFlags
import com.example.model.AutoDubState
import com.example.model.BackgroundPlaybackState
import com.example.model.DubVoiceGender
import com.example.model.DubbingLanguage
import com.example.model.MediaItem
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict
import com.example.model.PlaybackMode
import com.example.model.SafetySettings
import com.example.model.SponsorSegment
import com.example.model.VideoSummaryState
import com.example.util.ZoneCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

private val YOUTUBE_SHORTS_RED = Color(0xFFFF0033)

private val CHANNEL_AVATAR_PALETTE = listOf(
    Color(0xFFE53935),
    Color(0xFF1E88E5),
    Color(0xFF43A047),
    Color(0xFF8E24AA),
    Color(0xFFFB8C00),
    Color(0xFF00897B),
    Color(0xFFD81B60),
    Color(0xFF3949AB)
)

private fun isShortFormMedia(item: MediaItem): Boolean {
    val dur = item.durationText.trim().uppercase()
    if (dur == "LIVE" || dur == "UPCOMING" || dur == "PREMIERE") return false
    if (item.durationSec > 60L) return false
    val t = item.title.lowercase()
    if (t.contains("live stream") || t.contains("24/7 live") || t.contains("full movie") || t.contains("full natok")) {
        return false
    }
    if (item.isShort) return true
    if (dur == "SHORTS") return true
    if (item.durationSec in 1L..60L) return true
    return t.contains("#shorts") || t.contains("#short")
}

private fun channelAvatarColor(channel: String): Color {
    val idx = abs(channel.trim().lowercase().hashCode()) % CHANNEL_AVATAR_PALETTE.size
    return CHANNEL_AVATAR_PALETTE[idx]
}

private fun channelInitial(channel: String): String {
    val clean = channel.trim()
    val first = clean.firstOrNull { it.isLetterOrDigit() } ?: return "Y"
    return first.uppercase()
}

@Composable
fun VideoFeedGrid(
    feed: List<MediaItem>,
    isLoading: Boolean,
    errorMessage: String?,
    activeZoneId: String,
    customTopicLock: String,
    isSearchActive: Boolean,
    searchQuery: String,
    currentMedia: MediaItem?,
    playbackMode: PlaybackMode = PlaybackMode.MP4,
    backgroundPlayback: BackgroundPlaybackState = BackgroundPlaybackState(),
    controllerConfig: AppControllerConfig = AppControllerConfig(),
    sponsorSegments: List<SponsorSegment>,
    isMiniPlayer: Boolean,
    directStreamFailed: Boolean = false,
    isDirectStreamLoading: Boolean = false,
    sleepTimerRemainingSec: Int?,
    safety: SafetySettings,
    autoDubState: AutoDubState,
    videoSummaryState: VideoSummaryState = VideoSummaryState(),
    mirrorProbeStatus: com.example.data.MirrorProbeStatus = com.example.data.MirrorProbeStatus(),
    streamStateFeedback: String = "",
    prebufferedVideoIds: Set<String> = emptySet(),
    offlineMediaIds: Set<String> = emptySet(),
    onSwitchPlaybackMode: (PlaybackMode, Long) -> Unit = { _, _ -> },
    onToggleBgPlayPause: () -> Unit = {},
    onSelectDubLanguage: (DubbingLanguage) -> Unit,
    onSelectDubVoiceGender: (DubVoiceGender) -> Unit = {},
    onToggleDubMuteOriginal: (Boolean) -> Unit,
    onToggleDubSubtitles: (Boolean) -> Unit,
    onToggleDubVoice: (Boolean) -> Unit,
    onToggleBilingualCaptions: () -> Unit,
    onToggleSummaryExpanded: () -> Unit = {},
    onSummarizeVideo: () -> Unit = {},
    onToggleFullscreenLandscape: (Boolean) -> Unit = {},
    onStartBackgroundPlay: (MediaItem, Long) -> Unit,
    onCycleFaceBlur: () -> Unit,
    onToggleWomenFaceBlur: () -> Unit = {},
    onToggleMenFaceBlur: () -> Unit = {},
    onToggleAutoSponsorSkip: () -> Unit,
    onTogglePriorityChannel: (String) -> Unit,
    onToggleSubscribeChannel: (String) -> Unit = {},
    onBrowseSubscribedChannel: (String) -> Unit = {},
    onSelectZone: (String) -> Unit,
    onRetryFeed: () -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onPlayMp3: (MediaItem) -> Unit = {},
    onAddToQueue: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit,
    onDownloadToGallery: (MediaItem, String) -> Unit = onDownloadMedia,
    unlistedDirectItem: MediaItem? = null,
    onNext: () -> Unit,
    onVideoEnded: () -> Unit = onNext,
    onRetryDirectStream: (MediaItem) -> Unit,
    onSilentRetryDirectStream: (MediaItem) -> Unit = onRetryDirectStream,
    onToggleMiniPlayer: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onClosePlayer: () -> Unit,
    onUpdateAbLoop: (Int?, Int?) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    welcomeMessageOverride: String? = null,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = true,
    onRefreshFeed: () -> Unit = onRetryFeed,
    onLoadMore: () -> Unit = {},
    onAskAiAboutVideo: (MediaItem) -> Unit = {},
    cardVerifications: Map<String, MovieVerificationState> = emptyMap(),
    onVerifyMovieCard: (MediaItem) -> Unit = {},
    reportedFakeVideoIds: Set<String> = emptySet(),
    onReportFakeMovie: (MediaItem) -> Unit = {},
    topContentSpacerDp: androidx.compose.ui.unit.Dp = 0.dp,
    bottomExtraPaddingDp: androidx.compose.ui.unit.Dp = 0.dp,
    scrollToTopNonce: Int = 0,
    onScrollAwayFromPlayerChanged: (Boolean) -> Unit = {},
    onVisibleItemsChanged: (List<MediaItem>) -> Unit = {},
    homeToolsHeader: (@Composable () -> Unit)? = null,
    watchedMediaIds: Set<String> = emptySet(),
    dimWatched: Boolean = false,
    onOpenChannelPreview: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val features = controllerConfig.features
    val distinctFeed = remember(feed) { feed.distinctBy { it.id } }
    val isShortsOnlyMode = !isSearchActive && activeZoneId == "shorts"
    val (shortItems, regularItems) = remember(distinctFeed, isShortsOnlyMode, safety.blockShorts) {
        if (isShortsOnlyMode) {
            distinctFeed to emptyList()
        } else if (safety.blockShorts) {
            emptyList<MediaItem>() to distinctFeed
        } else {
            distinctFeed.partition { isShortFormMedia(it) }
        }
    }
    val prioritySet = remember(safety.priorityChannels) {
        safety.priorityChannels.map { it.lowercase() }.toSet()
    }
    val subscribedSet = remember(safety.subscribedChannels) {
        safety.subscribedChannels.map { it.lowercase() }.toSet()
    }
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState, distinctFeed.size, isLoading, isLoadingMore, hasMore) {
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total to lastVisible
        }
            .distinctUntilChanged()
            .collect { (total, lastVisible) ->
                if (distinctFeed.isNotEmpty() && hasMore && !isLoading && !isLoadingMore && total > 0 && lastVisible >= total - 8) {
                    onLoadMore()
                }
            }
    }

    var suppressAutoFloatUntilMs by remember { mutableStateOf(0L) }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce > 0) {
            suppressAutoFloatUntilMs = android.os.SystemClock.elapsedRealtime() + 750L
            runCatching { gridState.scrollToItem(0) }
        }
    }

    LaunchedEffect(gridState, currentMedia?.id) {
        if (currentMedia == null) {
            onScrollAwayFromPlayerChanged(false)
            return@LaunchedEffect
        }
        suppressAutoFloatUntilMs = android.os.SystemClock.elapsedRealtime() + 450L
        snapshotFlow {
            val pastFirst = gridState.firstVisibleItemIndex >= 1 || gridState.firstVisibleItemScrollOffset > 96
            pastFirst to gridState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { (scrolledAway, isUserScrolling) ->
                val nowMs = android.os.SystemClock.elapsedRealtime()
                if (scrolledAway) {
                    if (isUserScrolling && nowMs >= suppressAutoFloatUntilMs) {
                        onScrollAwayFromPlayerChanged(true)
                    }
                } else {
                    onScrollAwayFromPlayerChanged(false)
                }
            }
    }

    val feedById = remember(distinctFeed) { distinctFeed.associateBy { it.id } }
    LaunchedEffect(gridState, feedById) {
        if (feedById.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .mapNotNull { info ->
                    val rawKey = info.key as? String ?: return@mapNotNull null
                    rawKey.removePrefix("short_grid_")
                }
                .filter { it in feedById }
                .take(4)
        }
            .distinctUntilChanged()
            .collectLatest { visibleIds ->
                if (visibleIds.isEmpty()) return@collectLatest
                delay(420L)
                val visibleMedia = visibleIds.mapNotNull { feedById[it] }
                if (visibleMedia.isNotEmpty()) {
                    onVisibleItemsChanged(visibleMedia)
                }
            }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Reserve measured height when expanded PlayerStage is pinned above feed by MainActivity
        if (topContentSpacerDp > 0.dp) {
            Spacer(modifier = Modifier.height(topContentSpacerDp))
        }

        // Categories live inside the Control Panel drawer to avoid duplicate headers on the main Explore feed.

        // Live Sleep Timer indicator banner while browsing the feed
        if (sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("feed_sleep_timer_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = "Active sleep timer",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Sleep Timer active · Auto-pause in ${
                            com.example.data.MediaApiClient.formatDuration(sleepTimerRemainingSec.toLong())
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Zero-login Subscribed Channels quick-access strip (no Gmail required)
        if (safety.subscribedChannels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscribed_channels_strip")
            ) {
                items(safety.subscribedChannels.toList().sorted(), key = { "sub_chip_$it" }) { channel ->
                    Surface(
                        onClick = { onBrowseSubscribedChannel(channel) },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.testTag("subscribed_channel_chip_$channel")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "Subscribed",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = channel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideGrid = maxWidth >= 600.dp
            val gridColumns = when {
                isShortsOnlyMode -> GridCells.Adaptive(minSize = 168.dp)
                isWideGrid -> GridCells.Adaptive(minSize = 280.dp)
                else -> GridCells.Fixed(1)
            }
            val showSkeletonShimmer = isLoading || (distinctFeed.isNotEmpty() && isLoadingMore)
            val sharedShimmerProgress = if (showSkeletonShimmer) {
                rememberSharedFeedShimmerProgress()
            } else {
                0f
            }

            LazyVerticalGrid(
                state = gridState,
                columns = gridColumns,
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 104.dp + bottomExtraPaddingDp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("explore_video_grid")
            ) {
                if (homeToolsHeader != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "b3_home_tools_header") {
                        homeToolsHeader()
                    }
                }
                // Show Topic Lock context strip only when topic-locked (search title already shown cleanly by MainActivity when needed)
                if (customTopicLock.isNotBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search_context_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Topic Lock: $customTopicLock",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${distinctFeed.size} videos",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isSearchActive && unlistedDirectItem != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "unlisted_video_direct_card") {
                        UnlistedVideoDirectCard(
                            item = unlistedDirectItem,
                            canPlayMp4 = features.mp4Mode,
                            canPlayMp3 = features.mp3Mode,
                            canDownload = features.downloads,
                            onPlayMp4 = { onPlayMedia(unlistedDirectItem) },
                            onPlayMp3 = { onPlayMp3(unlistedDirectItem) },
                            onSaveGalleryMp4 = { onDownloadToGallery(unlistedDirectItem, "mp4") },
                            onSaveGalleryMp3 = { onDownloadToGallery(unlistedDirectItem, "mp3") }
                        )
                    }
                }

                if (isLoading && distinctFeed.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "refreshing_zone_shimmer_strip") {
                        var stripWidthPx by remember { mutableStateOf(0f) }
                        val stripBrush = rememberFeedShimmerBrush(
                            shimmerProgress = sharedShimmerProgress,
                            containerWidthPx = stripWidthPx
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { if (it.width > 0) stripWidthPx = it.width.toFloat() }
                                .testTag("feed_refresh_shimmer_strip")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(stripBrush)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Updating zone streams & pre-warming playback…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (isLoading && distinctFeed.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading_skeleton_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("feed_skeleton_loading_header")
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Fetching fresh streams & pre-warming playback…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    val skeletonSlots = listOf(0, 1, 2, 3, 4, 5)
                    items(skeletonSlots, key = { idx -> "feed_skeleton_card_$idx" }) { idx ->
                        if (isShortsOnlyMode) {
                            ShortSkeletonCard(
                                shimmerProgress = sharedShimmerProgress,
                                phaseOffset = idx * 0.12f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_skeleton_card_$idx")
                            )
                        } else {
                            VideoFeedSkeletonCard(
                                shimmerProgress = sharedShimmerProgress,
                                phaseOffset = idx * 0.12f,
                                isWideGrid = isWideGrid,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_skeleton_card_$idx")
                            )
                        }
                    }
                } else if (distinctFeed.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = errorMessage ?: "No videos match the active filter.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = onRetryFeed,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("retry_feed_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reload Feed")
                                }
                            }
                        }
                    }
                } else if (isShortsOnlyMode) {
                    // Dedicated YouTube Shorts vertical 9:16 grid
                    items(shortItems, key = { "short_grid_${it.id}" }) { item ->
                        YouTubeShortCard(
                            item = item,
                            features = features,
                            isPriorityChannel = item.channel.lowercase() in prioritySet,
                            isSubscribedChannel = item.channel.lowercase() in subscribedSet,
                            isAvailableOffline = item.id in offlineMediaIds,
                            isLoadingStream = currentMedia?.id == item.id && isDirectStreamLoading,
                            isPrebuffered = item.id in prebufferedVideoIds,
                            onPlay = { onPlayMedia(item) },
                            onPlayMp3 = { onPlayMp3(item) },
                            onAddToQueue = { onAddToQueue(item) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onDownloadMp4 = { onDownloadMedia(item, "mp4") },
                            onDownloadMp3 = { onDownloadMedia(item, "mp3") },
                            onTogglePriority = { onTogglePriorityChannel(item.channel) },
                            onToggleSubscribe = { onToggleSubscribeChannel(item.channel) },
                            onAskAi = { onAskAiAboutVideo(item) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    // Authentic YouTube Home Flow: videos -> Shorts shelf -> videos -> Shorts shelf 2 -> videos
                    val showShortsShelf = shortItems.size >= 2
                    val leadCount = if (isWideGrid) 6 else 2
                    val firstBatch = if (showShortsShelf) regularItems.take(leadCount) else regularItems
                    val middleBatch = if (showShortsShelf) regularItems.drop(leadCount).take(12) else emptyList()
                    val tailBatch = if (showShortsShelf) regularItems.drop(leadCount + 12) else emptyList()
                    val firstShelfShorts = shortItems.take(10)
                    val secondShelfShorts = shortItems.drop(10).take(10)

                    items(firstBatch, key = { it.id }) { item ->
                        YouTubeVideoFeedCard(
                            item = item,
                            isWideGrid = isWideGrid,
                            features = features,
                            isPriorityChannel = item.channel.lowercase() in prioritySet,
                            isSubscribedChannel = item.channel.lowercase() in subscribedSet,
                            isAvailableOffline = item.id in offlineMediaIds,
                            isLoadingStream = currentMedia?.id == item.id && isDirectStreamLoading,
                            streamStateFeedback = if (currentMedia?.id == item.id) streamStateFeedback else "",
                            isPrebuffered = item.id in prebufferedVideoIds,
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "movie_zone" || ZoneCatalog.isLatestMovieOrNatok(item),
                            isReportedFake = item.id in reportedFakeVideoIds,
                            onVerifyMovie = { onVerifyMovieCard(item) },
                            onReportFake = { onReportFakeMovie(item) },
                            onTogglePriority = { onTogglePriorityChannel(item.channel) },
                            onToggleSubscribe = { onToggleSubscribeChannel(item.channel) },
                            onPlay = { onPlayMedia(item) },
                            onPlayMp3 = { onPlayMp3(item) },
                            onAddToQueue = { onAddToQueue(item) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onDownloadMp4 = { onDownloadMedia(item, "mp4") },
                            onDownloadMp3 = { onDownloadMedia(item, "mp3") },
                            onAskAi = { onAskAiAboutVideo(item) },
                            isWatched = item.id in watchedMediaIds,
                            dimWatched = dimWatched,
                            onChannelPreview = onOpenChannelPreview
                        )
                    }

                    if (firstShelfShorts.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "youtube_shorts_shelf_1") {
                            YouTubeShortsShelf(
                                shorts = firstShelfShorts,
                                features = features,
                                prioritySet = prioritySet,
                                subscribedSet = subscribedSet,
                                offlineMediaIds = offlineMediaIds,
                                loadingMediaId = if (isDirectStreamLoading) currentMedia?.id else null,
                                prebufferedVideoIds = prebufferedVideoIds,
                                onViewAllShorts = { onSelectZone("shorts") },
                                onPlay = onPlayMedia,
                                onPlayMp3 = onPlayMp3,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onDownloadMedia = onDownloadMedia,
                                onTogglePriorityChannel = onTogglePriorityChannel,
                                onToggleSubscribeChannel = onToggleSubscribeChannel,
                                onAskAiAboutVideo = onAskAiAboutVideo
                            )
                        }
                    }

                    items(middleBatch, key = { it.id }) { item ->
                        YouTubeVideoFeedCard(
                            item = item,
                            isWideGrid = isWideGrid,
                            features = features,
                            isPriorityChannel = item.channel.lowercase() in prioritySet,
                            isSubscribedChannel = item.channel.lowercase() in subscribedSet,
                            isAvailableOffline = item.id in offlineMediaIds,
                            isLoadingStream = currentMedia?.id == item.id && isDirectStreamLoading,
                            streamStateFeedback = if (currentMedia?.id == item.id) streamStateFeedback else "",
                            isPrebuffered = item.id in prebufferedVideoIds,
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "movie_zone" || ZoneCatalog.isLatestMovieOrNatok(item),
                            isReportedFake = item.id in reportedFakeVideoIds,
                            onVerifyMovie = { onVerifyMovieCard(item) },
                            onReportFake = { onReportFakeMovie(item) },
                            onTogglePriority = { onTogglePriorityChannel(item.channel) },
                            onToggleSubscribe = { onToggleSubscribeChannel(item.channel) },
                            onPlay = { onPlayMedia(item) },
                            onPlayMp3 = { onPlayMp3(item) },
                            onAddToQueue = { onAddToQueue(item) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onDownloadMp4 = { onDownloadMedia(item, "mp4") },
                            onDownloadMp3 = { onDownloadMedia(item, "mp3") },
                            onAskAi = { onAskAiAboutVideo(item) },
                            isWatched = item.id in watchedMediaIds,
                            dimWatched = dimWatched,
                            onChannelPreview = onOpenChannelPreview
                        )
                    }

                    if (secondShelfShorts.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "youtube_shorts_shelf_2") {
                            YouTubeShortsShelf(
                                shorts = secondShelfShorts,
                                features = features,
                                prioritySet = prioritySet,
                                subscribedSet = subscribedSet,
                                offlineMediaIds = offlineMediaIds,
                                loadingMediaId = if (isDirectStreamLoading) currentMedia?.id else null,
                                prebufferedVideoIds = prebufferedVideoIds,
                                onViewAllShorts = { onSelectZone("shorts") },
                                onPlay = onPlayMedia,
                                onPlayMp3 = onPlayMp3,
                                onAddToQueue = onAddToQueue,
                                onAddToPlaylist = onAddToPlaylist,
                                onDownloadMedia = onDownloadMedia,
                                onTogglePriorityChannel = onTogglePriorityChannel,
                                onToggleSubscribeChannel = onToggleSubscribeChannel,
                                onAskAiAboutVideo = onAskAiAboutVideo
                            )
                        }
                    }

                    items(tailBatch, key = { it.id }) { item ->
                        YouTubeVideoFeedCard(
                            item = item,
                            isWideGrid = isWideGrid,
                            features = features,
                            isPriorityChannel = item.channel.lowercase() in prioritySet,
                            isSubscribedChannel = item.channel.lowercase() in subscribedSet,
                            isAvailableOffline = item.id in offlineMediaIds,
                            isLoadingStream = currentMedia?.id == item.id && isDirectStreamLoading,
                            streamStateFeedback = if (currentMedia?.id == item.id) streamStateFeedback else "",
                            isPrebuffered = item.id in prebufferedVideoIds,
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "movie_zone" || ZoneCatalog.isLatestMovieOrNatok(item),
                            isReportedFake = item.id in reportedFakeVideoIds,
                            onVerifyMovie = { onVerifyMovieCard(item) },
                            onReportFake = { onReportFakeMovie(item) },
                            onTogglePriority = { onTogglePriorityChannel(item.channel) },
                            onToggleSubscribe = { onToggleSubscribeChannel(item.channel) },
                            onPlay = { onPlayMedia(item) },
                            onPlayMp3 = { onPlayMp3(item) },
                            onAddToQueue = { onAddToQueue(item) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onDownloadMp4 = { onDownloadMedia(item, "mp4") },
                            onDownloadMp3 = { onDownloadMedia(item, "mp3") },
                            onAskAi = { onAskAiAboutVideo(item) },
                            isWatched = item.id in watchedMediaIds,
                            dimWatched = dimWatched,
                            onChannelPreview = onOpenChannelPreview
                        )
                    }
                }

                if (distinctFeed.isNotEmpty() && isLoadingMore) {
                    val moreSlots = if (isWideGrid || isShortsOnlyMode) listOf(0, 1, 2) else listOf(0, 1)
                    items(moreSlots, key = { idx -> "feed_more_skeleton_$idx" }) { idx ->
                        if (isShortsOnlyMode) {
                            ShortSkeletonCard(
                                shimmerProgress = sharedShimmerProgress,
                                phaseOffset = idx * 0.16f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_more_skeleton_card_$idx")
                            )
                        } else {
                            VideoFeedSkeletonCard(
                                shimmerProgress = sharedShimmerProgress,
                                phaseOffset = idx * 0.16f,
                                isWideGrid = isWideGrid,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_more_skeleton_card_$idx")
                            )
                        }
                    }
                }

                if (distinctFeed.isNotEmpty() && (isLoadingMore || hasMore)) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "infinite_feed_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMore) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Fetching more streams…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.testTag("load_more_videos_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Load More Videos")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberSharedFeedShimmerProgress(): Float {
    val transition = rememberInfiniteTransition(label = "feed_skeleton_shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )
    return progress
}

@Composable
private fun rememberFeedShimmerBrush(
    shimmerProgress: Float,
    containerWidthPx: Float,
    phaseOffset: Float = 0f
): Brush {
    val safeWidth = containerWidthPx.coerceAtLeast(320f)
    val bandWidth = (safeWidth * 0.42f).coerceIn(160f, 520f)
    val shifted = (shimmerProgress + phaseOffset) % 1f
    val startX = -bandWidth + shifted * (safeWidth + bandWidth * 2f)
    val baseColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(startX, 0f),
        end = Offset(startX + bandWidth, bandWidth * 0.65f)
    )
}

@Composable
private fun VideoFeedSkeletonCard(
    shimmerProgress: Float,
    phaseOffset: Float,
    isWideGrid: Boolean,
    modifier: Modifier = Modifier
) {
    var cardWidthPx by remember { mutableStateOf(0f) }
    val shimmerBrush = rememberFeedShimmerBrush(
        shimmerProgress = shimmerProgress,
        containerWidthPx = cardWidthPx,
        phaseOffset = phaseOffset
    )
    Column(
        modifier = modifier.onSizeChanged { if (it.width > 0) cardWidthPx = it.width.toFloat() },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(if (isWideGrid) 14.dp else 12.dp))
                .background(shimmerBrush)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(if (isWideGrid) 14.dp else 12.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .width(44.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.66f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.46f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(shimmerBrush)
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 18.dp, height = 24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerBrush)
            )
        }
    }
}

@Composable
private fun ShortSkeletonCard(
    shimmerProgress: Float,
    phaseOffset: Float,
    modifier: Modifier = Modifier
) {
    var cardWidthPx by remember { mutableStateOf(0f) }
    val shimmerBrush = rememberFeedShimmerBrush(
        shimmerProgress = shimmerProgress,
        containerWidthPx = cardWidthPx,
        phaseOffset = phaseOffset
    )
    Box(
        modifier = modifier
            .onSizeChanged { if (it.width > 0) cardWidthPx = it.width.toFloat() }
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(14.dp))
            .background(shimmerBrush)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.54f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.35f))
            )
        }
    }
}

@Composable
private fun YouTubeCategoryChipBar(
    activeZoneId: String,
    isSearchActive: Boolean,
    isLoading: Boolean,
    onSelectZone: (String) -> Unit,
    onRefreshFeed: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(ZoneCatalog.ZONES, key = { it.id }) { zone ->
                val selected = zone.id == activeZoneId && !isSearchActive
                val isShortsChip = zone.id == "shorts"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        selected -> Color(0xFFF1F1F1)
                        isShortsChip -> YOUTUBE_SHORTS_RED.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectZone(zone.id) }
                        .testTag("zone_chip_${zone.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isShortsChip) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = YOUTUBE_SHORTS_RED,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = zone.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color(0xFF0F0F0F) else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
            item(key = "yt_fresh_refresh_chip") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isLoading) { onRefreshFeed() }
                        .testTag("fresh_feed_refresh_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh for fresh random YouTube videos",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Refresh",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    }
}

@Composable
private fun YouTubeShortsShelf(
    shorts: List<MediaItem>,
    features: AppFeatureFlags,
    prioritySet: Set<String>,
    subscribedSet: Set<String> = emptySet(),
    offlineMediaIds: Set<String>,
    loadingMediaId: String? = null,
    prebufferedVideoIds: Set<String> = emptySet(),
    onViewAllShorts: () -> Unit,
    onPlay: (MediaItem) -> Unit,
    onPlayMp3: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit,
    onTogglePriorityChannel: (String) -> Unit,
    onToggleSubscribeChannel: (String) -> Unit = {},
    onAskAiAboutVideo: (MediaItem) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("youtube_shorts_shelf")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(YOUTUBE_SHORTS_RED),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "Shorts",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "Shorts",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            TextButton(
                onClick = onViewAllShorts,
                modifier = Modifier.testTag("shorts_shelf_see_all")
            ) {
                Text(
                    text = "View all",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(shorts, key = { "short_shelf_${it.id}" }) { shortItem ->
                YouTubeShortCard(
                    item = shortItem,
                    features = features,
                    isPriorityChannel = shortItem.channel.lowercase() in prioritySet,
                    isSubscribedChannel = shortItem.channel.lowercase() in subscribedSet,
                    isAvailableOffline = shortItem.id in offlineMediaIds,
                    isLoadingStream = loadingMediaId == shortItem.id,
                    isPrebuffered = shortItem.id in prebufferedVideoIds,
                    onPlay = { onPlay(shortItem) },
                    onPlayMp3 = { onPlayMp3(shortItem) },
                    onAddToQueue = { onAddToQueue(shortItem) },
                    onAddToPlaylist = { onAddToPlaylist(shortItem) },
                    onDownloadMp4 = { onDownloadMedia(shortItem, "mp4") },
                    onDownloadMp3 = { onDownloadMedia(shortItem, "mp3") },
                    onTogglePriority = { onTogglePriorityChannel(shortItem.channel) },
                    onToggleSubscribe = { onToggleSubscribeChannel(shortItem.channel) },
                    onAskAi = { onAskAiAboutVideo(shortItem) },
                    modifier = Modifier.width(152.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

@Composable
private fun YouTubeShortCard(
    item: MediaItem,
    features: AppFeatureFlags,
    isPriorityChannel: Boolean,
    isSubscribedChannel: Boolean = false,
    isAvailableOffline: Boolean,
    isLoadingStream: Boolean = false,
    isPrebuffered: Boolean = false,
    onPlay: () -> Unit,
    onPlayMp3: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadMp4: () -> Unit,
    onDownloadMp3: () -> Unit,
    onTogglePriority: () -> Unit,
    onToggleSubscribe: () -> Unit = {},
    onAskAi: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF121212))
            .clickable(onClick = onPlay)
            .testTag("short_card_${item.id}")
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (isLoadingStream) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0D0E14))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape)
                        .testTag("card_play_loading_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        strokeWidth = 2.4.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.16f)
                    )
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_loading_video_stream),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else if (isPrebuffered) {
            Surface(
                color = Color(0xCC0B0C12),
                shape = RoundedCornerShape(6.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .testTag("prebuffered_badge_${item.id}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = stringResource(R.string.cd_prebuffered_instant),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = stringResource(R.string.stream_instant_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Subtle scrim strictly at the bottom text band so thumbnail center stays 100% clean
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                    )
                )
        )

        // High-contrast 3-dot advanced actions menu on top-right for APK clarity
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("short_menu_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Short options",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            VideoActionDropdownMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                item = item,
                features = features,
                isPriorityChannel = isPriorityChannel,
                isSubscribedChannel = isSubscribedChannel,
                onPlayMp4 = onPlay,
                onPlayMp3 = onPlayMp3,
                onDownloadMp4 = onDownloadMp4,
                onDownloadMp3 = onDownloadMp3,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onTogglePriority = onTogglePriority,
                onToggleSubscribe = onToggleSubscribe,
                onAskAi = onAskAi
            )
        }

        if (isAvailableOffline) {
            Surface(
                color = Color(0xFF047857).copy(alpha = 0.92f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Saved Offline",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(13.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 16.sp),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.viewsText.isNotBlank()) {
                Text(
                    text = item.viewsText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YouTubeVideoFeedCard(
    item: MediaItem,
    isWideGrid: Boolean,
    features: AppFeatureFlags,
    isPriorityChannel: Boolean,
    isSubscribedChannel: Boolean = false,
    isAvailableOffline: Boolean = false,
    isLoadingStream: Boolean = false,
    streamStateFeedback: String = "",
    isPrebuffered: Boolean = false,
    verificationState: MovieVerificationState? = null,
    showQuickVerifyChip: Boolean = false,
    isReportedFake: Boolean = false,
    onVerifyMovie: () -> Unit = {},
    onReportFake: () -> Unit = {},
    onTogglePriority: () -> Unit,
    onToggleSubscribe: () -> Unit = {},
    onPlay: () -> Unit,
    onPlayMp3: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadMp4: () -> Unit,
    onDownloadMp3: () -> Unit,
    onAskAi: () -> Unit = {},
    isWatched: Boolean = false,
    dimWatched: Boolean = false,
    onChannelPreview: ((String) -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isWatched && dimWatched) 0.52f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            .clickable(onClick = onPlay)
            .padding(bottom = 14.dp)
            .testTag("video_card_${item.id}")
    ) {
        // 100% CLEAN, UNOBSTRUCTED 16:9 YOUTUBE THUMBNAIL (no muddy gradient overlay!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(thumbShape)
                .background(Color(0xFF0F0F0F))
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoadingStream) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC0D0E14))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                            .testTag("card_play_loading_${item.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(46.dp),
                            strokeWidth = 2.6.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.16f)
                        )
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_loading_video_stream),
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    @Suppress("UNUSED_EXPRESSION")
                    streamStateFeedback
                }
            } else if (isPrebuffered) {
                Surface(
                    color = Color(0xCC0B0C12),
                    shape = RoundedCornerShape(6.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .testTag("prebuffered_badge_${item.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = stringResource(R.string.cd_prebuffered_instant),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(R.string.stream_instant_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isWatched) {
                Surface(
                    color = Color(0xD90B0E17),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "Watched",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (isAvailableOffline) {
                Surface(
                    color = Color(0xFF047857).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .testTag("offline_available_badge_${item.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Available Offline",
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (item.durationText.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = item.durationText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Authentic YouTube Metadata Row: Avatar + Title + Channel/Views + 3-dot Advanced Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 4.dp,
                    top = 12.dp
                ),
            verticalAlignment = Alignment.Top
        ) {
            // Circular YouTube Channel Avatar (tap for Channel Quick-Preview #78)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(enabled = onChannelPreview != null && item.channel.isNotBlank()) {
                        onChannelPreview?.invoke(item.channel)
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(channelAvatarColor(item.channel)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channelInitial(item.channel),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildList {
                    if (isPriorityChannel) add("★")
                    if (item.channel.isNotBlank()) add(item.channel)
                    if (item.viewsText.isNotBlank()) add(item.viewsText)
                }.joinToString(" • ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onChannelPreview != null && item.channel.isNotBlank()) {
                        Modifier
                            .heightIn(min = 24.dp)
                            .clickable { onChannelPreview(item.channel) }
                    } else {
                        Modifier
                    }
                )
                val aiVerdict = verificationState?.verdict ?: MovieVerifyVerdict.UNKNOWN
                val isAiVerifiedReal = aiVerdict == MovieVerifyVerdict.VERIFIED_REAL
                val isAiNonVerified = aiVerdict == MovieVerifyVerdict.NON_VERIFIED_FAKE
                val isAiChecking = verificationState?.isLoading == true
                val communityReports = verificationState?.communityFakeReports ?: 0
                val isCommunityFlagged = verificationState?.communityFlagged == true || communityReports >= 3
                val isFromCloudCache = verificationState?.fromCloudCache == true
                val showReportChip = showQuickVerifyChip || verificationState != null || isReportedFake

                if (isAiVerifiedReal || isAiNonVerified || isAiChecking || showQuickVerifyChip || item.isVerifiedChannel || item.isOfficialChannel || item.possibleFakeMismatch || isCommunityFlagged || communityReports > 0 || isReportedFake) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when {
                            isAiChecking -> {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "AI Checking…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            isAiVerifiedReal -> {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0x2816A34A)
                                ) {
                                    Text(
                                        text = "✓ Verified • Real",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF4ADE80),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            isAiNonVerified -> {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0x28DC2626)
                                ) {
                                    Text(
                                        text = "⚠ Non-Verified",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFF87171),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (verificationState?.channelReputation?.status == com.example.model.ChannelTrustStatus.FAKE_UPLOADER_CHANNEL) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x33991B1B)
                                    ) {
                                        Text(
                                            text = "🚫 Fake Channel",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFCA5A5),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (verificationState?.heroMismatchDetected == true || verificationState?.thumbnailVsVideoMismatch == true) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x2AD97706)
                                    ) {
                                        Text(
                                            text = "⚠ Hero Mismatch",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFBBF24),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (verificationState?.isNonMovieBlogOrVlog == true) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x2AD97706)
                                    ) {
                                        Text(
                                            text = "⚠ Vlog/Blog",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFBBF24),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            else -> {
                                if (item.isVerifiedChannel) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x2222C55E)
                                    ) {
                                        Text(
                                            text = "✓ Verified",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF4ADE80),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (item.isOfficialChannel) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x2238BDF8)
                                    ) {
                                        Text(
                                            text = "Official",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF38BDF8),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (item.possibleFakeMismatch) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0x22DC2626)
                                    ) {
                                        Text(
                                            text = "⚠ Non-Verified",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF87171),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (showQuickVerifyChip) {
                                    Surface(
                                        onClick = onVerifyMovie,
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.testTag("verify_card_btn_${item.id}")
                                    ) {
                                        Text(
                                            text = "AI Verify",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isFromCloudCache) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0x220EA5E9)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Cloud,
                                        contentDescription = stringResource(R.string.cd_cloud_cache_badge),
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "Cloud",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF38BDF8)
                                    )
                                }
                            }
                        }

                        if (isCommunityFlagged || communityReports > 0) {
                            val reportBadgeText = if (isCommunityFlagged) {
                                "🚩 Community Flagged (${communityReports.coerceAtLeast(1)})"
                            } else {
                                "🚩 $communityReports Report${if (communityReports == 1) "" else "s"}"
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0x28EA580C)
                            ) {
                                Text(
                                    text = reportBadgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFB923C),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (showReportChip) {
                            Surface(
                                onClick = onReportFake,
                                shape = RoundedCornerShape(999.dp),
                                color = if (isReportedFake) Color(0x28DC2626) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                modifier = Modifier.testTag("report_fake_card_btn_${item.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = stringResource(R.string.cd_report_fake_icon),
                                        tint = if (isReportedFake) Color(0xFFF87171) else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isReportedFake) R.string.report_fake_reported else R.string.report_fake_action
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReportedFake) Color(0xFFF87171) else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
                if (verificationState != null &&
                    verificationState.verdict != MovieVerifyVerdict.UNKNOWN &&
                    verificationState.detectedRealTitle.isNotBlank()
                ) {
                    Text(
                        text = if (isAiNonVerified) {
                            "AI Real Name: ${verificationState.detectedRealTitle}"
                        } else {
                            "Verified Name: ${verificationState.detectedRealTitle}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isAiNonVerified) Color(0xFFFBBF24) else Color(0xFF4ADE80),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (verificationState != null &&
                    verificationState.verdict != MovieVerifyVerdict.UNKNOWN &&
                    (verificationState.comments.isNotEmpty() ||
                        verificationState.realCommentCount > 0 ||
                        verificationState.fakeCommentCount > 0)
                ) {
                    Spacer(Modifier.height(4.dp))
                    AudienceSentimentRadarCard(verificationState = verificationState)
                }
            }

            // YouTube 3-dot menu housing all TRICK A4IF advanced actions (MP3, Downloads, Queue, Playlist, Priority)
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("video_menu_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More video options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                VideoActionDropdownMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    item = item,
                    features = features,
                    isPriorityChannel = isPriorityChannel,
                    isSubscribedChannel = isSubscribedChannel,
                    isReportedFake = isReportedFake,
                    onPlayMp4 = onPlay,
                    onPlayMp3 = onPlayMp3,
                    onDownloadMp4 = onDownloadMp4,
                    onDownloadMp3 = onDownloadMp3,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = onAddToPlaylist,
                    onTogglePriority = onTogglePriority,
                    onToggleSubscribe = onToggleSubscribe,
                    onAskAi = onAskAi,
                    onReportFake = onReportFake
                )
            }
        }
    }
}

@Composable
private fun VideoActionDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    item: MediaItem,
    features: AppFeatureFlags,
    isPriorityChannel: Boolean,
    isSubscribedChannel: Boolean = false,
    isReportedFake: Boolean = false,
    onPlayMp4: () -> Unit,
    onPlayMp3: () -> Unit,
    onDownloadMp4: () -> Unit,
    onDownloadMp3: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onTogglePriority: () -> Unit,
    onToggleSubscribe: () -> Unit = {},
    onAskAi: () -> Unit = {},
    onReportFake: () -> Unit = {}
) {
    val context = LocalContext.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        if (features.mp4Mode) {
            DropdownMenuItem(
                text = { Text("Play Video (MP4)") },
                leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onPlayMp4()
                }
            )
        }
        if (features.mp3Mode) {
            DropdownMenuItem(
                text = { Text("Background Audio (MP3)") },
                leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onPlayMp3()
                }
            )
        }
        if (features.aiAssistant) {
            DropdownMenuItem(
                text = { Text("Ask AI About This Video") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                onClick = {
                    onDismiss()
                    onAskAi()
                }
            )
        }
        if (features.downloads) {
            DropdownMenuItem(
                text = { Text("Download Video (MP4)") },
                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onDownloadMp4()
                }
            )
            DropdownMenuItem(
                text = { Text("Download Audio (MP3)") },
                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onDownloadMp3()
                }
            )
        }
        if (features.queue) {
            DropdownMenuItem(
                text = { Text("Add to Up Next Queue") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onAddToQueue()
                }
            )
        }
        if (features.playlists) {
            DropdownMenuItem(
                text = { Text("Save to Playlist") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                }
            )
        }
        DropdownMenuItem(
            text = { Text("Share Video Link") },
            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
            onClick = {
                onDismiss()
                val shareUrl = "https://www.youtube.com/watch?v=${item.id}"
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, item.title)
                    putExtra(Intent.EXTRA_TEXT, "${item.title}\n$shareUrl")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(sendIntent, "Share Video Link"))
                }
            }
        )
        DropdownMenuItem(
            text = { Text(if (isSubscribedChannel) "Subscribed ✓ (Unsubscribe)" else "Subscribe to Channel") },
            leadingIcon = {
                Icon(
                    imageVector = if (isSubscribedChannel) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = if (isSubscribedChannel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            },
            onClick = {
                onDismiss()
                onToggleSubscribe()
            }
        )
        DropdownMenuItem(
            text = { Text(if (isPriorityChannel) "Unpin Priority Channel" else "Pin Channel to Priority ★") },
            leadingIcon = {
                Icon(
                    imageVector = if (isPriorityChannel) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = null
                )
            },
            onClick = {
                onDismiss()
                onTogglePriority()
            }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = {
                Text(
                    text = if (isReportedFake) {
                        stringResource(R.string.report_fake_reported)
                    } else {
                        stringResource(R.string.report_fake_menu_item)
                    },
                    color = Color(0xFFEF4444),
                    fontWeight = FontWeight.SemiBold
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = stringResource(R.string.cd_report_fake_icon),
                    tint = Color(0xFFEF4444)
                )
            },
            onClick = {
                onDismiss()
                onReportFake()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlistedVideoDirectCard(
    item: MediaItem,
    canPlayMp4: Boolean,
    canPlayMp3: Boolean,
    canDownload: Boolean,
    onPlayMp4: () -> Unit,
    onPlayMp3: () -> Unit,
    onSaveGalleryMp4: () -> Unit,
    onSaveGalleryMp3: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.2.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("unlisted_video_direct_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = item.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg" },
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "UNLISTED / DIRECT VIDEO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(item.channel, item.durationText.takeIf { it.isNotBlank() && it != "0:00" })
                            .filterNotNull()
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (canPlayMp4) {
                    Button(
                        onClick = onPlayMp4,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unlisted_play_mp4_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play MP4",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Play MP4", maxLines = 1)
                    }
                }
                if (canPlayMp3) {
                    OutlinedButton(
                        onClick = onPlayMp3,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unlisted_play_mp3_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "Play MP3",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Play MP3", maxLines = 1)
                    }
                }
                if (canDownload) {
                    OutlinedButton(
                        onClick = onSaveGalleryMp4,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unlisted_gallery_mp4_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Save MP4 to Gallery",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery MP4", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSaveGalleryMp3,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unlisted_gallery_mp3_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "Save MP3 Audio",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery MP3", maxLines = 1)
                    }
                }
            }
        }
    }
}

