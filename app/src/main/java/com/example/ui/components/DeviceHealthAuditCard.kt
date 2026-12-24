package com.example.ui.components

import androidx.compose.foundation.border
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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.AuditCheckStatus
import com.example.security.DeviceHealthAuditReport
import com.example.security.SecurityHealthGrade

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceHealthAuditCard(
    report: DeviceHealthAuditReport?,
    onRunAudit: () -> Unit,
    isFixing: Boolean = false,
    fixFeedback: String? = null,
    onFixIssues: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copiedReportFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(report == null) {
        if (report == null) {
            onRunAudit()
        }
    }

    val borderColor = when (report?.grade) {
        SecurityHealthGrade.EXCELLENT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
        SecurityHealthGrade.GOOD -> MaterialTheme.colorScheme.outline
        SecurityHealthGrade.ATTENTION, SecurityHealthGrade.WARNING -> MaterialTheme.colorScheme.primary
        null -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .testTag("device_health_audit_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = when (report?.grade) {
                            SecurityHealthGrade.ATTENTION, SecurityHealthGrade.WARNING ->
                                MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.device_audit_title),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (report != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (report.overallScore >= 85) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Text(
                            text = "${report.overallScore}/100",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (report.overallScore >= 85) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("device_audit_score_badge")
                        )
                    }
                }
            }

            if (report == null) {
                Text(
                    text = "Scanning APK integrity, thermal telemetry, RAM, storage, and TLS transport…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "${report.grade.label} • Cert ${report.certSha256Short}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuditTelemetryPill(label = "Temp", value = report.batteryTempLabel)
                    AuditTelemetryPill(
                        label = "RAM",
                        value = "${report.freeRamMb}/${report.totalRamMb} MB"
                    )
                    AuditTelemetryPill(
                        label = "Disk",
                        value = "${"%.1f".format(report.freeStorageGb)} GB free"
                    )
                    AuditTelemetryPill(label = "Net", value = report.networkTransportLabel)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.checks.forEach { check ->
                        val (icon, tint) = when (check.status) {
                            AuditCheckStatus.PASS -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.secondary
                            AuditCheckStatus.WARN -> Icons.Filled.Warning to MaterialTheme.colorScheme.primary
                            AuditCheckStatus.INFO -> Icons.Filled.Info to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("audit_check_${check.id}"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = check.status.name,
                                tint = tint,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${check.category}: ${check.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = check.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (!fixFeedback.isNullOrBlank()) {
                val hasWarn = report?.checks?.any { it.status == AuditCheckStatus.WARN } == true
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasWarn) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_audit_fix_feedback")
                ) {
                    Text(
                        text = fixFeedback,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasWarn) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            val hasWarnings = report?.checks?.any { it.status == AuditCheckStatus.WARN } == true
            if (onFixIssues != null && hasWarnings) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onFixIssues,
                        enabled = !isFixing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fix_device_audit_btn")
                    ) {
                        if (isFixing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.device_audit_fixing),
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = stringResource(R.string.cd_fix_device_audit),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.device_audit_fix_btn),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onRunAudit,
                        enabled = !isFixing,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("run_device_audit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_run_device_audit),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.device_audit_run_btn),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val warns = report?.checks?.filter { it.status == AuditCheckStatus.WARN }.orEmpty()
                        val sb = StringBuilder()
                        sb.appendLine("TRICK A4IF TUBE — ডিভাইস হেলথ ডায়াগনস্টিক রিপোর্ট")
                        sb.appendLine("নেটওয়ার্ক: ${report?.networkTransportLabel.orEmpty()} | ফ্রি স্টোরেজ: ${"%.1f".format(report?.freeStorageGb ?: 0.0)} GB")
                        sb.appendLine("অবশিষ্ট সমস্যা (${warns.size}টি):")
                        warns.forEachIndexed { i, check ->
                            val hint = when (check.id) {
                                "network_security" -> "Wi-Fi বা মোবাইল ডেটা চালু করুন এবং ইন্টারনেট যাচাই করুন।"
                                "device_lock" -> "Android Settings -> Security -> Screen lock চালু করুন।"
                                "storage_health" -> "ফোনের স্টোরেজ থেকে অপ্রয়োজনীয় ফাইল ডিলিট করুন।"
                                "thermal_health" -> "ডিভাইস কিছুটা ঠান্ডা হতে দিন।"
                                "ram_health" -> "ব্যাকগ্রাউন্ডের ভারী অ্যাপগুলো বন্ধ করুন।"
                                "os_patch" -> "Android সিস্টেম আপডেট চেক করুন।"
                                "apk_integrity" -> "অফিসিয়াল APK পুনরায় ইনস্টল করুন।"
                                "debugger_check" -> "USB debugging বন্ধ করুন।"
                                else -> "সংশ্লিষ্ট সেটিংস/মডিউল (${check.category}) চেক করুন।"
                            }
                            sb.appendLine("${i + 1}. [${check.category}] ${check.title}")
                            sb.appendLine("   বিবরণ: ${check.detail}")
                            sb.appendLine("   করণীয়: $hint")
                        }
                        if (!fixFeedback.isNullOrBlank()) {
                            sb.appendLine("সর্বশেষ Fix ফলাফল: $fixFeedback")
                        }
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("TRICK A4IF Health Report", sb.toString()))
                        copiedReportFeedback = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("copy_device_audit_report_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy diagnostic report",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copiedReportFeedback) "বাংলা রিপোর্ট কপি হয়েছে!" else "সমস্যার বাংলা রিপোর্ট কপি করুন",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            } else {
                Button(
                    onClick = onRunAudit,
                    enabled = !isFixing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_device_audit_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_run_device_audit),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.device_audit_run_btn),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun AuditTelemetryPill(
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
