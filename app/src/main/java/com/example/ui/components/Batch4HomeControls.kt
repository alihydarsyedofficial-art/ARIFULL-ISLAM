package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MediaItem
import com.example.util.Batch4Manager
import com.example.util.Batch4Settings
import com.example.util.HomeSectionId
import com.example.util.MoodPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Batch4HomeControls(
    settings: Batch4Settings,
    dedupeRemovedCount: Int,
    blockShorts: Boolean,
    onUpdateSettings: (Batch4Settings) -> Unit,
    onToggleBlockShorts: () -> Unit,
    onImportPlaylistItems: (List<MediaItem>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var openPanel by remember { mutableStateOf("none") } // none | layout | playlist
    var playlistUrl by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var importFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingImport) {
        val req = pendingImport ?: return@LaunchedEffect
        isImporting = true
        importFeedback = null
        val res = withContext(Dispatchers.IO) {
            Batch4Manager.resolveYouTubePlaylist(req.second)
        }
        isImporting = false
        res.fold(
            onSuccess = { (playlistId, items) ->
                onImportPlaylistItems(items, playlistId)
                importFeedback = "Imported ${items.size} videos into Queue."
                playlistUrl = ""
            },
            onFailure = { err ->
                importFeedback = err.message ?: "Playlist import failed."
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .testTag("b4_home_controls"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // #31 Dedupe Filter
            FilterChip(
                selected = settings.dedupeEnabled,
                onClick = { onUpdateSettings(settings.copy(dedupeEnabled = !settings.dedupeEnabled)) },
                label = {
                    Text(
                        if (settings.dedupeEnabled && dedupeRemovedCount > 0) "Dedupe ($dedupeRemovedCount)"
                        else if (settings.dedupeEnabled) "Dedupe ON"
                        else "Dedupe"
                    )
                },
                leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b4_dedupe_chip")
            )

            // #33 Hide Shorts Toggle
            FilterChip(
                selected = blockShorts,
                onClick = onToggleBlockShorts,
                label = { Text(if (blockShorts) "Shorts Hidden" else "Hide Shorts") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b4_hide_shorts_chip")
            )

            // #34 Mood Presets
            MoodPreset.entries.forEach { mood ->
                FilterChip(
                    selected = settings.moodPreset == mood && mood != MoodPreset.ALL,
                    onClick = { onUpdateSettings(settings.copy(moodPreset = mood)) },
                    label = { Text(mood.label) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b4_mood_${mood.id}")
                )
            }

            // #32 Layout Builder
            FilterChip(
                selected = openPanel == "layout",
                onClick = { openPanel = if (openPanel == "layout") "none" else "layout" },
                label = { Text("Layout") },
                leadingIcon = { Icon(Icons.Filled.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b4_layout_chip")
            )

            // #35 YouTube Playlist Import
            FilterChip(
                selected = openPanel == "playlist",
                onClick = { openPanel = if (openPanel == "playlist") "none" else "playlist" },
                label = { Text("Import Playlist") },
                leadingIcon = { Icon(Icons.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b4_playlist_chip")
            )
        }

        if (openPanel == "layout") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().testTag("b4_layout_panel")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Show / Hide & Reorder Home Sections",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    settings.homeSectionOrder.forEachIndexed { idx, section ->
                        val isHidden = section in settings.hiddenHomeSections
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = section.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        onUpdateSettings(settings.copy(homeSectionOrder = Batch4Manager.moveSection(settings.homeSectionOrder, section, -1)))
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move ${section.label} up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    enabled = idx < settings.homeSectionOrder.lastIndex,
                                    onClick = {
                                        onUpdateSettings(settings.copy(homeSectionOrder = Batch4Manager.moveSection(settings.homeSectionOrder, section, 1)))
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move ${section.label} down", modifier = Modifier.size(16.dp))
                                }
                                if (section != HomeSectionId.FEED) {
                                    IconButton(
                                        onClick = {
                                            val nextHidden = if (isHidden) settings.hiddenHomeSections - section else settings.hiddenHomeSections + section
                                            onUpdateSettings(settings.copy(hiddenHomeSections = nextHidden))
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (isHidden) "Show ${section.label}" else "Hide ${section.label}",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (openPanel == "playlist") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().testTag("b4_playlist_panel")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it },
                        placeholder = { Text("YouTube playlist URL or PL... ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("b4_playlist_input")
                    )
                    Button(
                        enabled = !isImporting && playlistUrl.isNotBlank(),
                        onClick = { pendingImport = System.nanoTime() to playlistUrl },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b4_playlist_submit")
                    ) {
                        Text(if (isImporting) "Importing..." else "Add Playlist to Queue")
                    }
                    if (!importFeedback.isNullOrBlank()) {
                        Text(
                            text = importFeedback!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("b4_playlist_feedback")
                        )
                    }
                }
            }
        }
    }
}
