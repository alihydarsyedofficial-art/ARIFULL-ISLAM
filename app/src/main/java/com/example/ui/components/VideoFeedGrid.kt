package com.example.ui.components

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
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
    if (item.isShort) return true
    if (item.durationText.equals("SHORTS", ignoreCase = true)) return true
    if (item.durationSec in 1L..60L) return true
    val t = item.title.lowercase()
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

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce > 0) {
            runCatching { gridState.animateScrollToItem(0) }
        }
    }

    LaunchedEffect(gridState, currentMedia?.id) {
        if (currentMedia == null) {
            onScrollAwayFromPlayerChanged(false)
            return@LaunchedEffect
        }
        snapshotFlow {
            gridState.firstVisibleItemIndex >= 1 || gridState.firstVisibleItemScrollOffset > 180
        }
            .distinctUntilChanged()
            .collect { scrolledAway ->
                onScrollAwayFromPlayerChanged(scrolledAway)
            }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Reserve measured height when expanded PlayerStage is pinned above feed by MainActivity
        if (topContentSpacerDp > 0.dp) {
            Spacer(modifier = Modifier.height(topContentSpacerDp))
        }

        // Authentic YouTube Category Chip Bar pinned cleanly at top
        if (features.zones) {
            YouTubeCategoryChipBar(
                activeZoneId = activeZoneId,
                isSearchActive = isSearchActive,
                isLoading = isLoading,
                onSelectZone = onSelectZone,
                onRefreshFeed = onRefreshFeed
            )
        }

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

        // Dedicated New Movies & Natok info strip explaining auto-shifted latest uploads + AI verification
        if (!isSearchActive && activeZoneId == "new_movies") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("new_movies_auto_shift_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Latest Movies & Natok • Auto-shifted newest uploads with AI Real/Fake Title Check & Viewer Comments",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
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
                isShortsOnlyMode -> GridCells.Adaptive(minSize = 158.dp)
                isWideGrid -> GridCells.Adaptive(minSize = 276.dp)
                else -> GridCells.Fixed(1)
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
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("explore_video_grid")
            ) {
                // Compact search/topic status strip only when actively searching or topic-locked
                if ((isSearchActive && searchQuery.isNotBlank()) || customTopicLock.isNotBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search_context_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val label = if (isSearchActive && searchQuery.isNotBlank()) {
                                "Results for \"$searchQuery\""
                            } else {
                                "Topic Lock: $customTopicLock"
                            }
                            Text(
                                text = label,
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

                if (isLoading && distinctFeed.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Loading fresh YouTube feed…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                    val firstBatch = if (shortItems.isNotEmpty()) regularItems.take(2) else regularItems
                    val middleBatch = if (shortItems.isNotEmpty()) regularItems.drop(2).take(8) else emptyList()
                    val tailBatch = if (shortItems.isNotEmpty()) regularItems.drop(10) else emptyList()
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
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "new_movies" || ZoneCatalog.isLatestMovieOrNatok(item),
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
                            onAskAi = { onAskAiAboutVideo(item) }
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
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "new_movies" || ZoneCatalog.isLatestMovieOrNatok(item),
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
                            onAskAi = { onAskAiAboutVideo(item) }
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
                            verificationState = cardVerifications[item.id],
                            showQuickVerifyChip = activeZoneId == "new_movies" || ZoneCatalog.isLatestMovieOrNatok(item),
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
                            onAskAi = { onAskAiAboutVideo(item) }
                        )
                    }
                }

                if (distinctFeed.isNotEmpty() && (isLoadingMore || hasMore)) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "infinite_feed_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMore) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Loading more YouTube videos…",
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
    onAskAi: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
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
            // Circular YouTube Channel Avatar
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

            Spacer(Modifier.width(12.dp))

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
                    overflow = TextOverflow.Ellipsis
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
                        imageVector = Icons.Filled.AutoAwesome,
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
