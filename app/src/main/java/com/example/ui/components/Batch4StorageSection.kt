package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.MediaApiClient
import com.example.data.OfflineMediaEntity
import com.example.util.Batch4Manager
import com.example.util.Batch4Settings
import com.example.util.OfflineFolder
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch4StorageSection(
    settings: Batch4Settings,
    offlineItems: List<OfflineMediaEntity>,
    watchedIds: Set<String>,
    selectedFolder: OfflineFolder?,
    onSelectFolder: (OfflineFolder?) -> Unit,
    onUpdateSettings: (Batch4Settings) -> Unit,
    onDeleteWatchedOffline: (List<OfflineMediaEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var netStatus by remember { mutableStateOf(Batch4Manager.detectNetworkQuality(context)) }
    var dataUsage by remember { mutableStateOf(Batch4Manager.sampleDataUsage()) }
    var trimOpen by remember { mutableStateOf(false) }
    var trimTargetId by remember(offlineItems) { mutableStateOf(offlineItems.firstOrNull()?.id.orEmpty()) }
    var trimStartDraft by remember { mutableStateOf("0") }
    var trimEndDraft by remember { mutableStateOf("15") }
    var trimRequest by remember { mutableStateOf<Triple<Long, OfflineMediaEntity, Pair<Int, Int>>?>(null) }
    var isTrimming by remember { mutableStateOf(false) }
    var trimFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(3000L)
            netStatus = Batch4Manager.detectNetworkQuality(context)
            dataUsage = Batch4Manager.sampleDataUsage()
        }
    }

    LaunchedEffect(trimRequest) {
        val req = trimRequest ?: return@LaunchedEffect
        isTrimming = true
        trimFeedback = null
        val res = withContext(Dispatchers.IO) {
            Batch4Manager.trimLocalMediaClip(context, req.second, req.third.first, req.third.second)
        }
        isTrimming = false
        trimFeedback = res.fold(
            onSuccess = { it },
            onFailure = { it.message ?: "Clip trimming failed." }
        )
    }

    val scope = rememberCoroutineScope()
    var cacheRefreshTick by remember { mutableStateOf(0) }
    var cacheFeedback by remember { mutableStateOf<String?>(null) }

    val storageSummary = remember(offlineItems, watchedIds, cacheRefreshTick) {
        Batch4Manager.inspectStorage(context, offlineItems, watchedIds)
    }
    val folderCounts = remember(offlineItems) {
        val map = mutableMapOf<OfflineFolder, Int>()
        OfflineFolder.entries.forEach { map[it] = 0 }
        offlineItems.forEach { item ->
            val f = Batch4Manager.classifyOfflineFolder(item.title, item.channel)
            map[f] = (map[f] ?: 0) + 1
        }
        map
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("b4_storage_section")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // #36 Auto Quality by Network & #37 Live Data Meter
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = settings.autoQualityByNetwork,
                    onClick = { onUpdateSettings(settings.copy(autoQualityByNetwork = !settings.autoQualityByNetwork)) },
                    label = {
                        Text(
                            if (settings.autoQualityByNetwork) "Auto Net: ${netStatus.recommendedQuality} (${netStatus.label})"
                            else "Auto Net: OFF"
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b4_auto_net_chip")
                )
                FilterChip(
                    selected = false,
                    onClick = { dataUsage = Batch4Manager.sampleDataUsage() },
                    label = {
                        Text(
                            "↓ ${MediaApiClient.formatSize(dataUsage.totalRxBytes)} • ↑ ${MediaApiClient.formatSize(dataUsage.totalTxBytes)} (${MediaApiClient.formatSize(dataUsage.totalSpeedBytesPerSec)}/s)"
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b4_data_meter_chip")
                )
            }

            // #40 Concurrent Download Limiter & #39 Smart Storage Manager
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Max Parallel:",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                listOf(1, 2, 3).forEach { limit ->
                    FilterChip(
                        selected = settings.maxConcurrentDownloads == limit,
                        onClick = { onUpdateSettings(settings.copy(maxConcurrentDownloads = limit)) },
                        label = { Text("$limit") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b4_dl_limit_$limit")
                    )
                }
            }

            val deviceUsedRatio = if (storageSummary.totalDeviceBytes > 0L) {
                (storageSummary.usedDeviceBytes.toFloat() / storageSummary.totalDeviceBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Offline ${MediaApiClient.formatSize(storageSummary.offlineBytes)} • Cache ${MediaApiClient.formatSize(storageSummary.cacheBytes)} • Free ${MediaApiClient.formatSize(storageSummary.freeDeviceBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (storageSummary.totalDeviceBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { deviceUsedRatio },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (storageSummary.cacheBytes > 0L) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val freed = withContext(Dispatchers.IO) {
                                        Batch4Manager.clearAppCache(context)
                                    }
                                    cacheRefreshTick++
                                    cacheFeedback = "Cleared ${MediaApiClient.formatSize(freed)} cache."
                                }
                            },
                            label = { Text("Clear Cache (${MediaApiClient.formatSize(storageSummary.cacheBytes)})") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b4_clear_cache_chip")
                        )
                    }
                    if (storageSummary.watchedEntities.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = { onDeleteWatchedOffline(storageSummary.watchedEntities) },
                            label = { Text("Clear Watched (${storageSummary.watchedEntities.size})") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b4_delete_watched_chip")
                        )
                    }
                }
                if (!cacheFeedback.isNullOrBlank()) {
                    Text(
                        text = cacheFeedback!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // #38 Auto-Sorted Offline Folders + #41 Clip Trimmer Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                FilterChip(
                    selected = selectedFolder == null,
                    onClick = { onSelectFolder(null) },
                    label = { Text("All (${offlineItems.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                OfflineFolder.entries.forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { onSelectFolder(folder) },
                        label = { Text("${folder.label} (${folderCounts[folder] ?: 0})") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b4_folder_${folder.name.lowercase()}")
                    )
                }
                if (offlineItems.isNotEmpty()) {
                    FilterChip(
                        selected = trimOpen,
                        onClick = { trimOpen = !trimOpen },
                        label = { Text("Clip Trimmer") },
                        leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b4_trim_toggle_chip")
                    )
                }
            }

            // #41 Local Video / MP3 Clip Trimmer
            if (trimOpen && offlineItems.isNotEmpty()) {
                val activeTarget = offlineItems.firstOrNull { it.id == trimTargetId } ?: offlineItems.first()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        offlineItems.take(10).forEach { entity ->
                            FilterChip(
                                selected = activeTarget.id == entity.id,
                                onClick = { trimTargetId = entity.id },
                                label = { Text(entity.title.take(20)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = trimStartDraft,
                            onValueChange = { trimStartDraft = it.filter(Char::isDigit).take(5) },
                            label = { Text("Start (s)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = trimEndDraft,
                            onValueChange = { trimEndDraft = it.filter(Char::isDigit).take(5) },
                            label = { Text("End (s)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !isTrimming,
                            onClick = {
                                val s = trimStartDraft.toIntOrNull() ?: 0
                                val e = trimEndDraft.toIntOrNull() ?: 15
                                trimRequest = Triple(System.nanoTime(), activeTarget, s to e)
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("b4_trim_run_btn")
                        ) {
                            Text(if (isTrimming) "Trim..." else "Trim")
                        }
                    }
                    if (!trimFeedback.isNullOrBlank()) {
                        Text(
                            text = trimFeedback!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("b4_trim_feedback")
                        )
                    }
                }
            }
        }
    }
}
