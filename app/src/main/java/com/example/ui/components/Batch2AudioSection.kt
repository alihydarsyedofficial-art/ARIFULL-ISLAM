package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.Batch2AudioSettings
import com.example.util.Batch2AudioStore
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch2AudioSection(
    settings: Batch2AudioSettings,
    isDirectMediaStream: Boolean,
    isMedia3Engine: Boolean,
    onUpdateSettings: (Batch2AudioSettings) -> Unit,
    onOpenDrivingMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val dynamicsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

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
            .testTag("b2_audio_section")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("b2_audio_toggle_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Audio & Sound",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse audio controls" else "Expand audio controls",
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

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = settings.loudnessNormalize,
                            onClick = {
                                onUpdateSettings(settings.copy(loudnessNormalize = !settings.loudnessNormalize))
                            },
                            label = {
                                Text(if (settings.loudnessNormalize) "Loudness ON" else "Auto Loudness")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b2_loudness_btn")
                        )
                        FilterChip(
                            selected = settings.slowedReverb,
                            onClick = {
                                onUpdateSettings(settings.copy(slowedReverb = !settings.slowedReverb))
                            },
                            label = {
                                Text(if (settings.slowedReverb) "Slowed+Reverb ON" else "Slowed+Reverb")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b2_slowed_reverb_btn")
                        )
                        FilterChip(
                            selected = settings.smoothFade,
                            onClick = {
                                onUpdateSettings(settings.copy(smoothFade = !settings.smoothFade))
                            },
                            label = {
                                Text(if (settings.smoothFade) "Smooth Fade ON" else "Smooth Fade")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b2_smooth_fade_btn")
                        )
                        FilterChip(
                            selected = settings.monoOutput,
                            onClick = {
                                onUpdateSettings(settings.copy(monoOutput = !settings.monoOutput))
                            },
                            label = {
                                Text(if (settings.monoOutput) "Mono ON" else "Mono Audio")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b2_mono_btn")
                        )
                        FilterChip(
                            selected = false,
                            onClick = onOpenDrivingMode,
                            label = { Text("Driving Mode") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.DirectionsCar,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("b2_driving_mode_btn")
                        )
                    }

                    if (!isDirectMediaStream) {
                        Text(
                            text = "Note: Hardware DSP (Loudness, Reverb, Bass/Vocal EQ, Stereo Balance, Mono) applies on direct media streams. On YouTube WebView embed, Slowed mode still sets 0.85x speed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (!dynamicsSupported && settings.loudnessNormalize) {
                        Text(
                            text = "DynamicsProcessing requires Android 9+ (API 28). Using LoudnessEnhancer fallback on this OS version.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (settings.monoOutput && !isMedia3Engine) {
                        Text(
                            text = "True PCM stereo-to-mono downmix is active on Media3 streams (HLS/DASH/adaptive).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // #15 Manual Bass Boost & Vocal Clarity
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Manual EQ Bands",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    onUpdateSettings(
                                        settings.copy(manualBassStrength = 0, manualVocalBoostMb = 0)
                                    )
                                },
                                enabled = settings.hasManualEqChanges,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("b2_eq_reset_btn")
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
                        Text(
                            text = "Bass Boost ${Batch2AudioStore.formatBassPercent(settings.manualBassStrength)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = settings.manualBassStrength.toFloat(),
                            onValueChange = {
                                onUpdateSettings(settings.copy(manualBassStrength = it.toInt().coerceIn(0, 1000)))
                            },
                            valueRange = 0f..1000f,
                            modifier = Modifier.testTag("b2_bass_slider")
                        )
                        Text(
                            text = "Vocal Clarity ${Batch2AudioStore.formatVocalDb(settings.manualVocalBoostMb)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = settings.manualVocalBoostMb.toFloat(),
                            onValueChange = {
                                val snapped = ((it / 100f).toInt() * 100).coerceIn(-600, 1200)
                                onUpdateSettings(settings.copy(manualVocalBoostMb = snapped))
                            },
                            valueRange = -600f..1200f,
                            modifier = Modifier.testTag("b2_vocal_slider")
                        )
                    }

                    // #18 Left / Right Stereo Balance
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "L / R Balance (${Batch2AudioStore.formatBalanceLabel(settings.stereoBalance)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (abs(settings.stereoBalance) >= 0.05f) {
                                TextButton(
                                    onClick = { onUpdateSettings(settings.copy(stereoBalance = 0f)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("b2_balance_center_btn")
                                ) {
                                    Text("Center")
                                }
                            }
                        }
                        Slider(
                            value = settings.stereoBalance,
                            onValueChange = {
                                onUpdateSettings(settings.copy(stereoBalance = it.coerceIn(-1f, 1f)))
                            },
                            valueRange = -1f..1f,
                            modifier = Modifier.testTag("b2_balance_slider")
                        )
                    }

                    Text(
                        text = "Headphone disconnect & incoming call auto-pause/resume are active automatically via Android AudioFocus.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
