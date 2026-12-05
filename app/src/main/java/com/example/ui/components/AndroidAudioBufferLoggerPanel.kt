package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.service.AndroidAudioBufferLogger
import com.example.service.AudioBufferDiagnosticSnapshot
import java.util.Locale

/**
 * Interactive Jetpack Compose diagnostic component for [AndroidAudioBufferLogger].
 * Displays live 500KB preload buffer hit rates, RAM read hit ratios, P95 latencies,
 * and MP3 stream chunk Content-Type / MIME mismatch logs with JSON export for performance tuning.
 */
@Composable
fun AndroidAudioBufferLoggerPanel(
    modifier: Modifier = Modifier,
    snapshotOverride: AudioBufferDiagnosticSnapshot? = null
) {
    val liveSnapshot by AndroidAudioBufferLogger.snapshot.collectAsStateWithLifecycle()
    val snap = snapshotOverride ?: liveSnapshot
    var expanded by remember { mutableStateOf(false) }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val tuningHints = remember(snap) { AndroidAudioBufferLogger.computeTuningRecommendations(snap) }
    val shareTitle = stringResource(R.string.audio_buffer_share_title)
    val copiedNotice = stringResource(R.string.audio_buffer_notice_copied)
    val savedOnlyNotice = stringResource(R.string.audio_buffer_notice_saved_only)
    val resetNotice = stringResource(R.string.audio_buffer_notice_reset)

    LaunchedEffect(context) {
        AndroidAudioBufferLogger.attachContext(context)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("audio_buffer_logger_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("audio_buffer_logger_toggle_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = stringResource(R.string.cd_audio_buffer_diagnostics),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.audio_buffer_logger_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.audio_buffer_logger_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val ratioText = String.format(Locale.US, "%.0f%%", snap.ramHitRatioPercent)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "$ratioText RAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(R.string.cd_toggle_audio_buffer_details),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Compact 2x2 live metrics grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val preloadHitStr = String.format(Locale.US, "%.0f%%", snap.preloadHitRatePercent)
                BufferMetricTile(
                    label = stringResource(R.string.audio_metric_ram_hits),
                    value = "${snap.ramBufferHits} ($preloadHitStr)",
                    detail = "${formatCompactBytes(snap.ramBufferBytesServed)} • ${snap.preloadSuccesses}/${snap.preloadAttempts} preloads",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                BufferMetricTile(
                    label = stringResource(R.string.audio_metric_preload_latency),
                    value = "${snap.averagePreloadLatencyMs}ms",
                    detail = "p95 ${snap.p95PreloadLatencyMs}ms • max ${snap.maxPreloadLatencyMs}ms",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chunkRateStr = String.format(Locale.US, "%.0f%%", snap.mp3ChunkSuccessRatePercent)
                BufferMetricTile(
                    label = stringResource(R.string.audio_metric_mp3_chunks),
                    value = "${snap.mp3ChunkSuccessCount} ok ($chunkRateStr)",
                    detail = "${snap.mp3ChunkFailureCount} fail • ${snap.rangeWindowNetworkFetches} win",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                BufferMetricTile(
                    label = stringResource(R.string.audio_metric_mime_fixes),
                    value = "${snap.mp3MimeMismatchCount}",
                    detail = "${snap.preloadRejections} fast-skip",
                    accent = if (snap.preloadRejections > 0L) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (
                        snap.recentPreloadEvents.isEmpty() &&
                        snap.recentMp3ChunkHeaders.isEmpty() &&
                        snap.recentFormatResolutions.isEmpty()
                    ) {
                        Text(
                            text = stringResource(R.string.audio_buffer_logger_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        if (tuningHints.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.audio_section_tuning_hints),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            tuningHints.forEach { hint ->
                                DiagnosticLineCard(
                                    title = hint,
                                    subtitle = "500KB target • p95 ${snap.p95PreloadLatencyMs}ms • hit ${String.format(Locale.US, "%.0f%%", snap.preloadHitRatePercent)}",
                                    isWarning = hint.contains("failed", ignoreCase = true) || hint.contains("rejected", ignoreCase = true)
                                )
                            }
                        }

                        if (snap.recentPreloadEvents.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.audio_section_preload_events),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            snap.recentPreloadEvents.takeLast(4).reversed().forEach { ev ->
                                DiagnosticLineCard(
                                    title = "${ev.status} • HTTP ${ev.httpCode} • ${ev.elapsedMs}ms",
                                    subtitle = buildString {
                                        if (ev.contentType.isNotBlank()) append("CT: ${ev.contentType}")
                                        if (ev.contentRange.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(ev.contentRange)
                                        }
                                        if (ev.preloadedBytes > 0) {
                                            if (isNotEmpty()) append(" • ")
                                            append("${formatCompactBytes(ev.preloadedBytes.toLong())} (${ev.sniffedContainer})")
                                        }
                                        if (ev.reason.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(ev.reason)
                                        }
                                    }.ifBlank { ev.host },
                                    isWarning = ev.status != "READY"
                                )
                            }
                        }

                        if (snap.recentMp3ChunkHeaders.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.audio_section_chunk_headers),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            snap.recentMp3ChunkHeaders.takeLast(5).reversed().forEach { ch ->
                                DiagnosticLineCard(
                                    title = "[${ch.source}] Slice #${ch.sliceIndex} (${ch.rangeHeader}) • HTTP ${ch.httpCode}",
                                    subtitle = buildString {
                                        append("CT: ${ch.rawContentType.ifBlank { "(none)" }}")
                                        if (ch.candidateMime.isNotBlank()) append(" | Cand: ${ch.candidateMime}")
                                        if (ch.contentRange.isNotBlank()) append(" | ${ch.contentRange}")
                                        if (ch.reason.isNotBlank()) append(" | ${ch.reason}")
                                    },
                                    isWarning = !ch.accepted
                                )
                            }
                        }

                        if (snap.recentFormatResolutions.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.audio_section_format_resolutions),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            snap.recentFormatResolutions.takeLast(3).reversed().forEach { res ->
                                val ftypLabel = if (res.ftypMajorBrand.isNotBlank()) {
                                    "ftyp=${res.ftypMajorBrand}(${res.ftypCompatibleBrands.joinToString(",")})"
                                } else {
                                    "container=${res.sniffedContainer}"
                                }
                                DiagnosticLineCard(
                                    title = "${res.resolvedMime} (.${res.resolvedExtension})" +
                                        if (res.mismatchCorrected) " • MIME Corrected" else "",
                                    subtitle = "$ftypLabel • resp=${res.responseContentType.ifBlank { "(none)" }}",
                                    isWarning = false
                                )
                            }
                        }
                    }

                    actionNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(
                                    AnnotatedString(AndroidAudioBufferLogger.exportJsonReport())
                                )
                                actionNotice = copiedNotice
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("audio_buffer_logger_copy_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.audio_buffer_copy_json),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val saved = AndroidAudioBufferLogger.writeDiagnosticLogFile(context)
                                    val shareIntent = Intent.createChooser(
                                        AndroidAudioBufferLogger.createShareDiagnosticsIntent(),
                                        shareTitle
                                    ).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(shareIntent)
                                    actionNotice = context.getString(R.string.audio_buffer_notice_exported, saved.name)
                                }.onFailure {
                                    actionNotice = savedOnlyNotice
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("audio_buffer_logger_export_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.audio_buffer_export_logs),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                AndroidAudioBufferLogger.reset()
                                actionNotice = resetNotice
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("audio_buffer_logger_reset_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.audio_buffer_reset),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BufferMetricTile(
    label: String,
    value: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DiagnosticLineCard(
    title: String,
    subtitle: String,
    isWarning: Boolean
) {
    val bg = if (isWarning) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatCompactBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}
