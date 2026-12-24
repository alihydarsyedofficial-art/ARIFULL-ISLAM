package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaApiClient
import com.example.data.OfflineMediaEntity
import com.example.data.PlaylistWithItems
import com.example.data.WatchHistoryEntity
import com.example.model.DownloadQueueTask
import com.example.model.MediaItem
import com.example.util.Batch4Manager
import com.example.util.Batch4Settings
import com.example.util.OfflineFolder

private enum class OfflineFilter(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    AUDIO("Audio")
}

@Composable
fun UpNextQueuePane(
    queue: List<MediaItem>,
    watchHistory: List<WatchHistoryEntity>,
    onPlayNow: (MediaItem, Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onReplayHistory: (MediaItem) -> Unit,
    onAddHistoryToQueue: (MediaItem) -> Unit,
    onAddHistoryToPlaylist: (MediaItem) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    loadingMediaId: String? = null,
    streamStateFeedback: String = "",
    prebufferedVideoIds: Set<String> = emptySet(),
    topToolsHeader: (@Composable () -> Unit)? = null,
    hideDefaultQueueRows: Boolean = false,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        item(key = "queue_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Up Next Queue (${queue.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (queue.isNotEmpty()) {
                    TextButton(
                        onClick = onClearQueue,
                        modifier = Modifier.testTag("clear_queue_btn")
                    ) {
                        Text("Clear All")
                    }
                }
            }
        }

        if (topToolsHeader != null) {
            item(key = "batch9_queue_tools") {
                topToolsHeader()
            }
        }

        if (queue.isEmpty()) {
            item(key = "queue_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                ) {
                    Text(
                        text = "Your Up Next queue is empty. Tap + on any video in Explore or Play a Playlist sequentially.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (!hideDefaultQueueRows) {
            itemsIndexed(queue, key = { idx, item -> "q_${item.id}_$idx" }) { index, item ->
                val isItemLoading = loadingMediaId == item.id
                val isItemPrebuffered = item.id in prebufferedVideoIds
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .clickable { onPlayNow(item, index) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isItemLoading) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .testTag("queue_item_loading_${item.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_loading_video_stream),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            @Suppress("UNUSED_EXPRESSION")
                            streamStateFeedback
                            Text(
                                text = "${item.channel}${if (item.durationText.isNotBlank()) " • ${item.durationText}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onRemoveAt(index) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.cd_delete_item),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recently Watched History Section (Device-Local Room)
        item(key = "history_divider") {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Recently Watched (${watchHistory.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (watchHistory.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_history_btn")
                    ) {
                        Text("Clear History")
                    }
                }
            }
        }

        if (watchHistory.isEmpty()) {
            item(key = "history_empty") {
                Text(
                    text = "Videos you play will appear here locally for quick replay.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(watchHistory, key = { "h_${it.mediaId}" }) { entry ->
                val media = remember(entry) { entry.toMediaItem() }
                val isHistoryLoading = loadingMediaId == entry.mediaId
                val isHistoryPrebuffered = entry.mediaId in prebufferedVideoIds
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .clickable { onReplayHistory(media) }
                        .testTag("history_item_${entry.mediaId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isHistoryLoading) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("history_item_loading_${entry.mediaId}"),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_loading_video_stream),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        } else {
                            Icon(
                                if (isHistoryPrebuffered) Icons.Filled.Bolt else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(
                                    if (isHistoryPrebuffered) R.string.cd_prebuffered_instant else R.string.cd_play
                                ),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.channel}${if (entry.durationText.isNotBlank()) " • ${entry.durationText}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onAddHistoryToQueue(media) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_add_queue),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onAddHistoryToPlaylist(media) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to playlist",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRemoveHistory(entry.mediaId) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.cd_delete_item),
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun OfflineLibraryPane(
    offlineItems: List<OfflineMediaEntity>,
    shuffleEnabled: Boolean,
    onToggleShuffle: () -> Unit,
    onPlayAllOffline: (List<OfflineMediaEntity>) -> Unit,
    onImportLocalClick: () -> Unit,
    onPlayOffline: (OfflineMediaEntity) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDeleteOffline: (OfflineMediaEntity) -> Unit,
    onDeleteMultipleOffline: (List<OfflineMediaEntity>) -> Unit = {},
    onExportOffline: (OfflineMediaEntity) -> Unit = {},
    onExportLibraryBackup: (List<OfflineMediaEntity>) -> Unit = {},
    downloadQueue: List<DownloadQueueTask> = emptyList(),
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onRetryDownload: (String) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    onPlayCompletedDownload: (MediaItem) -> Unit = {},
    batch4Settings: Batch4Settings = Batch4Settings(),
    watchedIds: Set<String> = emptySet(),
    onUpdateBatch4Settings: (Batch4Settings) -> Unit = {},
    topToolsHeader: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(OfflineFilter.ALL) }
    var selectedFolder by remember { mutableStateOf<OfflineFolder?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filteredItems = remember(offlineItems, filter, selectedFolder) {
        val byType = when (filter) {
            OfflineFilter.ALL -> offlineItems
            OfflineFilter.VIDEO -> offlineItems.filter { it.mimeType.startsWith("video/") }
            OfflineFilter.AUDIO -> offlineItems.filter { it.mimeType.startsWith("audio/") }
        }
        val f = selectedFolder
        if (f == null) byType else byType.filter { Batch4Manager.classifyOfflineFolder(it.title, it.channel) == f }
    }

    LaunchedEffect(offlineItems) {
        val validIds = offlineItems.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
        if (offlineItems.isEmpty()) {
            isSelectionMode = false
        }
    }

    val totalLibraryBytes = remember(offlineItems) {
        offlineItems.sumOf { it.sizeBytes }
    }
    val selectedEntities = remember(offlineItems, selectedIds) {
        offlineItems.filter { it.id in selectedIds }
    }
    val selectedBytes = remember(selectedEntities) {
        selectedEntities.sumOf { it.sizeBytes }
    }
    val allVisibleSelected = filteredItems.isNotEmpty() && filteredItems.all { it.id in selectedIds }

    val toggleItemSelection: (String) -> Unit = { id ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Filled.SdStorage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column {
                    Text(
                        text = "Offline Library (${filteredItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (totalLibraryBytes > 0L) {
                        Text(
                            text = "Stored: ${MediaApiClient.formatSize(totalLibraryBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (offlineItems.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            if (isSelectionMode) {
                                isSelectionMode = false
                                selectedIds = emptySet()
                            } else {
                                isSelectionMode = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("offline_toggle_select_mode_btn")
                    ) {
                        Icon(
                            imageVector = if (isSelectionMode) Icons.Filled.Close else Icons.Filled.CheckBox,
                            contentDescription = if (isSelectionMode) "Cancel selection" else "Select multiple files",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isSelectionMode) "Cancel" else "Select",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (shuffleEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .testTag("offline_shuffle_btn")
                ) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (shuffleEnabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = onImportLocalClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("offline_import_btn")
                ) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = stringResource(R.string.cd_import_local),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Import", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        topToolsHeader?.invoke()

        if (downloadQueue.isNotEmpty()) {
            DownloadQueuePanel(
                queue = downloadQueue,
                onPause = onPauseDownload,
                onResume = onResumeDownload,
                onRetry = onRetryDownload,
                onCancel = onCancelDownload,
                onClearCompleted = onClearCompletedDownloads,
                onPlayCompleted = onPlayCompletedDownload
            )
        }

        if (isSelectionMode && offlineItems.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        RoundedCornerShape(14.dp)
                    )
                    .testTag("offline_selection_toolbar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedEntities.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (selectedBytes > 0L) {
                            Text(
                                text = MediaApiClient.formatSize(selectedBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val visibleIds = filteredItems.map { it.id }.toSet()
                                selectedIds = if (allVisibleSelected) {
                                    selectedIds - visibleIds
                                } else {
                                    selectedIds + visibleIds
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("offline_select_all_btn")
                        ) {
                            Text(
                                text = if (allVisibleSelected) "Deselect All" else "Select All",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Button(
                            enabled = selectedEntities.isNotEmpty(),
                            onClick = {
                                val toDelete = selectedEntities
                                onDeleteMultipleOffline(toDelete)
                                selectedIds = emptySet()
                                isSelectionMode = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("offline_delete_selected_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Delete (${selectedEntities.size})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        // #36–#41 Network Quality, Data Meter, Download Limiter, Storage Manager, Offline Folders & Clip Trimmer
        Batch4StorageSection(
            settings = batch4Settings,
            offlineItems = offlineItems,
            watchedIds = watchedIds,
            selectedFolder = selectedFolder,
            onSelectFolder = { selectedFolder = it },
            onUpdateSettings = onUpdateBatch4Settings,
            onDeleteWatchedOffline = onDeleteMultipleOffline
        )

        // All / Video / Audio Filter Chips + Play All (FlowRow wraps cleanly on compact 320-360dp phones)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OfflineFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("offline_filter_${option.name.lowercase()}")
                )
            }
            if (filteredItems.isNotEmpty() && !isSelectionMode) {
                OutlinedButton(
                    onClick = { onExportLibraryBackup(filteredItems) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("offline_export_backup_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Backup", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = { onPlayAllOffline(filteredItems) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("offline_play_all_btn")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(if (shuffleEnabled) "Shuffle All" else "Play All", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (filteredItems.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            ) {
                Text(
                    text = if (offlineItems.isEmpty()) {
                        "No offline MP4 or MP3 files saved yet. Download from Explore/AI Bot or tap Import to pick local device media."
                    } else {
                        "No ${filter.label.lowercase()} files found in your Offline Library."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                items(filteredItems, key = { it.id }) { entity ->
                    val isSelected = entity.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelectionMode && isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (isSelectionMode && isSelected) 1.5.dp else 1.dp,
                                color = if (isSelectionMode && isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        toggleItemSelection(entity.id)
                                    } else {
                                        onPlayOffline(entity)
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) {
                                        isSelectionMode = true
                                    }
                                    toggleItemSelection(entity.id)
                                }
                            )
                            .testTag("offline_item_${entity.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isSelectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { toggleItemSelection(entity.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offline_select_checkbox_${entity.id}")
                                )
                            } else {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entity.channel} • ${MediaApiClient.formatSize(entity.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!isSelectionMode) {
                                IconButton(
                                    onClick = { onExportOffline(entity) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offline_export_item_${entity.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.Download,
                                        contentDescription = "Export offline file to Downloads",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onAddToPlaylist(entity.toMediaItem()) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offline_add_playlist_${entity.id}")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = "Add offline file to playlist",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteOffline(entity) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("offline_delete_item_${entity.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.cd_delete_item),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun AddToPlaylistDialog(
    targetItem: MediaItem,
    playlists: List<PlaylistWithItems>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long, String) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var quickName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = targetItem.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (playlists.isNotEmpty()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(playlists, key = { it.playlist.id }) { pl ->
                            val alreadyAdded = pl.items.any { it.mediaId == targetItem.id }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (alreadyAdded) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectPlaylist(pl.playlist.id, pl.playlist.name) }
                                    .testTag("pick_playlist_${pl.playlist.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (alreadyAdded) "Added • ${pl.items.size}" else "${pl.items.size} items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (alreadyAdded) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = quickName,
                        onValueChange = { quickName = it },
                        placeholder = { Text("Or create new playlist…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_new_playlist_input")
                    )
                    IconButton(
                        onClick = {
                            if (quickName.isNotBlank()) {
                                onCreateAndAdd(quickName)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("dialog_create_playlist_btn")
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "Create and add to playlist",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
