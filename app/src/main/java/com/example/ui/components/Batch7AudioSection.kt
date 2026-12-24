package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MediaItem
import com.example.util.Batch7AudioManager
import com.example.util.Batch7AudioSettings
import com.example.util.CustomEqPreset

/**
 * Collapsible obsidian-dark Music & Pro Audio section inside the Android Three-Dot (⋮) menu.
 * Covers Batch 7 Features #61–#70 with zero broad storage permissions and >= 48.dp touch targets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch7AudioSection(
    settings: Batch7AudioSettings,
    isDirectMediaStream: Boolean,
    isMedia3Engine: Boolean,
    isLiked: Boolean,
    likedCount: Int,
    customEqPresets: List<CustomEqPreset>,
    lyricsNote: String,
    channelName: String,
    savedChannelSpeed: Float?,
    activeSpeed: Float,
    onUpdateSettings: (Batch7AudioSettings) -> Unit,
    onPlayLocalMedia: (MediaItem) -> Unit,
    onToggleLike: () -> Unit,
    onShuffleLiked: () -> Unit,
    onSaveEqPreset: (String) -> Unit,
    onApplyEqPreset: (CustomEqPreset) -> Unit,
    onDeleteEqPreset: (String) -> Unit,
    onSaveLyricsNote: (String) -> Unit,
    onSaveChannelSpeed: (Float?) -> Unit
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var presetDraft by remember { mutableStateOf("") }
    var showNotesEditor by remember { mutableStateOf(false) }
    var notesDraft by remember(lyricsNote) { mutableStateOf(lyricsNote) }

    // #61 Zero-permission Android SAF Document Picker (no broad storage permissions required)
    val openMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPlayLocalMedia(Batch7AudioManager.buildMediaItemFromLocalUri(context, uri))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("b7_audio_section")
    ) {
        HorizontalDivider(color = Color(0xFF22283D))
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(1.dp, Color(0xFF27304A), RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .testTag("b7_audio_toggle_btn"),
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
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Music & Pro Audio",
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
                // #61 Local Media Picker & #63 Liked Shuffle Mix
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { openMediaLauncher.launch(arrayOf("audio/*", "video/*")) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b7_local_file_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Open Local File")
                    }
                    FilterChip(
                        selected = isLiked,
                        onClick = onToggleLike,
                        leadingIcon = {
                            Icon(
                                if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (isLiked) "Liked ($likedCount)" else "Like ($likedCount)") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b7_like_track_chip")
                    )
                    if (likedCount > 0) {
                        OutlinedButton(
                            onClick = onShuffleLiked,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b7_shuffle_liked_btn")
                        ) {
                            Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Shuffle Liked")
                        }
                    }
                }

                // #62 Sleep Fade-Out, #64 Dup Guard, #65 Restore Queue, #67 Pitch Lock
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.sleepFadeOutEnabled,
                        onClick = { onUpdateSettings(settings.copy(sleepFadeOutEnabled = !settings.sleepFadeOutEnabled)) },
                        label = { Text(if (settings.sleepFadeOutEnabled) "Sleep Fade ON" else "Sleep Fade OFF") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = settings.pitchLockEnabled,
                        onClick = { onUpdateSettings(settings.copy(pitchLockEnabled = !settings.pitchLockEnabled)) },
                        label = { Text(if (settings.pitchLockEnabled) "Pitch Lock ON" else "Pitch Lock OFF") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = settings.duplicateQueueGuard,
                        onClick = { onUpdateSettings(settings.copy(duplicateQueueGuard = !settings.duplicateQueueGuard)) },
                        label = { Text(if (settings.duplicateQueueGuard) "Dup Guard ON" else "Dup Guard OFF") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = settings.autoRestoreQueue,
                        onClick = { onUpdateSettings(settings.copy(autoRestoreQueue = !settings.autoRestoreQueue)) },
                        label = { Text(if (settings.autoRestoreQueue) "Restore Queue ON" else "Restore Queue OFF") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                // #68 Voice Rumble Cut (High-Pass Filter)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Rumble Cut (High-Pass)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FilterChip(
                            selected = settings.rumbleCutEnabled,
                            onClick = { onUpdateSettings(settings.copy(rumbleCutEnabled = !settings.rumbleCutEnabled)) },
                            label = { Text(if (settings.rumbleCutEnabled) "ON" else "OFF") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b7_rumble_chip")
                        )
                    }
                    if (settings.rumbleCutEnabled) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Batch7AudioManager.RUMBLE_CUT_OPTIONS.forEach { hz ->
                                FilterChip(
                                    selected = settings.rumbleCutHz == hz,
                                    onClick = { onUpdateSettings(settings.copy(rumbleCutHz = hz)) },
                                    label = { Text("$hz Hz") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    if (!isDirectMediaStream || !isMedia3Engine) {
                        Text(
                            text = "High-pass filter & Pitch Lock run natively inside Media3 direct/local streams.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                // #70 Per-Channel Speed Memory
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Channel Speed Memory",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FilterChip(
                            selected = settings.perChannelSpeedMemory,
                            onClick = {
                                onUpdateSettings(settings.copy(perChannelSpeedMemory = !settings.perChannelSpeedMemory))
                            },
                            label = { Text(if (settings.perChannelSpeedMemory) "ON" else "OFF") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (channelName.isNotBlank()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = savedChannelSpeed != null,
                                onClick = { onSaveChannelSpeed(activeSpeed) },
                                label = {
                                    Text("Save ${"%.2f".format(activeSpeed).trimEnd('0').trimEnd('.')}× for ${channelName.take(14)}")
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            if (savedChannelSpeed != null) {
                                TextButton(
                                    onClick = { onSaveChannelSpeed(null) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear (${savedChannelSpeed}×)")
                                }
                            }
                        }
                    }
                }

                // #66 Custom EQ Preset Saver
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Custom EQ Presets (${customEqPresets.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = presetDraft,
                            onValueChange = { presetDraft = it.take(32) },
                            placeholder = { Text("Preset name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("b7_eq_preset_input")
                        )
                        OutlinedButton(
                            onClick = {
                                val clean = presetDraft.trim()
                                if (clean.isNotEmpty()) {
                                    onSaveEqPreset(clean)
                                    presetDraft = ""
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b7_eq_preset_save_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                    if (customEqPresets.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            customEqPresets.forEach { preset ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onApplyEqPreset(preset) },
                                    label = { Text(preset.name) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Delete preset",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onDeleteEqPreset(preset.id) }
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                // #69 Manual Lyrics / Study Notes Editor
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
                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Lyrics / Notes",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(
                            onClick = { showNotesEditor = !showNotesEditor },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (showNotesEditor) "Hide" else if (lyricsNote.isNotEmpty()) "Edit" else "Add")
                        }
                    }
                    if (showNotesEditor) {
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = { notesDraft = it },
                            placeholder = { Text("Write lyrics, study points, or notes…") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth().testTag("b7_lyrics_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSaveLyricsNote(notesDraft)
                                    showNotesEditor = false
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("b7_lyrics_save_btn")
                            ) {
                                Text("Save Notes")
                            }
                            if (lyricsNote.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        notesDraft = ""
                                        onSaveLyricsNote("")
                                        showNotesEditor = false
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear")
                                }
                            }
                        }
                    } else if (lyricsNote.isNotEmpty()) {
                        Text(
                            text = lyricsNote.take(400),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF151929), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}
