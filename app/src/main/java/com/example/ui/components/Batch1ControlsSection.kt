package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DubbedCue
import com.example.util.Batch1AspectMode
import com.example.util.Batch1PlayerSettings
import com.example.util.Batch1PlayerStore
import com.example.util.TimestampBookmark
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch1ControlsSection(
    settings: Batch1PlayerSettings,
    isDirectVideoStream: Boolean,
    isVideoMode: Boolean,
    currentPlaybackSec: Int,
    repeatCompletedCount: Int,
    bookmarks: List<TimestampBookmark>,
    captionCues: List<DubbedCue>,
    snapshotFeedback: String?,
    isCapturingSnapshot: Boolean,
    onUpdateSettings: (Batch1PlayerSettings) -> Unit,
    onEnableTouchLock: () -> Unit,
    onStepSeekMs: (Long) -> Unit,
    onCaptureSnapshot: () -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onJumpToSec: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var dialogueQuery by remember { mutableStateOf("") }

    val dialogueMatches = remember(captionCues, dialogueQuery) {
        Batch1PlayerStore.filterCuesByQuery(captionCues, dialogueQuery)
    }

    val colorTunerSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("b1_controls_section")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("b1_controls_toggle_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Player Controls",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse player controls" else "Expand player controls",
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // #1 Touch Lock & #6 Snapshot & #8 Auto-Skip Silence & #12 Autoplay Countdown
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isVideoMode) {
                            FilterChip(
                                selected = false,
                                onClick = onEnableTouchLock,
                                label = { Text("Touch Lock") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_touch_lock_btn")
                            )
                            FilterChip(
                                selected = false,
                                enabled = !isCapturingSnapshot,
                                onClick = onCaptureSnapshot,
                                label = { Text(if (isCapturingSnapshot) "Saving…" else "Save Frame") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_snapshot_btn")
                            )
                        }
                        FilterChip(
                            selected = settings.autoSkipSilence,
                            onClick = {
                                onUpdateSettings(settings.copy(autoSkipSilence = !settings.autoSkipSilence))
                            },
                            label = {
                                Text(if (settings.autoSkipSilence) "Skip Silence ON" else "Skip Silence")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b1_skip_silence_btn")
                        )
                        FilterChip(
                            selected = settings.autoplayCountdownEnabled,
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(autoplayCountdownEnabled = !settings.autoplayCountdownEnabled)
                                )
                            },
                            label = {
                                Text(if (settings.autoplayCountdownEnabled) "5s Autoplay ON" else "5s Autoplay")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b1_autoplay_countdown_btn")
                        )
                    }

                    if (!isDirectVideoStream && isVideoMode) {
                        Text(
                            text = "Note: Save Frame & Skip Silence require direct media stream (unavailable on YouTube WebView embed).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!snapshotFeedback.isNullOrBlank()) {
                        Text(
                            text = snapshotFeedback,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("b1_snapshot_feedback")
                        )
                    }

                    // #3 Double-Tap Seek Duration
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Double-Tap Seek (${settings.doubleTapSeekSec}s)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Batch1PlayerStore.DOUBLE_TAP_OPTIONS.forEach { sec ->
                                FilterChip(
                                    selected = settings.doubleTapSeekSec == sec,
                                    onClick = { onUpdateSettings(settings.copy(doubleTapSeekSec = sec)) },
                                    label = { Text("${sec}s") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b1_dt_seek_${sec}")
                                )
                            }
                        }
                    }

                    // #4 Aspect Ratio Switch
                    if (isVideoMode) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Aspect Ratio",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Batch1AspectMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.aspectMode == mode,
                                        onClick = { onUpdateSettings(settings.copy(aspectMode = mode)) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("b1_aspect_${mode.id}")
                                    )
                                }
                            }
                        }
                    }

                    // #5 Custom Repeat Count
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val repLabel = if (settings.repeatTargetCount == 0) {
                            "Repeat Count (∞)"
                        } else if (settings.repeatTargetCount > 1) {
                            "Repeat Count ($repeatCompletedCount/${settings.repeatTargetCount})"
                        } else {
                            "Repeat Count (1x)"
                        }
                        Text(
                            text = repLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Batch1PlayerStore.REPEAT_OPTIONS.forEach { count ->
                                val tagVal = if (count == 0) "inf" else "${count}"
                                FilterChip(
                                    selected = settings.repeatTargetCount == count,
                                    onClick = { onUpdateSettings(settings.copy(repeatTargetCount = count)) },
                                    label = { Text(Batch1PlayerStore.formatRepeatLabel(count)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b1_repeat_$tagVal")
                                )
                            }
                        }
                    }

                    // #11 Precise Step Seek (±1s / ±1 frame)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Precise Step Seek",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { onStepSeekMs(-1000L) },
                                label = { Text("-1s") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_step_back_1s")
                            )
                            FilterChip(
                                selected = false,
                                onClick = { onStepSeekMs(-34L) },
                                label = { Text("-1f") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_step_back_frame")
                            )
                            FilterChip(
                                selected = false,
                                onClick = { onStepSeekMs(34L) },
                                label = { Text("+1f") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_step_fwd_frame")
                            )
                            FilterChip(
                                selected = false,
                                onClick = { onStepSeekMs(1000L) },
                                label = { Text("+1s") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_step_fwd_1s")
                            )
                        }
                    }

                    // #9 Video Color & Clarity Tuner (Android 12+ RenderEffect)
                    if (isVideoMode) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Color & Clarity Tuner",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                videoBrightness = 1f,
                                                videoContrast = 1f,
                                                videoSaturation = 1f
                                            )
                                        )
                                    },
                                    enabled = colorTunerSupported && settings.hasColorAdjustments,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b1_color_reset_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                            if (!colorTunerSupported) {
                                Text(
                                    text = "Color & clarity tuning requires Android 12+ (RenderEffect).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                if (!isDirectVideoStream) {
                                    Text(
                                        text = "Applies on direct streams (Media3 / Native TextureView).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Brightness ${String.format(Locale.US, "%.0f%%", settings.videoBrightness * 100f)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Slider(
                                    value = settings.videoBrightness,
                                    onValueChange = {
                                        onUpdateSettings(settings.copy(videoBrightness = it.coerceIn(0.5f, 1.8f)))
                                    },
                                    valueRange = 0.5f..1.8f,
                                    modifier = Modifier.testTag("b1_color_brightness_slider")
                                )
                                Text(
                                    text = "Contrast ${String.format(Locale.US, "%.0f%%", settings.videoContrast * 100f)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Slider(
                                    value = settings.videoContrast,
                                    onValueChange = {
                                        onUpdateSettings(settings.copy(videoContrast = it.coerceIn(0.5f, 1.8f)))
                                    },
                                    valueRange = 0.5f..1.8f,
                                    modifier = Modifier.testTag("b1_color_contrast_slider")
                                )
                                Text(
                                    text = "Saturation ${String.format(Locale.US, "%.0f%%", settings.videoSaturation * 100f)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Slider(
                                    value = settings.videoSaturation,
                                    onValueChange = {
                                        onUpdateSettings(settings.copy(videoSaturation = it.coerceIn(0f, 2f)))
                                    },
                                    valueRange = 0f..2f,
                                    modifier = Modifier.testTag("b1_color_saturation_slider")
                                )
                            }
                        }
                    }

                    // #7 Timestamp Bookmarks & Notes
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Timestamp Bookmarks (${Batch1PlayerStore.formatTimestamp(currentPlaybackSec)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it.take(180) },
                                placeholder = { Text("Note for this moment") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("b1_bookmark_note_input")
                            )
                            Button(
                                onClick = {
                                    onAddBookmark(noteDraft)
                                    noteDraft = ""
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b1_bookmark_add_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdd,
                                    contentDescription = "Save bookmark",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (bookmarks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                bookmarks.forEach { bm ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                                            .heightIn(min = 48.dp)
                                            .clickable { onJumpToSec(bm.timeSec) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("b1_bookmark_item_${bm.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = Batch1PlayerStore.formatTimestamp(bm.timeSec),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (bm.note.isNotBlank()) {
                                                Text(
                                                    text = bm.note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeleteBookmark(bm.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("b1_bookmark_delete_${bm.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = "Delete bookmark",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // #10 In-Video Dialogue / Caption Search
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Dialogue / Caption Search",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (captionCues.isEmpty()) {
                            Text(
                                text = "Load captions / Auto-Dub subtitles to search spoken dialogue.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            OutlinedTextField(
                                value = dialogueQuery,
                                onValueChange = { dialogueQuery = it },
                                placeholder = { Text("Search spoken words") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("b1_dialogue_search_input")
                            )
                            if (dialogueQuery.isNotBlank() && dialogueMatches.isEmpty()) {
                                Text(
                                    text = "No matching caption lines found.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (dialogueMatches.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    dialogueMatches.take(12).forEachIndexed { idx, match ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                                                .heightIn(min = 48.dp)
                                                .clickable { onJumpToSec(match.startSec) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("b1_dialogue_match_$idx")
                                        ) {
                                            Text(
                                                text = Batch1PlayerStore.formatTimestamp(match.startSec),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = match.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
