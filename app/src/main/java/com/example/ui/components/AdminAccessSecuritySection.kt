package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AdminLoginAttemptRecord
import com.example.firebase.AppControllerConfig
import com.example.firebase.BannedClientRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatAuditTimestamp(ms: Long): String {
    if (ms <= 0L) return "Just now"
    return runCatching {
        SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("Recently")
}

@Composable
fun AdminAccessSecuritySection(
    draft: AppControllerConfig,
    isMasterAdminSignedIn: Boolean,
    repository: AdminControllerRepository,
    onDraftChange: (AppControllerConfig) -> Unit,
    onStatusMessage: (String) -> Unit,
    onBanListChanged: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var attempts by remember { mutableStateOf<List<AdminLoginAttemptRecord>>(emptyList()) }
    var bans by remember { mutableStateOf<List<BannedClientRecord>>(emptyList()) }
    var isLoadingLogs by remember { mutableStateOf(false) }

    var allowedEmailsText by remember(draft.allowedAdminEmails) {
        mutableStateOf(draft.allowedAdminEmails.joinToString(", "))
    }
    var manualBanType by remember { mutableStateOf("IP") }
    var manualTargetInput by remember { mutableStateOf("") }
    var manualReasonInput by remember { mutableStateOf("Suspicious or unauthorized login attempt") }

    fun refreshAuditData() {
        if (!isMasterAdminSignedIn) return
        isLoadingLogs = true
        scope.launch {
            val attRes = repository.fetchLoginAttempts(40)
            val banRes = repository.fetchBannedClients()
            attRes.onSuccess { attempts = it }
                .onFailure { onStatusMessage(it.message ?: "Could not load login audit logs.") }
            banRes.onSuccess { bans = it }
                .onFailure { onStatusMessage(it.message ?: "Could not load banned clients list.") }
            isLoadingLogs = false
        }
    }

    LaunchedEffect(isMasterAdminSignedIn) {
        if (isMasterAdminSignedIn) {
            refreshAuditData()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dynamic Firebase Admin Email Policy (Zero Hardcoding)
        val connectedEmail = repository.currentAdminEmail().orEmpty().trim()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Firebase Admin Email Connection",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isMasterAdminSignedIn) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.testTag("admin_firebase_email_status_badge")
            ) {
                Text(
                    text = if (isMasterAdminSignedIn) "Firebase Connected" else "Sign In Required",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMasterAdminSignedIn) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            text = "Verified directly via Firebase Auth & Firestore Rules. Active account: ${
                connectedEmail.ifBlank { draft.adminEmail.ifBlank { "Resolved via Firebase" } }
            }",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = draft.adminEmail,
            onValueChange = { raw ->
                onDraftChange(draft.copy(adminEmail = raw.trim().lowercase().take(160)))
            },
            label = { Text("Primary Firebase Admin Email") },
            placeholder = { Text(connectedEmail.ifBlank { "admin@gmail.com" }) },
            singleLine = true,
            enabled = isMasterAdminSignedIn,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_primary_email_input")
        )
        OutlinedTextField(
            value = allowedEmailsText,
            onValueChange = { raw ->
                allowedEmailsText = raw
                val parsed = raw.split(",", "\n", ";")
                    .map { it.trim().lowercase() }
                    .filter { it.contains("@") }
                    .distinct()
                    .take(10)
                onDraftChange(draft.copy(allowedAdminEmails = parsed))
            },
            label = { Text("Authorized Admin Gmail List (comma-separated)") },
            placeholder = { Text("admin1@gmail.com, admin2@gmail.com") },
            maxLines = 2,
            enabled = isMasterAdminSignedIn,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_allowed_emails_input")
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Manual IP / Device Ban Controls
        Text(
            text = "Ban IP Address or Device ID",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = manualBanType == "IP",
                onClick = { manualBanType = "IP" },
                label = { Text("Ban IP Address") },
                leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = manualBanType == "DEVICE",
                onClick = { manualBanType = "DEVICE" },
                label = { Text("Ban Device ID") },
                leadingIcon = { Icon(Icons.Filled.Devices, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = manualTargetInput,
            onValueChange = { manualTargetInput = it },
            label = { Text(if (manualBanType == "IP") "Target IP (e.g. 103.45.12.8)" else "Target Device ID") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_manual_ban_target_input")
        )
        OutlinedTextField(
            value = manualReasonInput,
            onValueChange = { manualReasonInput = it },
            label = { Text("Ban Reason (shown on blocked screen)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = isMasterAdminSignedIn && manualTargetInput.isNotBlank(),
            onClick = {
                scope.launch {
                    val res = repository.banClient(
                        banType = manualBanType,
                        targetValue = manualTargetInput,
                        reason = manualReasonInput
                    )
                    res.onSuccess { rec ->
                        manualTargetInput = ""
                        onStatusMessage("Banned ${rec.banType}: ${rec.targetValue}")
                        refreshAuditData()
                        onBanListChanged()
                    }.onFailure { err ->
                        onStatusMessage(err.message ?: "Failed to ban target.")
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_manual_ban_submit_btn")
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Apply ${manualBanType} Ban Now")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Login Attempt Audit Logs Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AdminAuthLog (${attempts.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                enabled = isMasterAdminSignedIn && !isLoadingLogs,
                onClick = { refreshAuditData() },
                modifier = Modifier.testTag("admin_refresh_logs_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isLoadingLogs) "Loading…" else "Refresh", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (!isMasterAdminSignedIn) {
            Text(
                text = "Sign in with your verified Firebase Admin Google account to view live IP/email login logs and manage bans.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (attempts.isEmpty()) {
            Text(
                text = if (isLoadingLogs) "Fetching audit trail from Firebase…" else "No login attempts recorded yet.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            attempts.forEach { log ->
                val isSuccess = log.status == "SUCCESS"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSuccess) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isSuccess) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = log.email.ifBlank { "(no email)" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = log.status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSuccess) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        repository.deleteLoginAttempt(log.id).onSuccess {
                                            attempts = attempts.filterNot { it.id == log.id }
                                            onStatusMessage("Deleted audit log entry.")
                                        }
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete log",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "IP: ${log.ipAddress} • Platform: ${log.platform.uppercase()} • ${formatAuditTimestamp(log.attemptedAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Device: ${log.deviceInfo.ifBlank { "Unknown" }} • Fingerprint: ${
                                log.deviceFingerprint.ifBlank { log.deviceId }.take(28)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (log.reason.isNotBlank()) {
                            Text(
                                text = log.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (log.ipAddress.isNotBlank() && !log.ipAddress.equals("unknown", true)) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            repository.banClient(
                                                banType = "IP",
                                                targetValue = log.ipAddress,
                                                reason = "IP banned from login attempt by ${log.email}",
                                                email = log.email,
                                                deviceInfo = log.deviceInfo
                                            ).onSuccess {
                                                onStatusMessage("Banned IP ${log.ipAddress}")
                                                refreshAuditData()
                                                onBanListChanged()
                                            }.onFailure { err ->
                                                onStatusMessage(err.message ?: "Could not ban IP.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ban IP", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (log.deviceId.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            repository.banClient(
                                                banType = "DEVICE",
                                                targetValue = log.deviceId,
                                                reason = "Device banned from login attempt by ${log.email}",
                                                email = log.email,
                                                deviceInfo = log.deviceInfo
                                            ).onSuccess {
                                                onStatusMessage("Banned Device ${log.deviceId.take(16)}")
                                                refreshAuditData()
                                                onBanListChanged()
                                            }.onFailure { err ->
                                                onStatusMessage(err.message ?: "Could not ban device.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ban Device", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Active Banned IPs & Devices
        Text(
            text = "Active IP & Device Bans (${bans.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        if (bans.isEmpty()) {
            Text(
                text = "No banned IPs or devices right now.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            bans.forEach { ban ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "[${ban.banType}] ${ban.targetValue}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ban.reason} • ${formatAuditTimestamp(ban.createdAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                            if (ban.email.isNotBlank() || ban.deviceInfo.isNotBlank()) {
                                Text(
                                    text = listOfNotNull(
                                        ban.email.takeIf { it.isNotBlank() },
                                        ban.deviceInfo.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    repository.unbanClient(ban.banKey).onSuccess {
                                        bans = bans.filterNot { it.banKey == ban.banKey }
                                        onStatusMessage("Unbanned ${ban.banType}: ${ban.targetValue}")
                                        onBanListChanged()
                                    }.onFailure { err ->
                                        onStatusMessage(err.message ?: "Could not lift ban.")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unban", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
