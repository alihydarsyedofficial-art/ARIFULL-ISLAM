package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.util.Batch1PlayerStore
import com.example.util.Batch3FeedSettings
import com.example.util.ContinueWatchingEntry
import com.example.util.SeriesEpisodeGroup

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch3HomeToolsBar(
    continueWatching: List<ContinueWatchingEntry>,
    feedSettings: Batch3FeedSettings,
    activeSmartCategoryId: String?,
    seriesGroups: List<SeriesEpisodeGroup>,
    onResumeEntry: (MediaItem) -> Unit,
    onRemoveContinue: (String) -> Unit,
    onSelectSmartCategory: (String?) -> Unit,
    onAddSmartCategory: (String, String) -> Unit,
    onDeleteSmartCategory: (String) -> Unit,
    onUpdateFeedSettings: (Batch3FeedSettings) -> Unit,
    onRunHistoryQuery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var openPanel by remember { mutableStateOf("none") } // none | smart | block | history
    var catLabel by remember { mutableStateOf("") }
    var catKeywords by remember { mutableStateOf("") }
    var blockChannelDraft by remember { mutableStateOf("") }
    var blockKwDraft by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("b3_home_tools_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // #26 Continue Watching Row
        if (continueWatching.isNotEmpty()) {
            Text(
                text = "Continue Watching",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                continueWatching.take(12).forEach { entry ->
                    val progress = if (entry.durationSec > 0) {
                        (entry.positionSec.toFloat() / entry.durationSec.toFloat()).coerceIn(0.04f, 1f)
                    } else 0.2f
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .width(164.dp)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                val src = runCatching { MediaSource.valueOf(entry.sourceName) }
                                    .getOrDefault(MediaSource.YOUTUBE)
                                onResumeEntry(
                                    MediaItem(
                                        id = entry.mediaId,
                                        title = entry.title,
                                        channel = entry.channel,
                                        thumbnailUrl = entry.thumbnailUrl,
                                        source = src,
                                        durationText = Batch1PlayerStore.formatTimestamp(entry.durationSec),
                                        startPositionMs = entry.positionSec.toLong() * 1000L
                                    )
                                )
                            }
                            .testTag("b3_continue_card_${entry.mediaId}")
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(88.dp)
                                    .background(Color.Black)
                            ) {
                                if (entry.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = entry.thumbnailUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveContinue(entry.mediaId) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(48.dp)
                                        .testTag("b3_continue_remove_${entry.mediaId}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xB8000000)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove from continue watching",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Surface(
                                    color = Color(0xCC000000),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 6.dp, bottom = 7.dp)
                                ) {
                                    Text(
                                        text = Batch1PlayerStore.formatTimestamp(entry.positionSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(3.dp)
                                )
                            }
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact tool strip (#27–#30)
        val blockedCount = feedSettings.blockedChannels.size + feedSettings.blockedKeywords.size
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (feedSettings.smartCategories.isNotEmpty()) {
                FilterChip(
                    selected = activeSmartCategoryId == null,
                    onClick = { onSelectSmartCategory(null) },
                    label = { Text("All Feed") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            feedSettings.smartCategories.forEach { cat ->
                FilterChip(
                    selected = activeSmartCategoryId == cat.id,
                    onClick = {
                        onSelectSmartCategory(if (activeSmartCategoryId == cat.id) null else cat.id)
                    },
                    label = { Text(cat.label) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("b3_smart_tab_${cat.id}")
                )
            }
            FilterChip(
                selected = openPanel == "smart",
                onClick = { openPanel = if (openPanel == "smart") "none" else "smart" },
                label = { Text("Smart Tab") },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("b3_open_smart_btn")
            )
            FilterChip(
                selected = feedSettings.seriesGroupingEnabled,
                onClick = {
                    onUpdateFeedSettings(
                        feedSettings.copy(seriesGroupingEnabled = !feedSettings.seriesGroupingEnabled)
                    )
                },
                label = { Text(if (feedSettings.seriesGroupingEnabled) "Series ON" else "Series") },
                leadingIcon = { Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("b3_series_toggle_btn")
            )
            FilterChip(
                selected = openPanel == "block" || blockedCount > 0,
                onClick = { openPanel = if (openPanel == "block") "none" else "block" },
                label = { Text(if (blockedCount > 0) "Block ($blockedCount)" else "Blocklist") },
                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("b3_open_block_btn")
            )
            FilterChip(
                selected = openPanel == "history",
                onClick = { openPanel = if (openPanel == "history") "none" else "history" },
                label = { Text("History") },
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("b3_open_history_btn")
            )
        }

        // #27 Smart Category Editor
        if (openPanel == "smart") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = catLabel,
                        onValueChange = { catLabel = it.take(24) },
                        placeholder = { Text("Tab name (e.g. Natok)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("b3_smart_label_input")
                    )
                    OutlinedTextField(
                        value = catKeywords,
                        onValueChange = { catKeywords = it },
                        placeholder = { Text("Keywords (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("b3_smart_kw_input")
                    )
                    Button(
                        onClick = {
                            onAddSmartCategory(catLabel, catKeywords)
                            catLabel = ""
                            catKeywords = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b3_smart_add_btn")
                    ) {
                        Text("Create Smart Tab")
                    }
                    if (feedSettings.smartCategories.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            feedSettings.smartCategories.forEach { cat ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onDeleteSmartCategory(cat.id) },
                                    label = { Text("${cat.label} ×") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // #29 Blocklist Editor
        if (openPanel == "block") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = blockChannelDraft,
                            onValueChange = { blockChannelDraft = it },
                            placeholder = { Text("Channel name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("b3_block_channel_input")
                        )
                        Button(
                            onClick = {
                                val v = blockChannelDraft.trim()
                                if (v.isNotEmpty() && feedSettings.blockedChannels.none { it.equals(v, true) }) {
                                    onUpdateFeedSettings(feedSettings.copy(blockedChannels = feedSettings.blockedChannels + v))
                                }
                                blockChannelDraft = ""
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Block CH") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = blockKwDraft,
                            onValueChange = { blockKwDraft = it },
                            placeholder = { Text("Keyword") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("b3_block_kw_input")
                        )
                        Button(
                            onClick = {
                                val v = blockKwDraft.trim()
                                if (v.isNotEmpty() && feedSettings.blockedKeywords.none { it.equals(v, true) }) {
                                    onUpdateFeedSettings(feedSettings.copy(blockedKeywords = feedSettings.blockedKeywords + v))
                                }
                                blockKwDraft = ""
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Block KW") }
                    }
                    if (blockedCount > 0) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            feedSettings.blockedChannels.forEach { ch ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onUpdateFeedSettings(feedSettings.copy(blockedChannels = feedSettings.blockedChannels - ch))
                                    },
                                    label = { Text("CH: $ch ×") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            feedSettings.blockedKeywords.forEach { kw ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onUpdateFeedSettings(feedSettings.copy(blockedKeywords = feedSettings.blockedKeywords - kw))
                                    },
                                    label = { Text("KW: $kw ×") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // #30 Search History Controls
        if (openPanel == "history") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = feedSettings.searchHistoryPaused,
                            onClick = {
                                onUpdateFeedSettings(
                                    feedSettings.copy(searchHistoryPaused = !feedSettings.searchHistoryPaused)
                                )
                            },
                            label = {
                                Text(if (feedSettings.searchHistoryPaused) "Resume History" else "Pause History")
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        if (feedSettings.searchHistory.isNotEmpty()) {
                            FilterChip(
                                selected = false,
                                onClick = { onUpdateFeedSettings(feedSettings.copy(searchHistory = emptyList())) },
                                label = { Text("Clear All") },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (feedSettings.searchHistory.isEmpty()) {
                        Text(
                            text = if (feedSettings.searchHistoryPaused) "Search history recording is paused." else "No saved search history yet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            feedSettings.searchHistory.forEach { q ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    Text(
                                        text = q,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier
                                            .clickable { onRunHistoryQuery(q) }
                                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            onUpdateFeedSettings(
                                                feedSettings.copy(searchHistory = feedSettings.searchHistory.filterNot { it == q })
                                            )
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Delete search $q",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // #28 Grouped Series Shelf
        if (feedSettings.seriesGroupingEnabled && seriesGroups.isNotEmpty()) {
            Text(
                text = "Grouped Series (${seriesGroups.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            seriesGroups.take(5).forEach { grp ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${grp.seriesTitle} (${grp.episodes.size} episodes)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            grp.episodes.forEach { (item, epNum) ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onResumeEntry(item) },
                                    label = { Text("Ep $epNum") },
                                    modifier = Modifier.heightIn(min = 48.dp)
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
