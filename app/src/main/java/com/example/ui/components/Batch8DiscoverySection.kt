package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.MediaItem
import com.example.util.Batch8DiscoverySettings
import com.example.util.UploadDateFilter
import com.example.util.WatchedDisplayMode
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch8DiscoverySection(
    settings: Batch8DiscoverySettings,
    currentSearchQuery: String,
    isSearchActive: Boolean,
    unknownTimestampCount: Int,
    bdItemCount: Int,
    inItemCount: Int,
    topicTags: List<String>,
    smartSuggestions: List<String>,
    onUpdateSettings: (Batch8DiscoverySettings) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onRunSearchQuery: (String) -> Unit,
    onSurpriseMe: () -> Unit,
    modifier: Modifier = Modifier
) {
    var openPanel by remember { mutableStateOf("none") } // none | filters | mixer | pins | tags
    var pinDraft by remember { mutableStateOf("") }

    val activeFilterCount =
        (if (settings.uploadDateFilter != UploadDateFilter.ALL) 1 else 0) +
            (if (settings.minDurationMin > 0 || settings.maxDurationMin < 180) 1 else 0) +
            (if (settings.watchedMode != WatchedDisplayMode.SHOW) 1 else 0)

    val trimmedQuery = currentSearchQuery.trim()
    val isCurrentPinned = trimmedQuery.isNotEmpty() &&
        settings.pinnedQueries.any { it.equals(trimmedQuery, ignoreCase = true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .testTag("b8_discovery_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = openPanel == "filters" || activeFilterCount > 0,
                onClick = { openPanel = if (openPanel == "filters") "none" else "filters" },
                label = { Text(if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters") },
                leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_filters_chip")
            )

            FilterChip(
                selected = settings.watchedMode != WatchedDisplayMode.SHOW,
                onClick = {
                    val entries = WatchedDisplayMode.entries
                    val next = entries[(entries.indexOf(settings.watchedMode) + 1) % entries.size]
                    onUpdateSettings(settings.copy(watchedMode = next))
                },
                label = { Text("Watched: ${settings.watchedMode.label}") },
                leadingIcon = {
                    Icon(
                        if (settings.watchedMode == WatchedDisplayMode.HIDE) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_watched_mode_chip")
            )

            FilterChip(
                selected = openPanel == "mixer" || settings.regionMixEnabled,
                onClick = { openPanel = if (openPanel == "mixer") "none" else "mixer" },
                label = {
                    Text(
                        if (settings.regionMixEnabled) "Mix ${settings.bdRatioPct}% BD"
                        else "Region Mix"
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_mixer_chip")
            )

            FilterChip(
                selected = openPanel == "pins" || settings.pinnedQueries.isNotEmpty(),
                onClick = { openPanel = if (openPanel == "pins") "none" else "pins" },
                label = {
                    Text(
                        if (settings.pinnedQueries.isNotEmpty()) "Pinned (${settings.pinnedQueries.size})"
                        else "Pinned"
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_pins_chip")
            )

            if (isSearchActive && trimmedQuery.isNotEmpty()) {
                FilterChip(
                    selected = isCurrentPinned,
                    onClick = { onTogglePinQuery(trimmedQuery) },
                    label = { Text(if (isCurrentPinned) "Query Pinned" else "Pin Query") },
                    leadingIcon = {
                        Icon(
                            if (isCurrentPinned) Icons.Filled.BookmarkAdded else Icons.Filled.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b8_pin_current_chip")
                )
            }

            if (topicTags.isNotEmpty()) {
                FilterChip(
                    selected = openPanel == "tags",
                    onClick = { openPanel = if (openPanel == "tags") "none" else "tags" },
                    label = { Text("Topics (${topicTags.size})") },
                    leadingIcon = { Icon(Icons.Filled.Tag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b8_topics_chip")
                )
            }

            FilterChip(
                selected = false,
                onClick = onSurpriseMe,
                label = { Text("Surprise Me") },
                leadingIcon = { Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_surprise_chip")
            )
        }

        // #73 Smart fuzzy autocomplete quick bar when search is active and suggestions differ
        if (isSearchActive && smartSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                smartSuggestions.take(6).forEach { sug ->
                    FilterChip(
                        selected = false,
                        onClick = { onRunSearchQuery(sug) },
                        label = { Text(sug, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (openPanel == "filters") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("b8_filters_panel")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("Upload Date", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        UploadDateFilter.entries.forEach { df ->
                            FilterChip(
                                selected = settings.uploadDateFilter == df,
                                onClick = { onUpdateSettings(settings.copy(uploadDateFilter = df)) },
                                label = { Text(df.label) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("b8_date_${df.id.lowercase()}")
                            )
                        }
                    }
                    if (settings.uploadDateFilter != UploadDateFilter.ALL && unknownTimestampCount > 0) {
                        Text(
                            text = "$unknownTimestampCount item(s) omitted due to missing upload timestamp metadata.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Duration Range", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${settings.minDurationMin}m – ${if (settings.maxDurationMin >= 180) "180m+" else "${settings.maxDurationMin}m"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    RangeSlider(
                        value = settings.minDurationMin.toFloat()..settings.maxDurationMin.toFloat(),
                        onValueChange = { range ->
                            val minM = (range.start / 5f).roundToInt() * 5
                            val maxM = (range.endInclusive / 5f).roundToInt() * 5
                            onUpdateSettings(
                                settings.copy(
                                    minDurationMin = minM.coerceIn(0, 180),
                                    maxDurationMin = maxM.coerceIn(minM.coerceIn(0, 180), 180)
                                )
                            )
                        },
                        valueRange = 0f..180f,
                        steps = 35,
                        modifier = Modifier.testTag("b8_duration_range_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Operators: \"exact phrase\" and -exclude",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activeFilterCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings(
                                        settings.copy(
                                            uploadDateFilter = UploadDateFilter.ALL,
                                            minDurationMin = 0,
                                            maxDurationMin = 180,
                                            watchedMode = WatchedDisplayMode.SHOW
                                        )
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }
        }

        if (openPanel == "mixer") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("b8_mixer_panel")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multi-Region Mixer (BD / IN)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = settings.regionMixEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(regionMixEnabled = it)) },
                            modifier = Modifier.testTag("b8_mixer_switch")
                        )
                    }
                    Text(
                        text = "Ratio: ${settings.bdRatioPct}% BD / ${100 - settings.bdRatioPct}% IN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = settings.bdRatioPct.toFloat(),
                        onValueChange = { v ->
                            val snapped = ((v / 10f).roundToInt() * 10).coerceIn(0, 100)
                            onUpdateSettings(settings.copy(bdRatioPct = snapped))
                        },
                        valueRange = 0f..100f,
                        steps = 9,
                        modifier = Modifier.testTag("b8_mixer_slider")
                    )
                    Text(
                        text = "Active feed signals: $bdItemCount BD • $inItemCount IN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (openPanel == "pins") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("b8_pins_panel")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pinDraft,
                            onValueChange = { pinDraft = it },
                            placeholder = { Text("Pin query (\"exact\" -exclude)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("b8_pin_input")
                        )
                        Button(
                            enabled = pinDraft.isNotBlank(),
                            onClick = {
                                onTogglePinQuery(pinDraft)
                                pinDraft = ""
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b8_pin_add_btn")
                        ) {
                            Text("Pin")
                        }
                    }
                    if (settings.pinnedQueries.isEmpty()) {
                        Text(
                            text = "No pinned queries yet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            settings.pinnedQueries.forEach { q ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable { onRunSearchQuery(q) }
                                                .padding(end = 4.dp)
                                        ) {
                                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Text(q, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(
                                            onClick = { onTogglePinQuery(q) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Unpin $q", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (openPanel == "tags" && topicTags.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("b8_tags_panel")
            ) {
                FlowRow(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    topicTags.forEach { tag ->
                        FilterChip(
                            selected = false,
                            onClick = { onRunSearchQuery(tag) },
                            label = { Text(tag) },
                            leadingIcon = { Icon(Icons.Filled.Tag, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelQuickPreviewSheet(
    channelName: String,
    videos: List<MediaItem>,
    onDismiss: () -> Unit,
    onPlay: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onBrowseFullChannel: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("b8_channel_preview_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = channelName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${videos.size} video(s) in current feed / history",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = {
                        onDismiss()
                        onBrowseFullChannel(channelName)
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Browse All")
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close preview")
                }
            }

            if (videos.isEmpty()) {
                Text(
                    text = "No cached videos found for this channel yet. Tap Browse All to load live uploads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(videos, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onPlay(item)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOfNotNull(
                                        item.durationText.takeIf { it.isNotBlank() },
                                        item.viewsText.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onDismiss()
                                        onPlay(item)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${item.title}")
                                }
                                IconButton(
                                    onClick = { onAddToQueue(item) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.PlaylistAdd, contentDescription = "Queue ${item.title}")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
