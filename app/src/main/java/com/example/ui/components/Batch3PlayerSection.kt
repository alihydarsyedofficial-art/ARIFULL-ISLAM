package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.Batch3PlayerSettings
import com.example.util.Batch3StudioStore
import com.example.util.SubtitleVerticalPos

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch3PlayerSection(
    settings: Batch3PlayerSettings,
    bilingualCaptions: Boolean,
    hasSubtitleCues: Boolean,
    exportFeedback: String?,
    onUpdateSettings: (Batch3PlayerSettings) -> Unit,
    onToggleBilingualCaptions: () -> Unit,
    onExportSubtitles: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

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
            .testTag("b3_player_section")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("b3_player_toggle_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Subtitles,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Subtitles & Display",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse subtitle and display settings" else "Expand subtitle and display settings",
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // #22 Dual CC & #23 Offline Export (.srt / .vtt)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = bilingualCaptions,
                            onClick = onToggleBilingualCaptions,
                            label = { Text(if (bilingualCaptions) "Dual CC ON" else "Dual CC") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b3_bilingual_btn")
                        )
                        FilterChip(
                            selected = false,
                            onClick = { onExportSubtitles("srt") },
                            label = { Text(".SRT") },
                            leadingIcon = {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b3_export_srt_btn")
                        )
                        FilterChip(
                            selected = false,
                            onClick = { onExportSubtitles("vtt") },
                            label = { Text(".VTT") },
                            leadingIcon = {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b3_export_vtt_btn")
                        )
                    }

                    if (!hasSubtitleCues) {
                        Text(
                            text = "Load captions / Auto-Dub subtitles first to export .SRT/.VTT.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!exportFeedback.isNullOrBlank()) {
                        Text(
                            text = exportFeedback,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("b3_export_feedback")
                        )
                    }

                    // #21 Subtitle Styling Studio
                    Text(
                        text = "Subtitle Size (${settings.subtitleFontSizeSp.toInt()}sp)",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = settings.subtitleFontSizeSp,
                        onValueChange = {
                            onUpdateSettings(settings.copy(subtitleFontSizeSp = it.coerceIn(12f, 26f)))
                        },
                        valueRange = 12f..26f,
                        modifier = Modifier.testTag("b3_sub_size_slider")
                    )
                    Text(
                        text = "Background Opacity (${(settings.subtitleBgOpacity * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = settings.subtitleBgOpacity,
                        onValueChange = {
                            onUpdateSettings(settings.copy(subtitleBgOpacity = it.coerceIn(0f, 0.95f)))
                        },
                        valueRange = 0f..0.95f,
                        modifier = Modifier.testTag("b3_sub_bg_slider")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Batch3StudioStore.SUBTITLE_COLOR_PRESETS.forEach { (label, hex) ->
                            FilterChip(
                                selected = settings.subtitleColorHex == hex,
                                onClick = { onUpdateSettings(settings.copy(subtitleColorHex = hex)) },
                                label = { Text(label) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b3_sub_color_${label.lowercase()}")
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SubtitleVerticalPos.entries.forEach { pos ->
                            FilterChip(
                                selected = settings.subtitlePosition == pos,
                                onClick = { onUpdateSettings(settings.copy(subtitlePosition = pos)) },
                                label = { Text(pos.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b3_sub_pos_${pos.id}")
                            )
                        }
                    }

                    // #24 Extra Night Dimmer & Warm Tint
                    Text(
                        text = "Extra Night Dimmer (${settings.nightDimmerPct.toInt()}%)",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = settings.nightDimmerPct,
                        onValueChange = {
                            onUpdateSettings(settings.copy(nightDimmerPct = it.coerceIn(0f, 75f)))
                        },
                        valueRange = 0f..75f,
                        modifier = Modifier.testTag("b3_night_dimmer_slider")
                    )
                    Text(
                        text = "Warm Eye-Care Tint (${settings.warmTintPct.toInt()}%)",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = settings.warmTintPct,
                        onValueChange = {
                            onUpdateSettings(settings.copy(warmTintPct = it.coerceIn(0f, 45f)))
                        },
                        valueRange = 0f..45f,
                        modifier = Modifier.testTag("b3_warm_tint_slider")
                    )

                    // #25 Auto-Hide Controls Delay
                    Text(
                        text = "Auto-Hide Controls",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Batch3StudioStore.AUTO_HIDE_OPTIONS.forEach { sec ->
                            val tag = if (sec == 0) "never" else "$sec"
                            FilterChip(
                                selected = settings.autoHideDelaySec == sec,
                                onClick = { onUpdateSettings(settings.copy(autoHideDelaySec = sec)) },
                                label = { Text(if (sec == 0) "Never" else "${sec}s") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b3_autohide_$tag")
                            )
                        }
                    }
                }
            }
        }
    }
}
