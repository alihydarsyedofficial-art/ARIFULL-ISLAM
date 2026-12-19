package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaApiClient
import kotlinx.coroutines.launch

const val CLOUDFLARE_ONE_CLICK_DEPLOY_URL =
    "https://deploy.workers.cloudflare.com/?url=https://github.com/alihydarsyedofficial-art/TRICK-A4IF/tree/main/cloudflare-worker"
const val CLOUDFLARE_DASHBOARD_WORKERS_URL =
    "https://dash.cloudflare.com/?to=/:account/workers-and-pages"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudflareEdgeManagerCard(
    mediaApiClient: MediaApiClient,
    cloudflareWorkerUrl: String,
    cloudflareEnabled: Boolean,
    cloudflareBackupWorkerUrls: List<String>,
    onCloudflareConfigChange: ((url: String, enabled: Boolean, backupUrls: List<String>) -> Unit)?,
    onHealthUpdated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cfUrlDraft by remember(cloudflareWorkerUrl) { mutableStateOf(cloudflareWorkerUrl) }
    var cfEnabledDraft by remember(cloudflareEnabled) { mutableStateOf(cloudflareEnabled) }
    var cfBackupsDraft by remember(cloudflareBackupWorkerUrls) { mutableStateOf(cloudflareBackupWorkerUrls) }
    var backupInput by remember { mutableStateOf("") }
    var guideExpanded by remember(cloudflareWorkerUrl) { mutableStateOf(cloudflareWorkerUrl.isBlank()) }
    var cfProbingAll by remember { mutableStateOf(false) }
    var probingSingleUrl by remember { mutableStateOf<String?>(null) }
    var cfFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val probeResults = remember { mutableStateMapOf<String, MediaApiClient.CloudflareWorkerProbeResult>() }

    androidx.compose.runtime.LaunchedEffect(cloudflareWorkerUrl, cloudflareEnabled, cloudflareBackupWorkerUrls) {
        val cleanPrimary = MediaApiClient.sanitizeCloudflareWorkerUrl(cloudflareWorkerUrl)
        val urlsToCheck = buildList {
            if (cleanPrimary.isNotBlank()) add(cleanPrimary)
            cloudflareBackupWorkerUrls.forEach { raw ->
                val clean = MediaApiClient.sanitizeCloudflareWorkerUrl(raw)
                if (clean.isNotBlank() && none { it.equals(clean, ignoreCase = true) }) add(clean)
            }
        }
        if (cloudflareEnabled && urlsToCheck.isNotEmpty() && urlsToCheck.any { it !in probeResults }) {
            cfProbingAll = true
            val results = mediaApiClient.probeAllCloudflareWorkers(urlsToCheck)
            results.forEach { r ->
                val key = MediaApiClient.sanitizeCloudflareWorkerUrl(r.url).ifBlank { r.url }
                probeResults[key] = r
            }
            cfProbingAll = false
            val online = results.filter { it.ok }
            val fastest = online.minByOrNull { it.latencyMs }
            cfFeedback = if (online.isNotEmpty()) {
                val popTag = fastest?.colo?.takeIf { it.isNotBlank() }?.let { " • POP $it" }.orEmpty()
                true to "${online.size}/${results.size} Worker(s) Online • Fastest ${fastest?.latencyMs}ms$popTag"
            } else {
                false to (results.firstOrNull()?.message ?: "Cloudflare Worker unreachable")
            }
        }
    }

    fun openExternalUrl(targetUrl: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            cfFeedback = false to "Unable to open browser: ${it.message.orEmpty().take(60)}"
        }
    }

    fun readClipboardUrl(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
        return MediaApiClient.sanitizeCloudflareWorkerUrl(raw)
    }

    fun commitPool(primaryRaw: String, enabled: Boolean, backupsRaw: List<String>, message: String? = null) {
        val cleanPrimary = MediaApiClient.sanitizeCloudflareWorkerUrl(primaryRaw)
        val cleanBackups = backupsRaw
            .map { MediaApiClient.sanitizeCloudflareWorkerUrl(it) }
            .filter { it.isNotBlank() && !it.equals(cleanPrimary, ignoreCase = true) }
            .distinct()
            .take(5)
        val effectiveEnabled = enabled && (cleanPrimary.isNotBlank() || cleanBackups.isNotEmpty())
        cfUrlDraft = cleanPrimary
        cfBackupsDraft = cleanBackups
        cfEnabledDraft = effectiveEnabled
        mediaApiClient.configureCloudflareEdge(cleanPrimary, effectiveEnabled, cleanBackups)
        onCloudflareConfigChange?.invoke(cleanPrimary, effectiveEnabled, cleanBackups)
        if (!message.isNullOrBlank()) {
            cfFeedback = true to message
        }
    }

    val totalWorkers = (if (MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft).isNotBlank()) 1 else 0) +
        cfBackupsDraft.size
    val dailyCapacityK = totalWorkers * 100

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (cfEnabledDraft) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        tonalElevation = if (cfEnabledDraft) 2.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (cfEnabledDraft) MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Pool Capacity Pill + Master Switch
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
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.cf_edge_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (totalWorkers > 0) {
                                "$totalWorkers worker${if (totalWorkers > 1) "s" else ""} • up to ${dailyCapacityK}k free req/day"
                            } else {
                                "Not connected yet • 100k free req/day per Worker"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = cfEnabledDraft,
                    onCheckedChange = { checked ->
                        val clean = MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft)
                        if (checked && clean.isBlank() && cfBackupsDraft.isEmpty()) {
                            cfFeedback = false to "Deploy or paste a valid https:// Worker URL first."
                        } else {
                            commitPool(
                                primaryRaw = cfUrlDraft,
                                enabled = checked,
                                backupsRaw = cfBackupsDraft,
                                message = if (checked) {
                                    "Cloudflare Edge Relay active ($totalWorkers node${if (totalWorkers > 1) "s" else ""})."
                                } else {
                                    "Cloudflare Edge Relay paused."
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("admin_cloudflare_toggle")
                )
            }

            // 1-Click Deploy CTA + Permission Guide Toggle
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { openExternalUrl(CLOUDFLARE_ONE_CLICK_DEPLOY_URL) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_cloudflare_deploy_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cf_edge_deploy_btn),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { guideExpanded = !guideExpanded },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_cloudflare_guide_toggle")
                ) {
                    Icon(
                        imageVector = if (guideExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(R.string.cd_cf_toggle_guide),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.cf_edge_guide_title),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            // Expandable Step-by-Step Permission & Deploy Guide (Bangla + English)
            AnimatedVisibility(
                visible = guideExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Cloudflare 1-Click Permission Guide (60 Seconds)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "1. উপরের 'Deploy to Cloudflare (1-Click)' বাটনে ট্যাপ করুন।\n" +
                                "2. Cloudflare-এ লগইন করে GitHub ও Worker পারমিশন Allow করুন এবং Deploy চাপুন।\n" +
                                "3. ডিপ্লয় শেষে পাওয়া https://...workers.dev লিংকটি কপি করুন।\n" +
                                "4. নিচের বক্সে Paste করুন, 'Test All Workers' দিয়ে স্পিড চেক করুন এবং নিচের 'Publish' বাটনে চাপুন — সাথে সাথে Android ও Web সবার জন্য চালু হয়ে যাবে!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { openExternalUrl(CLOUDFLARE_DASHBOARD_WORKERS_URL) },
                                modifier = Modifier.testTag("admin_cloudflare_dashboard_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.cf_edge_dashboard_btn),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            // Primary Worker URL Input with Clipboard Paste
            OutlinedTextField(
                value = cfUrlDraft,
                onValueChange = { cfUrlDraft = it },
                label = { Text(stringResource(R.string.cf_edge_primary_label)) },
                placeholder = { Text("https://trick-a4if-edge.yourname.workers.dev") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val pasted = readClipboardUrl()
                            if (pasted.isNotBlank()) {
                                cfUrlDraft = pasted
                                commitPool(
                                    primaryRaw = pasted,
                                    enabled = true,
                                    backupsRaw = cfBackupsDraft,
                                    message = "Pasted & connected primary Worker! Tap Test All Workers to check latency."
                                )
                            } else {
                                cfFeedback = false to "Clipboard does not contain a valid public https:// Worker URL."
                            }
                        },
                        modifier = Modifier.testTag("admin_cloudflare_paste_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = stringResource(R.string.cd_cf_paste_url)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_cloudflare_url_input")
            )

            // Primary Probe Telemetry Chip (if probed)
            val cleanPrimaryKey = MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft)
            probeResults[cleanPrimaryKey]?.let { res ->
                WorkerProbeStatusBanner(roleLabel = "Primary", result = res)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Multi-Worker Failover Pool (up to 5 free backup Workers)
            Text(
                text = "Backup Free Workers • Automatic Failover (${cfBackupsDraft.size}/5)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Add extra free Workers so playback automatically switches if one hits 100k/day quota (HTTP 429) or slows down.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = backupInput,
                    onValueChange = { backupInput = it },
                    label = { Text(stringResource(R.string.cf_edge_backup_label)) },
                    placeholder = { Text("https://trick-a4if-edge-2.yourname.workers.dev") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_cloudflare_backup_input")
                )
                FilledTonalButton(
                    enabled = cfBackupsDraft.size < 5 && backupInput.isNotBlank(),
                    onClick = {
                        val cleanBackup = MediaApiClient.sanitizeCloudflareWorkerUrl(backupInput)
                        val cleanPrimary = MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft)
                        when {
                            cleanBackup.isBlank() -> {
                                cfFeedback = false to "Backup Worker URL must be a valid public https:// endpoint."
                            }
                            cleanBackup.equals(cleanPrimary, ignoreCase = true) ||
                                cfBackupsDraft.any { it.equals(cleanBackup, ignoreCase = true) } -> {
                                cfFeedback = false to "This Worker URL is already in your edge pool."
                            }
                            else -> {
                                val nextBackups = (cfBackupsDraft + cleanBackup).take(5)
                                backupInput = ""
                                commitPool(
                                    primaryRaw = cfUrlDraft,
                                    enabled = cfEnabledDraft || cleanPrimary.isNotBlank(),
                                    backupsRaw = nextBackups,
                                    message = "Added Backup #${nextBackups.size} to failover pool."
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_cloudflare_add_backup_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.cf_edge_add_backup), style = MaterialTheme.typography.labelSmall)
                }
            }

            if (cfBackupsDraft.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cfBackupsDraft.forEachIndexed { idx, backupUrl ->
                        val hostOnly = backupUrl.removePrefix("https://").substringBefore('/')
                        val res = probeResults[backupUrl]
                        val isProbingThis = probingSingleUrl == backupUrl
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Backup #${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = hostOnly,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            enabled = !isProbingThis && !cfProbingAll,
                                            onClick = {
                                                probingSingleUrl = backupUrl
                                                scope.launch {
                                                    val out = mediaApiClient.probeCloudflareWorkerDetailed(backupUrl)
                                                    probeResults[backupUrl] = out
                                                    probingSingleUrl = null
                                                    onHealthUpdated()
                                                }
                                            },
                                            modifier = Modifier.testTag("admin_cloudflare_test_backup_$idx")
                                        ) {
                                            if (isProbingThis) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.Speed,
                                                    contentDescription = stringResource(R.string.cd_cf_test_worker),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val prevPrimary = MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft)
                                                val remaining = cfBackupsDraft.filterNot { it.equals(backupUrl, ignoreCase = true) }
                                                val updatedBackups = if (prevPrimary.isNotBlank()) {
                                                    (listOf(prevPrimary) + remaining).distinct().take(5)
                                                } else {
                                                    remaining
                                                }
                                                commitPool(
                                                    primaryRaw = backupUrl,
                                                    enabled = true,
                                                    backupsRaw = updatedBackups,
                                                    message = "Promoted $hostOnly to Primary Worker."
                                                )
                                            },
                                            modifier = Modifier.testTag("admin_cloudflare_promote_backup_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowUpward,
                                                contentDescription = stringResource(R.string.cd_cf_promote_worker),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val nextBackups = cfBackupsDraft.filterNot { it.equals(backupUrl, ignoreCase = true) }
                                                probeResults.remove(backupUrl)
                                                commitPool(
                                                    primaryRaw = cfUrlDraft,
                                                    enabled = cfEnabledDraft,
                                                    backupsRaw = nextBackups,
                                                    message = "Removed backup worker $hostOnly."
                                                )
                                            },
                                            modifier = Modifier.testTag("admin_cloudflare_remove_backup_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_cf_remove_worker),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (res != null) {
                                    WorkerProbeStatusBanner(roleLabel = "Backup #${idx + 1}", result = res)
                                }
                            }
                        }
                    }
                }
            }

            // Action Bar: Apply Pool & Test All Workers
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        val clean = MediaApiClient.sanitizeCloudflareWorkerUrl(cfUrlDraft)
                        if (cfUrlDraft.isNotBlank() && clean.isBlank()) {
                            cfFeedback = false to "Primary Worker URL must be a valid public https:// endpoint."
                        } else {
                            val nextEnabled = (clean.isNotBlank() || cfBackupsDraft.isNotEmpty()) &&
                                (cfEnabledDraft || cfUrlDraft.isNotBlank())
                            commitPool(
                                primaryRaw = clean,
                                enabled = nextEnabled,
                                backupsRaw = cfBackupsDraft,
                                message = if (nextEnabled) {
                                    "Applied ${totalWorkers.coerceAtLeast(1)} Worker(s) to draft. Tap Publish to sync Android & Web."
                                } else {
                                    "Cleared Cloudflare Edge configuration."
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_cloudflare_apply_btn")
                ) {
                    Text(stringResource(R.string.cf_edge_apply), style = MaterialTheme.typography.labelMedium)
                }

                Button(
                    enabled = !cfProbingAll && (cfUrlDraft.isNotBlank() || cfBackupsDraft.isNotEmpty()),
                    onClick = {
                        val urlsToTest = buildList {
                            val p = cfUrlDraft.trim()
                            if (p.isNotBlank()) add(p)
                            addAll(cfBackupsDraft)
                        }.distinct()
                        cfProbingAll = true
                        cfFeedback = null
                        scope.launch {
                            val results = mediaApiClient.probeAllCloudflareWorkers(urlsToTest)
                            results.forEach { r ->
                                val key = MediaApiClient.sanitizeCloudflareWorkerUrl(r.url).ifBlank { r.url }
                                probeResults[key] = r
                            }
                            cfProbingAll = false
                            val online = results.filter { it.ok }
                            val fastest = online.minByOrNull { it.latencyMs }
                            cfFeedback = if (online.isNotEmpty()) {
                                val popTag = fastest?.colo?.takeIf { it.isNotBlank() }?.let { " • POP $it" }.orEmpty()
                                true to "${online.size}/${results.size} Worker(s) Online • Fastest ${fastest?.latencyMs}ms$popTag"
                            } else {
                                false to (results.firstOrNull()?.message ?: "All Cloudflare Workers failed probe.")
                            }
                            onHealthUpdated()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_cloudflare_probe_btn")
                ) {
                    if (cfProbingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.cf_edge_testing), style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.cf_edge_test_all), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            cfFeedback?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (ok) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ok) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkerProbeStatusBanner(
    roleLabel: String,
    result: MediaApiClient.CloudflareWorkerProbeResult
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = if (result.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (result.ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "$roleLabel: ${result.message}" +
                if (!result.ok && result.latencyMs > 0L) " (${result.latencyMs}ms)" else "",
            style = MaterialTheme.typography.labelSmall,
            color = if (result.ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
