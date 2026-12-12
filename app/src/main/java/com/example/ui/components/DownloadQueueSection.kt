package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaApiClient
import com.example.model.DownloadQueueTask
import com.example.model.DownloadTaskStatus
import com.example.model.MediaItem

/**
 * Slim top-level active download bar shown across Explore/Queue/AI tabs when a download is
 * actively running, paused, or queued so users can Pause, Resume, or Cancel with one tap.
 */
@Composable
fun ActiveDownloadMiniBar(
    queue: List<DownloadQueueTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onOpenQueueTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeList = queue.filter {
        it.status == DownloadTaskStatus.DOWNLOADING ||
            it.status == DownloadTaskStatus.PAUSED ||
            it.status == DownloadTaskStatus.QUEUED
    }
    AnimatedVisibility(visible = activeList.isNotEmpty(), modifier = modifier) {
        val primary = activeList.firstOrNull { it.status == DownloadTaskStatus.DOWNLOADING }
            ?: activeList.firstOrNull { it.status == DownloadTaskStatus.PAUSED }
            ?: activeList.firstOrNull()
            ?: return@AnimatedVisibility

        val isPaused = primary.status == DownloadTaskStatus.PAUSED
        val isDownloading = primary.status == DownloadTaskStatus.DOWNLOADING
        val extraCount = (activeList.size - 1).coerceAtLeast(0)

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenQueueTab)
                .testTag("active_download_mini_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Filled.Pause else Icons.Filled.Download,
                        contentDescription = null,
                        tint = if (isPaused) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val suffix = if (extraCount > 0) " (+$extraCount)" else ""
                        Text(
                            text = "${primary.format.uppercase()} • ${primary.item.title}$suffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val bytesText = buildBytesSubtitle(primary)
                        Text(
                            text = bytesText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isDownloading) {
                        IconButton(
                            onClick = { onPause(primary.taskId) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_download_pause_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.cd_download_pause),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (isPaused) {
                        IconButton(
                            onClick = { onResume(primary.taskId) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_download_resume_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.cd_download_resume),
                                tint = Color(0xFF22C55E)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onCancel(primary.taskId) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_download_cancel_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_download_cancel),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (primary.totalBytes > 0L || primary.progressPercent > 0) {
                    LinearProgressIndicator(
                        progress = { (primary.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = if (isPaused) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                } else if (isDownloading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}

/**
 * Full Download Queue panel shown at the top of OfflineLibraryPane with real Pause / Resume /
 * Retry / Cancel controls and byte-level progress indicators.
 */
@Composable
fun DownloadQueuePanel(
    queue: List<DownloadQueueTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onPlayCompleted: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (queue.isEmpty()) return

    val hasDone = queue.any {
        it.status == DownloadTaskStatus.COMPLETED || it.status == DownloadTaskStatus.FAILED
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                RoundedCornerShape(16.dp)
            )
            .testTag("download_queue_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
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
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.download_queue_title)} (${queue.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (hasDone) {
                    TextButton(
                        onClick = onClearCompleted,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("download_clear_done_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.download_queue_clear_done),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            queue.forEach { task ->
                DownloadQueueTaskCard(
                    task = task,
                    onPause = { onPause(task.taskId) },
                    onResume = { onResume(task.taskId) },
                    onRetry = { onRetry(task.taskId) },
                    onCancel = { onCancel(task.taskId) },
                    onPlayCompleted = {
                        task.completedMedia?.let(onPlayCompleted)
                    }
                )
            }
        }
    }
}

@Composable
private fun DownloadQueueTaskCard(
    task: DownloadQueueTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onPlayCompleted: () -> Unit
) {
    val statusColor = when (task.status) {
        DownloadTaskStatus.DOWNLOADING -> MaterialTheme.colorScheme.primary
        DownloadTaskStatus.PAUSED -> Color(0xFFF59E0B)
        DownloadTaskStatus.QUEUED -> MaterialTheme.colorScheme.secondary
        DownloadTaskStatus.COMPLETED -> Color(0xFF22C55E)
        DownloadTaskStatus.FAILED -> MaterialTheme.colorScheme.error
        DownloadTaskStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusText = when (task.status) {
        DownloadTaskStatus.DOWNLOADING -> "Downloading ${task.progressPercent}%"
        DownloadTaskStatus.PAUSED -> "Paused • ${task.progressPercent}%"
        DownloadTaskStatus.QUEUED -> "Queued"
        DownloadTaskStatus.COMPLETED -> "Completed ✓"
        DownloadTaskStatus.FAILED -> "Failed"
        DownloadTaskStatus.CANCELLED -> "Cancelled"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, statusColor.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            .testTag("download_task_card_${task.taskId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.item.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = task.item.thumbnailUrl,
                            contentDescription = task.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = task.item.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = statusColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${task.format.uppercase()} • ${task.qualityLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = buildBytesSubtitle(task),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    when (task.status) {
                        DownloadTaskStatus.DOWNLOADING -> {
                            IconButton(
                                onClick = onPause,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("download_pause_btn_${task.taskId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.cd_download_pause),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        DownloadTaskStatus.PAUSED -> {
                            IconButton(
                                onClick = onResume,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("download_resume_btn_${task.taskId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_download_resume),
                                    tint = Color(0xFF22C55E)
                                )
                            }
                        }
                        DownloadTaskStatus.FAILED -> {
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("download_retry_btn_${task.taskId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_download_retry),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        DownloadTaskStatus.COMPLETED -> {
                            if (task.completedMedia != null) {
                                IconButton(
                                    onClick = onPlayCompleted,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("download_play_btn_${task.taskId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_play),
                                        tint = Color(0xFF22C55E)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        DownloadTaskStatus.QUEUED -> {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(18.dp)
                            )
                        }
                        DownloadTaskStatus.CANCELLED -> {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("download_cancel_btn_${task.taskId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_download_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (task.status == DownloadTaskStatus.DOWNLOADING || task.status == DownloadTaskStatus.PAUSED) {
                if (task.totalBytes > 0L || task.progressPercent > 0) {
                    LinearProgressIndicator(
                        progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                } else if (task.status == DownloadTaskStatus.DOWNLOADING) {
                    LinearProgressIndicator(
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}

private fun buildBytesSubtitle(task: DownloadQueueTask): String {
    if (task.downloadedBytes > 0L && task.totalBytes > 0L) {
        val pct = task.progressPercent.coerceIn(0, 100)
        val suffix = if (task.status == DownloadTaskStatus.PAUSED) " • Paused (Resumable)" else ""
        return "${MediaApiClient.formatSize(task.downloadedBytes)} / ${MediaApiClient.formatSize(task.totalBytes)} ($pct%)$suffix"
    }
    if (task.downloadedBytes > 0L) {
        val suffix = if (task.status == DownloadTaskStatus.PAUSED) " • Paused (Resumable)" else ""
        return "${MediaApiClient.formatSize(task.downloadedBytes)} downloaded$suffix"
    }
    return task.statusMessage.ifBlank { task.item.channel }
}
