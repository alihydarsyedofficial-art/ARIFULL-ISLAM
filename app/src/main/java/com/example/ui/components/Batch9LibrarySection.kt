package com.example.ui.components

import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OfflineMediaEntity
import com.example.data.WatchHistoryEntity
import com.example.model.MediaItem
import com.example.util.Batch9LibraryManager
import com.example.util.Batch9LibrarySettings
import com.example.util.SmartPlaylistRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val PIN_AVATAR_COLORS = listOf(
    Color(0xFFE53935),
    Color(0xFF1E88E5),
    Color(0xFF43A047),
    Color(0xFF8E24AA),
    Color(0xFFFB8C00),
    Color(0xFF00897B)
)

/** #85 Pinned Favorite Channels Bar (compact circular avatars at top of Home) */
@Composable
fun Batch9PinnedChannelsBar(
    channels: List<String>,
    onChannelTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val unique = remember(channels) {
        channels.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(14)
    }
    if (unique.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("b9_pinned_channels_bar"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        unique.forEach { ch ->
            val bg = PIN_AVATAR_COLORS[abs(ch.hashCode()) % PIN_AVATAR_COLORS.size]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable { onChannelTap(ch) }
                    .padding(horizontal = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.first().uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = ch,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

/** #81–#84, #86–#89 Queue / Smart Playlists / Bulk URL Import / Export / Rating / Calendar */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch9QueueAndHistoryTools(
    settings: Batch9LibrarySettings,
    queue: List<MediaItem>,
    watchHistory: List<WatchHistoryEntity>,
    feedPool: List<MediaItem>,
    onUpdateSettings: (Batch9LibrarySettings) -> Unit,
    onReplaceQueue: (List<MediaItem>) -> Unit,
    onEnqueueItems: (List<MediaItem>) -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var openPanel by remember { mutableStateOf("none") } // none | smart | import | export | calendar | cleanup
    var selectMode by remember { mutableStateOf(false) }
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }

    var spName by remember { mutableStateOf("") }
    var spKeyword by remember { mutableStateOf("") }
    var spMaxMin by remember { mutableStateOf("15") }
    var spMinStars by remember { mutableStateOf("0") }

    var bulkUrls by remember { mutableStateOf("") }
    var bulkFeedback by remember { mutableStateOf<String?>(null) }

    var selectedDate by remember { mutableStateOf<String?>(null) }
    var ratingTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val staleIds = remember(queue, settings) { Batch9LibraryManager.getStaleQueueIds(queue, settings) }
    val historyGroups = remember(watchHistory) { Batch9LibraryManager.groupHistoryByDate(watchHistory) }
    val combinedPool = remember(queue, feedPool, watchHistory) {
        queue + feedPool + watchHistory.map { it.toMediaItem() }
    }

    fun shareExport(format: String) {
        if (queue.isEmpty()) return
        val content = Batch9LibraryManager.formatPlaylistExport("Up Next Queue", queue, format)
        val mime = when (format) {
            "m3u" -> "audio/x-mpegurl"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_SUBJECT, "Up Next Queue.$format")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, "Export Queue (.$format)"))
    }

    Column(
        modifier = modifier.fillMaxWidth().testTag("b9_queue_tools"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectMode,
                onClick = {
                    selectMode = !selectMode
                    selectedIndices = emptySet()
                },
                label = { Text(if (selectMode) "Done (${selectedIndices.size})" else "Select") },
                leadingIcon = { Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            if (staleIds.isNotEmpty()) {
                FilterChip(
                    selected = openPanel == "cleanup",
                    onClick = { openPanel = if (openPanel == "cleanup") "none" else "cleanup" },
                    label = { Text("${staleIds.size} Old (${settings.watchLaterMaxDays}d+)") },
                    leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            FilterChip(
                selected = openPanel == "smart",
                onClick = { openPanel = if (openPanel == "smart") "none" else "smart" },
                label = { Text("Smart (${settings.smartPlaylists.size})") },
                leadingIcon = { Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = openPanel == "import",
                onClick = { openPanel = if (openPanel == "import") "none" else "import" },
                label = { Text("Bulk URLs") },
                leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = openPanel == "export",
                onClick = { openPanel = if (openPanel == "export") "none" else "export" },
                label = { Text("Export") },
                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = openPanel == "calendar",
                onClick = { openPanel = if (openPanel == "calendar") "none" else "calendar" },
                label = { Text("Calendar") },
                leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }

        if (selectMode && queue.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { selectedIndices = queue.indices.toSet() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("All") }
                Button(
                    enabled = selectedIndices.isNotEmpty(),
                    onClick = {
                        onReplaceQueue(queue.filterIndexed { i, _ -> i !in selectedIndices })
                        selectedIndices = emptySet()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Delete (${selectedIndices.size})") }
            }
        }

        if (openPanel == "cleanup") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Watch Later Cleanup: ${settings.watchLaterMaxDays} days (${staleIds.size} old)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 14, 30, 60, 90).forEach { d ->
                            FilterChip(
                                selected = settings.watchLaterMaxDays == d,
                                onClick = {
                                    val next = settings.copy(watchLaterMaxDays = d)
                                    Batch9LibraryManager.saveSettings(context, next)
                                    onUpdateSettings(next)
                                },
                                label = { Text("${d}d") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (staleIds.isNotEmpty()) {
                        Button(
                            onClick = { onReplaceQueue(queue.filterNot { it.id in staleIds }) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Remove ${staleIds.size} Old Item(s)")
                        }
                    }
                }
            }
        }

        if (openPanel == "smart") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = spName, onValueChange = { spName = it }, placeholder = { Text("Rule name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = spKeyword, onValueChange = { spKeyword = it }, placeholder = { Text("Keyword (e.g. islamic)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = spMaxMin, onValueChange = { spMaxMin = it }, label = { Text("Max min") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = spMinStars, onValueChange = { spMinStars = it }, label = { Text("Min ★") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        enabled = spName.isNotBlank(),
                        onClick = {
                            val rule = SmartPlaylistRule(
                                id = "sp_${System.currentTimeMillis()}",
                                name = spName.trim(),
                                keyword = spKeyword.trim(),
                                maxDurationMin = spMaxMin.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                minStars = spMinStars.toIntOrNull()?.coerceIn(0, 5) ?: 0
                            )
                            val next = settings.copy(smartPlaylists = listOf(rule) + settings.smartPlaylists)
                            Batch9LibraryManager.saveSettings(context, next)
                            onUpdateSettings(next)
                            spName = ""
                            spKeyword = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Add Smart Rule") }

                    settings.smartPlaylists.forEach { rule ->
                        val matches = remember(rule, combinedPool, settings.ratings) {
                            Batch9LibraryManager.evaluateSmartPlaylist(rule, combinedPool, settings.ratings)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)).padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rule.name} (${matches.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "kw=${rule.keyword.ifBlank { "*" }} • <${if (rule.maxDurationMin > 0) "${rule.maxDurationMin}m" else "∞"} • ≥${rule.minStars}★",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(enabled = matches.isNotEmpty(), onClick = { onEnqueueItems(matches) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Queue matches")
                            }
                            IconButton(
                                onClick = {
                                    val next = settings.copy(smartPlaylists = settings.smartPlaylists.filterNot { it.id == rule.id })
                                    Batch9LibraryManager.saveSettings(context, next)
                                    onUpdateSettings(next)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete rule")
                            }
                        }
                    }
                }
            }
        }

        if (openPanel == "import") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bulkUrls,
                        onValueChange = { bulkUrls = it },
                        placeholder = { Text("Paste multiple YouTube links or IDs...") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = bulkUrls.isNotBlank(),
                        onClick = {
                            val items = Batch9LibraryManager.parseBulkYouTubeUrls(bulkUrls)
                            if (items.isEmpty()) {
                                bulkFeedback = "No valid YouTube IDs found."
                            } else {
                                onEnqueueItems(items)
                                bulkFeedback = "Queued ${items.size} unique video(s)."
                                bulkUrls = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Parse & Queue URLs") }
                    bulkFeedback?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        if (openPanel == "export") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("m3u", "txt", "csv").forEach { fmt ->
                        OutlinedButton(
                            enabled = queue.isNotEmpty(),
                            onClick = { shareExport(fmt) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(".${fmt.uppercase()}")
                        }
                    }
                }
            }
        }

        if (openPanel == "calendar") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (historyGroups.isEmpty()) {
                        Text("No history dates recorded yet.", style = MaterialTheme.typography.labelSmall)
                    } else {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = selectedDate == null, onClick = { selectedDate = null }, label = { Text("All") }, modifier = Modifier.heightIn(min = 48.dp))
                            historyGroups.forEach { g ->
                                FilterChip(
                                    selected = selectedDate == g.dateKey,
                                    onClick = { selectedDate = g.dateKey },
                                    label = { Text("${g.dateKey} (${g.entries.size})") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        historyGroups.filter { selectedDate == null || it.dateKey == selectedDate }.take(5).forEach { g ->
                            Text(g.dateKey, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            g.entries.take(10).forEach { entry ->
                                val r = settings.ratings[entry.mediaId]
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onPlayMedia(entry.toMediaItem()) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(entry.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { ratingTarget = entry.mediaId to entry.title }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            if (r != null) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = "Rate ${entry.title}",
                                            tint = if (r != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // #82 Reorder + #81 Select + #88 Rating controls for Queue items
        if (queue.isNotEmpty()) {
            queue.forEachIndexed { idx, item ->
                val rating = settings.ratings[item.id]
                val isStale = item.id in staleIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                        .border(1.dp, if (isStale) Color(0xFFB45309) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectMode) {
                        Checkbox(
                            checked = idx in selectedIndices,
                            onCheckedChange = {
                                selectedIndices = if (idx in selectedIndices) selectedIndices - idx else selectedIndices + idx
                            }
                        )
                    } else {
                        Icon(Icons.Filled.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                onReplaceQueue(queue.filterIndexed { i, _ -> i != idx })
                                onPlayMedia(item)
                            }
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("${idx + 1}. ${item.title}", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val meta = buildList {
                            add(item.channel)
                            if (isStale) add("Old")
                            if (rating != null) add("${rating.stars}★")
                        }.joinToString(" • ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    IconButton(
                        enabled = idx > 0,
                        onClick = { onReplaceQueue(Batch9LibraryManager.moveItem(queue, idx, idx - 1)) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp)) }
                    IconButton(
                        enabled = idx < queue.lastIndex,
                        onClick = { onReplaceQueue(Batch9LibraryManager.moveItem(queue, idx, idx + 1)) },
                        modifier = Modifier.size(48.dp)
                    ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp)) }
                    IconButton(
                        onClick = { ratingTarget = item.id to item.title },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            if (rating != null) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Rate ${item.title}",
                            tint = if (rating != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onReplaceQueue(queue.filterIndexed { i, _ -> i != idx }) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove ${item.title}", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    ratingTarget?.let { (id, title) ->
        val existing = settings.ratings[id]
        var stars by remember(id) { mutableIntStateOf(existing?.stars ?: 4) }
        var note by remember(id) { mutableStateOf(existing?.note ?: "") }
        AlertDialog(
            onDismissRequest = { ratingTarget = null },
            title = { Text("Rate & Note", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (stars >= s) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$s stars",
                                    tint = if (stars >= s) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = { Text("Private review note...") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val next = Batch9LibraryManager.setVideoRatingNote(context, settings, id, 0, "")
                    onUpdateSettings(next)
                    ratingTarget = null
                }) { Text("Clear") }
            },
            confirmButton = {
                Button(onClick = {
                    val next = Batch9LibraryManager.setVideoRatingNote(context, settings, id, stars, note)
                    onUpdateSettings(next)
                    ratingTarget = null
                }) { Text("Save") }
            }
        )
    }
}

/** #90 Real SHA-256 Offline File Integrity Check Panel */
@Composable
fun Batch9OfflineIntegrityBar(
    offlineItems: List<OfflineMediaEntity>,
    settings: Batch9LibrarySettings,
    onUpdateSettings: (Batch9LibrarySettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isChecking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    if (offlineItems.isEmpty()) return
    val fingerprinted = remember(offlineItems, settings.offlineHashes) {
        offlineItems.count { it.id in settings.offlineHashes }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth().testTag("b9_integrity_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                    Text(
                        text = "SHA-256: $fingerprinted/${offlineItems.size} saved",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                statusText?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
            OutlinedButton(
                enabled = !isChecking,
                onClick = {
                    isChecking = true
                    statusText = "Hashing files..."
                    scope.launch {
                        val summary = withContext(Dispatchers.IO) {
                            Batch9LibraryManager.verifyOfflineIntegrity(context, offlineItems, settings)
                        }
                        onUpdateSettings(summary.updatedSettings)
                        statusText = if (summary.mismatchedIds.isNotEmpty() || summary.missingIds.isNotEmpty()) {
                            "${summary.mismatchedIds.size} mismatch, ${summary.missingIds.size} missing, ${summary.matched} OK"
                        } else {
                            "${summary.matched} verified OK, ${summary.recorded} newly hashed"
                        }
                        isChecking = false
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("b9_verify_sha256_btn")
            ) {
                Text(if (isChecking) "Checking…" else "Verify SHA-256")
            }
        }
    }
}
