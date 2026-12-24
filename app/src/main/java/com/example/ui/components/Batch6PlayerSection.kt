package com.example.ui.components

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.AbClipBookmark
import com.example.util.Batch6PlayerManager
import com.example.util.Batch6PlayerSettings
import com.example.util.ManualRotationLock
import com.example.util.TrackTrim
import com.example.util.VideoChapter

/**
 * Collapsible obsidian-dark Advanced Controls section inside the Android Three-Dot (⋮) sheet.
 * Covers Batch 6 Features #51–#60 cleanly with >= 48.dp touch targets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch6PlayerSection(
    settings: Batch6PlayerSettings,
    activeSpeed: Float,
    volumePct: Int,
    currentSec: Int,
    durationSec: Int,
    isDirectMediaStream: Boolean,
    trim: TrackTrim,
    chaptersText: String,
    chapters: List<VideoChapter>,
    abLoopA: Int?,
    abLoopB: Int?,
    abClips: List<AbClipBookmark>,
    onUpdateSettings: (Batch6PlayerSettings) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onStepVolume: (Int) -> Unit,
    onUpdateTrim: (TrackTrim) -> Unit,
    onSaveChaptersText: (String) -> Unit,
    onJumpToSec: (Int) -> Unit,
    onSaveAbClip: (String) -> Unit,
    onApplyAbClip: (AbClipBookmark) -> Unit,
    onDeleteAbClip: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var speedDraft by remember { mutableStateOf("") }
    var clipLabelDraft by remember { mutableStateOf("") }
    var showChapterEditor by remember { mutableStateOf(false) }
    var chapterDraft by remember(chaptersText) { mutableStateOf(chaptersText) }

    val canSaveAb = abLoopA != null && abLoopB != null && abLoopB > abLoopA

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("b6_player_section")
    ) {
        HorizontalDivider(color = Color(0xFF22283D))
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(1.dp, Color(0xFF27304A), RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .testTag("b6_player_toggle_btn"),
            color = Color(0xFF141826),
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Advanced Controls",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF1F5F9)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = Color(0xFFCBD5E1)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .background(Color(0xFF0F1320), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF232A40), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // #51 Hold-to-2x, #54 Scrub Preview, #60 Ambient Glow
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.holdTo2xEnabled,
                        onClick = { onUpdateSettings(settings.copy(holdTo2xEnabled = !settings.holdTo2xEnabled)) },
                        label = { Text(if (settings.holdTo2xEnabled) "Hold 2× ON" else "Hold 2× OFF") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b6_hold2x_chip")
                    )
                    FilterChip(
                        selected = settings.storyboardPreviewEnabled,
                        onClick = {
                            onUpdateSettings(settings.copy(storyboardPreviewEnabled = !settings.storyboardPreviewEnabled))
                        },
                        label = {
                            Text(if (settings.storyboardPreviewEnabled) "Scrub Preview ON" else "Scrub Preview OFF")
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b6_storyboard_chip")
                    )
                    FilterChip(
                        selected = settings.ambientGlowEnabled,
                        onClick = { onUpdateSettings(settings.copy(ambientGlowEnabled = !settings.ambientGlowEnabled)) },
                        label = { Text(if (settings.ambientGlowEnabled) "Ambient Glow ON" else "Ambient Glow OFF") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b6_ambient_glow_chip")
                    )
                }

                if (settings.storyboardPreviewEnabled && !isDirectMediaStream) {
                    Text(
                        text = "Scrub preview uses thumbnail fallback on embedded streams.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }

                // #53 Manual Rotation Lock
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.ScreenRotation,
                            contentDescription = null,
                            tint = Color(0xFFCBD5E1),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Rotation Lock",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ManualRotationLock.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.rotationLock == mode,
                                onClick = { onUpdateSettings(settings.copy(rotationLock = mode)) },
                                label = { Text(mode.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                // #52 Custom Speed Steps Editor
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Speed Presets (${"%.2f".format(activeSpeed).trimEnd('0').trimEnd('.')}×)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(customSpeedSteps = Batch6PlayerSettings.DEFAULT_SPEED_STEPS)
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        settings.customSpeedSteps.forEach { spd ->
                            val isActive = kotlin.math.abs(activeSpeed - spd) < 0.02f
                            FilterChip(
                                selected = isActive,
                                onClick = { onSelectSpeed(spd) },
                                label = { Text("${"%.2f".format(spd).trimEnd('0').trimEnd('.')}×") },
                                trailingIcon = if (settings.customSpeedSteps.size > 1) {
                                    {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove speed",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    onUpdateSettings(
                                                        settings.copy(
                                                            customSpeedSteps = settings.customSpeedSteps.filterNot { it == spd }
                                                        )
                                                    )
                                                }
                                        )
                                    }
                                } else null,
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = speedDraft,
                            onValueChange = { speedDraft = it.take(5) },
                            placeholder = { Text("0.25 – 3.0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("b6_speed_input")
                        )
                        OutlinedButton(
                            onClick = {
                                val v = speedDraft.toFloatOrNull() ?: return@OutlinedButton
                                if (v in 0.25f..3.0f) {
                                    onUpdateSettings(settings.copy(customSpeedSteps = settings.customSpeedSteps + v))
                                    onSelectSpeed(v)
                                    speedDraft = ""
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b6_speed_add_btn")
                        ) {
                            Text("Add")
                        }
                    }
                }

                // #57 Fine Volume Step Control
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Fine Volume ($volumePct%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Batch6PlayerManager.VOLUME_STEPS.forEach { st ->
                                FilterChip(
                                    selected = settings.volumeStepPct == st,
                                    onClick = { onUpdateSettings(settings.copy(volumeStepPct = st)) },
                                    label = { Text("$st%") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onStepVolume(-settings.volumeStepPct) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("b6_vol_down_btn")
                        ) {
                            Text("−${settings.volumeStepPct}%")
                        }
                        OutlinedButton(
                            onClick = { onStepVolume(settings.volumeStepPct) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("b6_vol_up_btn")
                        ) {
                            Text("+${settings.volumeStepPct}%")
                        }
                    }
                }

                // #55 Per-Track Intro / Outro Trim
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Intro / Outro Trim",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (trim.introSec > 0 || trim.outroSec > 0) {
                            TextButton(
                                onClick = { onUpdateTrim(TrackTrim()) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = trim.introSec > 0,
                            onClick = { onUpdateTrim(trim.copy(introSec = currentSec.coerceAtLeast(0))) },
                            label = { Text("Skip Intro: ${VideoChapter.formatTimestamp(trim.introSec)}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = trim.outroSec > 0,
                            onClick = {
                                val rem = if (durationSec > currentSec) durationSec - currentSec else trim.outroSec
                                onUpdateTrim(trim.copy(outroSec = rem.coerceAtLeast(0)))
                            },
                            label = { Text("Cut Outro: ${trim.outroSec}s") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                // #59 Save A-B Loop as Clip Bookmark
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = "A–B Clip Bookmarks (${abClips.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (canSaveAb) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = clipLabelDraft,
                                onValueChange = { clipLabelDraft = it.take(40) },
                                placeholder = {
                                    Text("${VideoChapter.formatTimestamp(abLoopA!!)}–${VideoChapter.formatTimestamp(abLoopB!!)}")
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    onSaveAbClip(clipLabelDraft)
                                    clipLabelDraft = ""
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("b6_save_ab_clip_btn")
                            ) {
                                Text("Save")
                            }
                        }
                    } else {
                        Text(
                            text = "Set A and B loop points to save a reusable clip bookmark.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    abClips.take(6).forEach { clip ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF161B2C), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${clip.label} · ${VideoChapter.formatTimestamp(clip.startSec)}–${VideoChapter.formatTimestamp(clip.endSec)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE2E8F0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onApplyAbClip(clip) }
                                    .padding(vertical = 10.dp)
                            )
                            IconButton(
                                onClick = { onDeleteAbClip(clip.id) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete clip",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // #58 Chapters Parser & Jump List
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Chapters (${chapters.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = { showChapterEditor = !showChapterEditor },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (showChapterEditor) "Hide" else "Paste List")
                        }
                    }
                    if (showChapterEditor) {
                        OutlinedTextField(
                            value = chapterDraft,
                            onValueChange = { chapterDraft = it },
                            placeholder = { Text("0:00 Intro\n1:45 Topic\n5:10 Summary") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                onSaveChaptersText(chapterDraft)
                                showChapterEditor = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Save Chapters")
                        }
                    }
                    if (chapters.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            chapters.forEach { ch ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onJumpToSec(ch.startSec) },
                                    label = {
                                        Text(
                                            text = "${ch.formattedTime} ${ch.title.take(20)}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No chapters loaded — paste timestamp lines from the video description.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }
    }
}
