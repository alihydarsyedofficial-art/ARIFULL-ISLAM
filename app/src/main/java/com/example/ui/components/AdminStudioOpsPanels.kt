package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiAssistantClient
import com.example.data.FreeAiReply
import com.example.data.MediaApiClient
import com.example.data.MirrorHealthSnapshot
import com.example.data.YouTubeCookieHealthStatus
import com.example.firebase.AdminConfigBackupSnapshot
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AppControllerConfig
import com.example.firebase.PlatformControlConfig
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Build
import com.example.security.AdminFeatureProbeStatus
import com.example.security.AdminLiveDebugReport
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS_ADMIN_FREE_AI_KEYS = "trick_a4if_admin_free_ai_keys"
private const val KEY_GEMINI = "gemini_free_key"
private const val KEY_GROQ = "groq_free_key"
private const val KEY_OPENROUTER = "openrouter_free_key"

/**
 * Live Mirror Health & Stream Diagnostics Monitor for the hidden TRICK A4IF Admin Studio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminHealthMirrorsSection(
    mediaApiClient: MediaApiClient,
    aiAssistantClient: AiAssistantClient? = null,
    cloudflareWorkerUrl: String = mediaApiClient.cloudflareWorkerUrl,
    cloudflareEnabled: Boolean = mediaApiClient.cloudflareEnabled,
    cloudflareBackupWorkerUrls: List<String> = mediaApiClient.cloudflareBackupWorkerUrls,
    onCloudflareConfigChange: ((url: String, enabled: Boolean, backupUrls: List<String>) -> Unit)? = null,
    liveDebugReport: AdminLiveDebugReport? = null,
    isDebugRunning: Boolean = false,
    onRunLiveDebug: () -> Unit = {},
    onFixFeatureIssue: (issueId: String) -> Unit = {},
    onAutoFixAllIssues: () -> Unit = {},
    onFixMirror: (mirrorKey: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var snapshots by remember { mutableStateOf<List<MirrorHealthSnapshot>>(emptyList()) }
    var lastRefreshedAt by remember { mutableStateOf("") }
    var cookieHealth by remember { mutableStateOf(YouTubeCookieHealthStatus()) }
    var aiDiagNotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var aiDiagLoadingId by remember { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }
    val adminScope = rememberCoroutineScope()

    fun copyToClipboard(label: String, text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedNotice = label
    }

    fun buildBanglaFallbackDiagnostic(
        featureName: String,
        sourceModule: String,
        statusLabel: String,
        summary: String,
        errorDetail: String,
        canAutoFix: Boolean
    ): String {
        val reason = when {
            sourceModule.contains("EndpointsConfig", ignoreCase = true) ||
                errorDetail.contains("worker", ignoreCase = true) ||
                errorDetail.contains("firestore", ignoreCase = true) ->
                "এটি ক্লাউড/কনফিগ সংক্রান্ত সমস্যা। Firestore-এর app_config/endpoints ডকুমেন্টে activeWorkerUrl খালি বা অ্যাক্সেসযোগ্য নয়।"
            sourceModule.contains("MediaApi", ignoreCase = true) ||
                errorDetail.contains("bot", ignoreCase = true) ||
                errorDetail.contains("403", ignoreCase = true) ||
                errorDetail.contains("stream", ignoreCase = true) ->
                "YouTube/মিরর রুট সাময়িকভাবে ব্লক বা রেট-লিমিটেড হতে পারে, তাই অ্যাপে অটো-ফিক্স করলে নেটওয়ার্ক কুলডাউন রিসেট হয় কিন্তু আপস্ট্রিম ব্লক দূর নাও হতে পারে।"
            errorDetail.contains("tflite", ignoreCase = true) ||
                errorDetail.contains("mediapipe", ignoreCase = true) ->
                "APK-এর ভেতরের মডেল ফাইল (.tflite) বা MediaPipe SDK রিসোর্স মিসিং; এটি রানটাইমে ফিক্স করা যায় না, ফাইল চেক করে পুনরায় বিল্ড করতে হবে।"
            sourceModule.contains("AdminController", ignoreCase = true) ||
                errorDetail.contains("sign-in", ignoreCase = true) ||
                errorDetail.contains("auth", ignoreCase = true) ->
                "Master Admin Google Sign-In সেশন যাচাই হয়নি বা মেয়াদোত্তীর্ণ হয়েছে।"
            else ->
                if (canAutoFix) "লোকাল রিসেট চালানোর পরেও রিসোর্স/নেটওয়ার্ক সাড়া দিচ্ছে না।"
                else "এটি রানটাইমে স্বয়ংক্রিয়ভাবে ফিক্স করা যায় না — নিচের ফাইলে ম্যানুয়ালি যাচাই করতে হবে।"
        }
        return buildString {
            appendLine("ফিচার: $featureName ($statusLabel)")
            appendLine("ফাইল/মডিউল: $sourceModule")
            appendLine("সমস্যা: $summary")
            if (errorDetail.isNotBlank()) appendLine("এরর ডিটেইল: $errorDetail")
            appendLine("কারণ: $reason")
            appendLine("করণীয়: $sourceModule ফাইলটি ওপেন করে উপরের এরর অংশটি যাচাই করুন।")
        }.trim()
    }

    fun reloadHealth() {
        snapshots = mediaApiClient.getMirrorHealthSnapshots()
        lastRefreshedAt = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        adminScope.launch {
            cookieHealth = mediaApiClient.fetchYouTubeCookieHealthStatus()
        }
    }

    LaunchedEffect(mediaApiClient, liveDebugReport) {
        reloadHealth()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Live Mirror Health & Stream Diagnostics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Real-time Innertube, Piped, Invidious & MP3 stream telemetry" +
                        if (lastRefreshedAt.isNotBlank()) " • Updated $lastRefreshedAt" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = { reloadHealth() },
                modifier = Modifier.testTag("admin_refresh_mirrors_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Cloudflare Edge relay runs silently in background when configured; UI card is intentionally hidden.

        // YouTube Cookie Auth Health Indicator (safe boolean server secret status only)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
                cookieHealth.expired -> MaterialTheme.colorScheme.tertiaryContainer
                cookieHealth.authReady -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_cookie_health_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "YouTube Cookie Auth",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        cookieHealth.expired -> "Expired • Refresh Secret"
                        cookieHealth.authReady -> "Active • SAPISIDHASH Ready"
                        cookieHealth.configured -> "Configured (Consent)"
                        cookieHealth.reachable -> "Not Configured"
                        else -> "Checking…"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        cookieHealth.expired -> MaterialTheme.colorScheme.onTertiaryContainer
                        cookieHealth.authReady -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        // Live Feature & Code Debugger with 1-Tap Direct Remediation
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    RoundedCornerShape(14.dp)
                )
                .testTag("admin_live_debugger_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live Feature & Code Debugger",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = liveDebugReport?.summaryText
                                ?: "Run live internet & runtime probes to pinpoint exact failing modules and fix issues directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isDebugRunning,
                        onClick = onRunLiveDebug,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_run_live_debug_btn")
                    ) {
                        if (isDebugRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Probing…", style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(Icons.Filled.MonitorHeart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Live Debug Probe", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    val hasFixableIssues = liveDebugReport?.items?.any {
                        it.status != AdminFeatureProbeStatus.PASS && it.canAutoFix
                    } == true
                    if (hasFixableIssues) {
                        OutlinedButton(
                            enabled = !isDebugRunning,
                            onClick = onAutoFixAllIssues,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_auto_fix_all_btn")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Auto-Fix All", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    val nonPassItems = liveDebugReport?.items?.filter {
                        it.status != AdminFeatureProbeStatus.PASS
                    }.orEmpty()
                    if (nonPassItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val fullReport = buildString {
                                    appendLine("TRICK A4IF TUBE — Admin Live Debug রিপোর্ট (${nonPassItems.size}টি সমস্যা)")
                                    nonPassItems.forEachIndexed { idx, d ->
                                        appendLine()
                                        appendLine("${idx + 1}. ${d.featureName} [${d.status.label}]")
                                        appendLine("   ফাইল/মডিউল: ${d.sourceModule}")
                                        appendLine("   সারাংশ: ${d.summary}")
                                        if (d.errorDetail.isNotBlank()) appendLine("   এরর: ${d.errorDetail}")
                                        val note = aiDiagNotes[d.id]
                                        if (!note.isNullOrBlank()) {
                                            appendLine("   বাংলা ডায়াগনস্টিক:")
                                            note.lines().forEach { line -> appendLine("   $line") }
                                        }
                                    }
                                }
                                copyToClipboard("সব সমস্যার রিপোর্ট কপি হয়েছে!", fullReport)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_copy_all_issues_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy All (বাংলা)", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (!copiedNotice.isNullOrBlank()) {
                    Text(
                        text = copiedNotice.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (liveDebugReport != null) {
                    liveDebugReport.items.forEach { diag ->
                        val badgeColor = when (diag.status) {
                            AdminFeatureProbeStatus.PASS -> MaterialTheme.colorScheme.secondaryContainer
                            AdminFeatureProbeStatus.WARN -> MaterialTheme.colorScheme.tertiaryContainer
                            AdminFeatureProbeStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                        }
                        val badgeTextColor = when (diag.status) {
                            AdminFeatureProbeStatus.PASS -> MaterialTheme.colorScheme.onSecondaryContainer
                            AdminFeatureProbeStatus.WARN -> MaterialTheme.colorScheme.onTertiaryContainer
                            AdminFeatureProbeStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    badgeColor.copy(alpha = 0.7f),
                                    RoundedCornerShape(10.dp)
                                )
                                .testTag("admin_debug_item_${diag.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = diag.featureName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = diag.sourceModule,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(999.dp), color = badgeColor) {
                                        Text(
                                            text = diag.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeTextColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = diag.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (diag.errorDetail.isNotBlank()) {
                                    Text(
                                        text = diag.errorDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (diag.status != AdminFeatureProbeStatus.PASS) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (diag.canAutoFix) {
                                            Button(
                                                enabled = !isDebugRunning,
                                                onClick = { onFixFeatureIssue(diag.id) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_fix_issue_${diag.id}")
                                            ) {
                                                Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(diag.fixActionLabel, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        OutlinedButton(
                                            enabled = aiDiagLoadingId != diag.id,
                                            onClick = {
                                                aiDiagLoadingId = diag.id
                                                adminScope.launch {
                                                    val fallback = buildBanglaFallbackDiagnostic(
                                                        featureName = diag.featureName,
                                                        sourceModule = diag.sourceModule,
                                                        statusLabel = diag.status.label,
                                                        summary = diag.summary,
                                                        errorDetail = diag.errorDetail,
                                                        canAutoFix = diag.canAutoFix
                                                    )
                                                    val resultText = if (aiAssistantClient != null) {
                                                        val prompt = """
                                                            তুমি একজন Android/Web সিনিয়র ইঞ্জিনিয়ার। নিচের হেলথ চেক এররটি বিশ্লেষণ করে সংক্ষেপে ৩-৪ লাইনে শুধুমাত্র বাংলায় বলো:
                                                            ১) কেন লাইভ অটো-ফিক্স হচ্ছে না বা মূল কারণ কী
                                                            ২) ঠিক কোন ফাইল/মডিউলে (${diag.sourceModule}) কী পরিবর্তন করতে হবে।
                                                            তথ্য:
                                                            Feature: ${diag.featureName}
                                                            Status: ${diag.status.label}
                                                            Module: ${diag.sourceModule}
                                                            Summary: ${diag.summary}
                                                            Error: ${diag.errorDetail}
                                                            AutoFixable: ${diag.canAutoFix}
                                                        """.trimIndent()
                                                        val res = aiAssistantClient.askFreeAi(
                                                            prompt = prompt,
                                                            systemPrompt = "Always reply strictly in concise Bengali (বাংলা) with exact file/module names kept in English."
                                                        )
                                                        res.getOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
                                                            ?: "$fallback\n\n(নোট: লাইভ AI এই মুহূর্তে পৌঁছানো যায়নি, তাই লোকাল বাংলা ডায়াগনস্টিক দেখানো হলো।)"
                                                    } else {
                                                        fallback
                                                    }
                                                    aiDiagNotes = aiDiagNotes + (diag.id to resultText)
                                                    aiDiagLoadingId = null
                                                }
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_ai_diagnose_${diag.id}")
                                        ) {
                                            if (aiDiagLoadingId == diag.id) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("বিশ্লেষণ হচ্ছে…", style = MaterialTheme.typography.labelMedium)
                                            } else {
                                                Icon(Icons.Filled.MonitorHeart, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("AI Diagnose (বাংলা)", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val body = aiDiagNotes[diag.id] ?: buildBanglaFallbackDiagnostic(
                                                    featureName = diag.featureName,
                                                    sourceModule = diag.sourceModule,
                                                    statusLabel = diag.status.label,
                                                    summary = diag.summary,
                                                    errorDetail = diag.errorDetail,
                                                    canAutoFix = diag.canAutoFix
                                                )
                                                copyToClipboard("${diag.featureName} রিপোর্ট কপি হয়েছে!", body)
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_copy_issue_${diag.id}")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Copy", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    val aiNote = aiDiagNotes[diag.id]
                                    if (!aiNote.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        ) {
                                            Text(
                                                text = aiNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Mirror Health Grid / List
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MonitorHeart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Upstream Mirror Endpoints (${snapshots.size} tracked)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (snapshots.isEmpty()) {
                    Text(
                        text = "No upstream mirror calls recorded in this session yet. Browse a feed or play MP3/MP4 to populate real latency and health metrics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    snapshots.take(12).forEach { snap ->
                        val isHealthy = snap.lastStatus != "fail" && (snap.failCount == 0 || snap.okCount >= snap.failCount)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    if (isHealthy) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isHealthy) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = if (isHealthy) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${snap.category}: ${snap.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "OK: ${snap.okCount} • Fail: ${snap.failCount} • Latency: ${snap.lastLatencyMs}ms • ${snap.lastStatus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isHealthy) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = if (isHealthy) "HEALTHY" else "DEGRADED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isHealthy) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (!isHealthy || snap.coolingDown) {
                                OutlinedButton(
                                    enabled = !isDebugRunning,
                                    onClick = {
                                        onFixMirror(snap.name)
                                        reloadHealth()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_fix_mirror_${snap.name}")
                                ) {
                                    Text("Fix", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 6-Source Free AI Support Studio inside the hidden TRICK A4IF Admin Panel:
 * Zero-key Firebase AI Logic + Pollinations fallbacks + optional Gemini / Groq / OpenRouter keys.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminFreeAiSupportSection(
    aiClient: AiAssistantClient,
    mediaApiClient: MediaApiClient,
    draft: AppControllerConfig,
    onApplyAnnouncement: (title: String, body: String) -> Unit,
    onApplyWelcomeBanner: (message: String) -> Unit,
    onUpdateTrainingNotes: (String) -> Unit = {},
    onSaveTrainingNotes: (String) -> Unit = {},
    onUpdateDailyAiLimit: (Int) -> Unit = {},
    onSaveDailyAiLimit: (Int) -> Unit = {},
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) {
        context.getSharedPreferences(PREFS_ADMIN_FREE_AI_KEYS, Context.MODE_PRIVATE)
    }

    var geminiKey by remember { mutableStateOf(AdminKeystoreCrypto.decrypt(prefs.getString(KEY_GEMINI, "").orEmpty())) }
    var groqKey by remember { mutableStateOf(AdminKeystoreCrypto.decrypt(prefs.getString(KEY_GROQ, "").orEmpty())) }
    var openRouterKey by remember { mutableStateOf(AdminKeystoreCrypto.decrypt(prefs.getString(KEY_OPENROUTER, "").orEmpty())) }
    var showKeyPanel by remember { mutableStateOf(false) }

    var customPrompt by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var lastReply by remember { mutableStateOf<FreeAiReply?>(null) }
    var lastError by remember { mutableStateOf<String?>(null) }
    var lastTaskKind by remember { mutableStateOf("chat") }
    var statusRefreshTick by remember { mutableStateOf(0) }

    val providerStatuses = remember(geminiKey, groqKey, openRouterKey, statusRefreshTick) {
        aiClient.getFreeAiProviderStatuses(
            geminiKey = geminiKey,
            groqKey = groqKey,
            openRouterKey = openRouterKey
        )
    }

    fun runFreeAi(taskKind: String, prompt: String, systemPrompt: String) {
        if (isRunning || prompt.isBlank()) return
        isRunning = true
        lastError = null
        lastTaskKind = taskKind
        scope.launch {
            val result = aiClient.askFreeAi(
                prompt = prompt,
                systemPrompt = systemPrompt,
                geminiKey = geminiKey,
                groqKey = groqKey,
                openRouterKey = openRouterKey
            )
            isRunning = false
            statusRefreshTick++
            result.onSuccess { reply ->
                lastReply = reply
                onStatusMessage("Free AI responded via ${reply.provider} / ${reply.model} (${reply.latencyMs}ms).")
            }.onFailure { err ->
                lastError = err.message ?: "All free AI providers are temporarily busy. Please retry."
                onStatusMessage(lastError.orEmpty())
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TRICK A4IF Managed AI Engine",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Built-in AI routing across Google Firebase AI (Gemini 2.5) and backend failover pools — no manual API key required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = { showKeyPanel = !showKeyPanel },
                modifier = Modifier.testTag("admin_ai_toggle_keys_btn")
            ) {
                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showKeyPanel) "Hide Keys" else "Optional Keys", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Multi-Source Provider Health & Cooldown Status Badges
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            providerStatuses.filter { !it.requiresKey || it.ready }.forEach { provider ->
                val stateLabel = when {
                    provider.coolingDown -> "Cooldown ${provider.cooldownRemainingSec}s"
                    provider.requiresKey && !provider.ready -> "Optional Key"
                    provider.avgLatencyMs > 0L -> "${provider.avgLatencyMs}ms"
                    provider.requiresKey -> "Key Set"
                    else -> "Active"
                }
                val chipContainer = when {
                    provider.coolingDown -> MaterialTheme.colorScheme.tertiaryContainer
                    provider.ready -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val chipContent = when {
                    provider.coolingDown -> MaterialTheme.colorScheme.onTertiaryContainer
                    provider.ready -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = chipContainer
                ) {
                    Text(
                        text = "${if (provider.coolingDown) "⏳" else if (provider.ready) "●" else "○"} ${provider.label} ($stateLabel)",
                        style = MaterialTheme.typography.labelSmall,
                        color = chipContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (showKeyPanel) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Optional Free-Tier API Keys (Stored Locally on This Admin Device Only)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = groqKey,
                        onValueChange = { groqKey = it },
                        label = { Text("Groq Free API Key (optional, gsk_...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = openRouterKey,
                        onValueChange = { openRouterKey = it },
                        label = { Text("OpenRouter Free API Key (optional, sk-or-...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        label = { Text("Gemini Free API Key (optional, AIza...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            prefs.edit()
                                .putString(KEY_GEMINI, AdminKeystoreCrypto.encrypt(geminiKey.trim()))
                                .putString(KEY_GROQ, AdminKeystoreCrypto.encrypt(groqKey.trim()))
                                .putString(KEY_OPENROUTER, AdminKeystoreCrypto.encrypt(openRouterKey.trim()))
                                .apply()
                            showKeyPanel = false
                            onStatusMessage("Saved optional Free AI keys encrypted in Android Keystore.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Optional Keys Locally")
                    }
                }
            }
        }

        // Daily Free AI Chat Limit per User (100% Free — Admin can raise/lower/set Unlimited)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
                    RoundedCornerShape(14.dp)
                )
                .testTag("admin_daily_ai_limit_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Free AI Chat Limit (Per User)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = if (draft.dailyAiChatLimit <= 0) "Unlimited" else "${draft.dailyAiChatLimit} / day",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "100% free AI APIs only (no paid API required). Default is 5 free chats/day; adjust anytime or set 0 for Unlimited.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5 to "5/day", 10 to "10/day", 25 to "25/day", 50 to "50/day", 0 to "Unlimited").forEach { (preset, label) ->
                        val selected = draft.dailyAiChatLimit == preset
                        if (selected) {
                            Button(
                                onClick = { onUpdateDailyAiLimit(preset) },
                                modifier = Modifier.testTag("admin_ai_limit_preset_$preset")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onUpdateDailyAiLimit(preset) },
                                modifier = Modifier.testTag("admin_ai_limit_preset_$preset")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Button(
                    onClick = { onSaveDailyAiLimit(draft.dailyAiChatLimit.coerceIn(0, 500)) },
                    modifier = Modifier.testTag("admin_save_daily_ai_limit_btn")
                ) {
                    Text("Save Free Daily Limit Live", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Train TRICK A4IF AI — Persisted in Firestore /appController/config
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    RoundedCornerShape(14.dp)
                )
                .testTag("admin_train_ai_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Train TRICK A4IF AI",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${draft.customAiTrainingNotes.length} / 3000",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Add custom rules, brand identity, YouTube channel lists, tone, or facts. Injected live into AI Chat & Video Summarizer across Web and Android.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft.customAiTrainingNotes,
                    onValueChange = { onUpdateTrainingNotes(it.take(3000)) },
                    label = { Text("Custom AI Training Instructions & Knowledge") },
                    placeholder = { Text("Custom assistant instructions") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_ai_training_input")
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { onSaveTrainingNotes(draft.customAiTrainingNotes.trim().take(3000)) },
                        modifier = Modifier.testTag("admin_save_ai_training_btn")
                    ) {
                        Text("Save Training", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        enabled = !isRunning,
                        onClick = {
                            val notes = draft.customAiTrainingNotes.trim().take(3000)
                            runFreeAi(
                                taskKind = "training_test",
                                prompt = "Introduce yourself briefly and confirm how you will follow the admin's custom instructions when helping a TRICK A4IF TUBE user.",
                                systemPrompt = buildString {
                                    append("You are TRICK A4IF AI Assistant inside TRICK A4IF TUBE. ")
                                    if (notes.isNotEmpty()) {
                                        append("\n\nAdmin Custom Knowledge & Training Instructions:\n")
                                        append(notes)
                                    }
                                }
                            )
                        },
                        modifier = Modifier.testTag("admin_test_ai_training_btn")
                    ) {
                        Text("Test Trained AI", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = {
                            onUpdateTrainingNotes("")
                            onStatusMessage("Cleared AI training notes in draft. Tap Save Training or Publish to update live.")
                        },
                        modifier = Modifier.testTag("admin_clear_ai_training_btn")
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 1-Click Admin AI Action Chips
        Text(
            text = "1-Click Admin AI Copilots",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = {
                    val mirrors = mediaApiClient.getMirrorHealthSnapshots()
                    val mirrorSummary = if (mirrors.isEmpty()) {
                        "No mirror calls recorded yet in this session."
                    } else {
                        mirrors.take(8).joinToString("\n") {
                            "- ${it.category}/${it.name}: status=${it.lastStatus}, ok=${it.okCount}, fail=${it.failCount}, latency=${it.lastLatencyMs}ms"
                        }
                    }
                    val relayNote = if (mediaApiClient.getActiveCloudflareWorkerUrl().isNotBlank()) {
                        "Cloudflare Worker configured: ${mediaApiClient.getActiveCloudflareWorkerUrl()}"
                    } else {
                        "Cloudflare Worker URL not configured in app_config/endpoints."
                    }
                    runFreeAi(
                        taskKind = "diagnostics",
                        prompt = "Analyze our live Android streaming diagnostics and give 4 concise actionable recommendations:\n\nRELAY:\n$relayNote\n\nMIRRORS:\n$mirrorSummary",
                        systemPrompt = "You are a senior Android media streaming & YouTube mirror reliability engineer for TRICK A4IF. Be concise and practical."
                    )
                },
                label = { Text("AI Stream Diagnostics") },
                leadingIcon = { Icon(Icons.Filled.MonitorHeart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("admin_ai_diagnostics_chip")
            )

            AssistChip(
                onClick = {
                    runFreeAi(
                        taskKind = "announcement",
                        prompt = "Write a short, exciting push announcement banner for ${draft.appDisplayName.ifBlank { "TRICK A4IF TUBE" }} (latest version ${draft.latestVersionLabel.ifBlank { "v2.5.0" }}) highlighting endless YouTube feed, smooth background MP3 playback, and improved downloads. Format strictly as:\nTITLE: <max 45 chars>\nBODY: <max 140 chars>",
                        systemPrompt = "You are a concise product release copywriter for TRICK A4IF. Output only TITLE and BODY lines."
                    )
                },
                label = { Text("AI Announcement Writer") },
                leadingIcon = { Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("admin_ai_announcement_chip")
            )

            AssistChip(
                onClick = {
                    runFreeAi(
                        taskKind = "welcome",
                        prompt = "Write one friendly 1-sentence welcome banner (max 110 chars) for ${draft.appDisplayName.ifBlank { "TRICK A4IF TUBE" }} by TRICK A4IF. Plain text only, no quotes.",
                        systemPrompt = "You write concise app welcome banners for TRICK A4IF. Return plain text only."
                    )
                },
                label = { Text("AI Welcome Banner") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )

            AssistChip(
                onClick = {
                    runFreeAi(
                        taskKind = "rules",
                        prompt = "Suggest clean YouTube feed optimization & custom safety filter rules (Islamic Mode, Kids Safe Zone, Safe 18+, and fresh discovery keywords) for Bangla + Hindi + English audiences. Give 6 concise bullet points.",
                        systemPrompt = "You are a YouTube content safety & discovery rule strategist for TRICK A4IF."
                    )
                },
                label = { Text("AI YouTube Rule Helper") },
                leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("admin_ai_rules_chip")
            )
        }

        // Custom Free AI Prompt Input
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = customPrompt,
                onValueChange = { customPrompt = it },
                label = { Text("Ask Free AI anything (release notes, rules, debugging…)") },
                maxLines = 3,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_ai_prompt_input")
            )
            Button(
                enabled = !isRunning && customPrompt.isNotBlank(),
                onClick = {
                    val q = customPrompt.trim()
                    runFreeAi(
                        taskKind = "chat",
                        prompt = q,
                        systemPrompt = "You are TRICK A4IF Admin Studio AI Support. Give concise, practical, accurate guidance."
                    )
                },
                modifier = Modifier.testTag("admin_ai_send_btn")
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Filled.Send, contentDescription = "Send to Free AI", modifier = Modifier.size(16.dp))
                }
            }
        }

        if (!lastError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = lastError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        lastReply?.let { reply ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        RoundedCornerShape(14.dp)
                    )
                    .testTag("admin_ai_reply_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Answered by ${reply.provider} (${reply.model}) • ${reply.latencyMs}ms",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("TRICK_A4IF_AI_Reply", reply.text))
                                onStatusMessage("Copied AI output to clipboard.")
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy AI reply", modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = reply.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (lastTaskKind == "announcement") {
                        Button(
                            onClick = {
                                val lines = reply.text.lines().map { it.trim() }.filter { it.isNotBlank() }
                                val title = lines.firstOrNull { it.startsWith("TITLE:", ignoreCase = true) }
                                    ?.substringAfter(":")?.trim()
                                    ?: lines.firstOrNull().orEmpty().take(48)
                                val body = lines.firstOrNull { it.startsWith("BODY:", ignoreCase = true) }
                                    ?.substringAfter(":")?.trim()
                                    ?: lines.drop(1).joinToString(" ").ifBlank { reply.text.take(140) }
                                onApplyAnnouncement(title, body)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply to Live Announcement Draft")
                        }
                    } else if (lastTaskKind == "welcome") {
                        Button(
                            onClick = {
                                onApplyWelcomeBanner(reply.text.trim().trim('"', '\'').take(140))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply to Welcome Banner Draft")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Per-Platform Feature Toggles & Kill Switches for Web, Android APK, and Windows EXE.
 */
@Composable
fun AdminPlatformControlsSection(
    draft: AppControllerConfig,
    onDraftChange: (AppControllerConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Devices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "Per-Platform Controls (Web, Android APK, Windows EXE)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Enable/disable each platform or individual capabilities in real time via Firestore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PlatformControlCard(
            title = "Android APK",
            subtitle = "Mobile & Tablet Native App",
            control = draft.platformControls.androidApk,
            onChange = { next ->
                onDraftChange(
                    draft.copy(platformControls = draft.platformControls.copy(androidApk = next))
                )
            }
        )

        PlatformControlCard(
            title = "Web App",
            subtitle = "Browser & PWA Client",
            control = draft.platformControls.web,
            onChange = { next ->
                onDraftChange(
                    draft.copy(platformControls = draft.platformControls.copy(web = next))
                )
            }
        )

        PlatformControlCard(
            title = "Windows EXE",
            subtitle = "Electron Desktop Application",
            control = draft.platformControls.windowsExe,
            onChange = { next ->
                onDraftChange(
                    draft.copy(platformControls = draft.platformControls.copy(windowsExe = next))
                )
            }
        )
    }
}

@Composable
private fun PlatformControlCard(
    title: String,
    subtitle: String,
    control: PlatformControlConfig,
    onChange: (PlatformControlConfig) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (control.enabled) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = control.enabled,
                    onCheckedChange = { onChange(control.copy(enabled = it)) }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PlatformSwitchRow("Downloads (MP4 / MP3)", control.downloadsEnabled) {
                onChange(control.copy(downloadsEnabled = it))
            }
            PlatformSwitchRow("MP3 Audio Mode", control.mp3Enabled) {
                onChange(control.copy(mp3Enabled = it))
            }
            PlatformSwitchRow("AI Assistant", control.aiEnabled) {
                onChange(control.copy(aiEnabled = it))
            }
            OutlinedTextField(
                value = control.bannerMessage,
                onValueChange = { onChange(control.copy(bannerMessage = it)) },
                label = { Text("$title Notice Banner (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PlatformSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Dual Config Backup & Restore: Cloud Firestore Snapshots + Local Schema v2 JSON Export/Import.
 */
@Composable
fun AdminBackupsSection(
    draft: AppControllerConfig,
    repository: AdminControllerRepository,
    isMasterAdminSignedIn: Boolean,
    onRestoreDraft: (AppControllerConfig) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshotLabel by remember { mutableStateOf("") }
    var backups by remember { mutableStateOf<List<AdminConfigBackupSnapshot>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var showImportJsonBox by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    fun refreshSnapshots() {
        if (!isMasterAdminSignedIn) return
        scope.launch {
            isBusy = true
            backups = repository.fetchConfigBackups().getOrDefault(emptyList())
            isBusy = false
        }
    }

    LaunchedEffect(isMasterAdminSignedIn) {
        if (isMasterAdminSignedIn) {
            refreshSnapshots()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Backup,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = "Cloud Firestore & Local JSON Backups",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "One-click versioned Firestore snapshots plus secret-stripped JSON export/restore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Cloud Firestore Snapshot Creator
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cloud Firestore Snapshots (${backups.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        enabled = !isBusy && isMasterAdminSignedIn,
                        onClick = { refreshSnapshots() }
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh cloud backups", modifier = Modifier.size(18.dp))
                    }
                }
                OutlinedTextField(
                    value = snapshotLabel,
                    onValueChange = { snapshotLabel = it },
                    label = { Text("Snapshot label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !isBusy && isMasterAdminSignedIn,
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val label = snapshotLabel.trim().ifBlank {
                                "Backup ${SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())}"
                            }
                            val res = repository.createConfigBackup(cfg = draft, label = label)
                            isBusy = false
                            res.onSuccess {
                                snapshotLabel = ""
                                onStatusMessage("Cloud backup \"$label\" saved to Firestore.")
                                refreshSnapshots()
                            }.onFailure { err ->
                                onStatusMessage(err.message ?: "Failed to save cloud backup.")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_save_cloud_backup_btn")
                ) {
                    Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isBusy) "Syncing…" else "Save Current Draft to Cloud Backup")
                }

                if (backups.isEmpty()) {
                    Text(
                        text = if (isMasterAdminSignedIn) "No cloud snapshots yet. Save one above for instant 1-click rollback."
                        else "Sign in as Firebase Master Admin to manage Cloud Firestore snapshots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    backups.forEach { snap ->
                        val dateText = if (snap.createdAtMs > 0L) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(snap.createdAtMs))
                        } else "Saved"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = snap.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$dateText • ${snap.createdByEmail.ifBlank { "Master Admin" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val parsed = repository.parseImportedConfigJson(draft, snap.configJson)
                                    parsed.onSuccess { restored ->
                                        onRestoreDraft(restored)
                                        onStatusMessage("Restored \"${snap.label}\" into draft. Tap Publish to go live!")
                                    }.onFailure {
                                        onStatusMessage("Snapshot payload could not be parsed.")
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        repository.deleteConfigBackup(snap.id)
                                            .onSuccess {
                                                onStatusMessage("Deleted snapshot \"${snap.label}\".")
                                                refreshSnapshots()
                                            }
                                            .onFailure { err ->
                                                onStatusMessage(err.message ?: "Delete failed.")
                                            }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete backup",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Local JSON Export / Import
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Local JSON Export & Import (Schema v2, Secrets Stripped)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val json = repository.exportConfigJson(draft)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("TRICK_A4IF_Admin_Config_v2", json))
                            onStatusMessage("Schema v2 Admin JSON copied to clipboard (secrets stripped)!")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy JSON", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { showImportJsonBox = !showImportJsonBox },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import JSON", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (showImportJsonBox) {
                    OutlinedTextField(
                        value = importJsonInput,
                        onValueChange = { importJsonInput = it },
                        label = { Text("Paste exported TRICK A4IF Admin JSON") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val parsed = repository.parseImportedConfigJson(draft, importJsonInput)
                            parsed.onSuccess { next ->
                                onRestoreDraft(next)
                                showImportJsonBox = false
                                importJsonInput = ""
                                onStatusMessage("Validated & imported JSON into draft. Tap Publish to apply!")
                            }.onFailure { err ->
                                onStatusMessage(err.message ?: "Invalid JSON format.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Validate & Apply JSON to Draft")
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private object AdminKeystoreCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "trick_a4if_admin_free_ai_keys_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(plainText: String): String {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$PREFIX$ivB64:$ctB64"
        }.getOrDefault("")
    }

    fun decrypt(storedValue: String?): String {
        val raw = storedValue?.trim().orEmpty()
        if (raw.isEmpty() || !raw.startsWith(PREFIX)) {
            return ""
        }
        return runCatching {
            val payload = raw.removePrefix(PREFIX)
            val sep = payload.indexOf(':')
            if (sep <= 0 || sep >= payload.lastIndex) return@runCatching ""
            val iv = Base64.decode(payload.substring(0, sep), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.substring(sep + 1), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

