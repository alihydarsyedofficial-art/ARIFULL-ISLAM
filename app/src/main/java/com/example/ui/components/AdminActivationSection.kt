package com.example.ui.components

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import android.content.Intent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.firebase.ActivationCodeRecord
import com.example.firebase.ActivationCodeRules
import com.example.firebase.ActivationRepository
import com.example.firebase.AdminControllerRepository
import com.example.firebase.BannedClientRecord
import com.example.firebase.TamperAlertRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatLicenseDate(ms: Long): String {
    if (ms <= 0L) return "Starts on 1st use"
    return runCatching {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("Unknown")
}

/**
 * Admin Studio tab for creating/managing Firebase activation codes (max devices, duration days)
 * and monitoring tamper/reverse-engineering alerts with 1-tap permanent Device + IP banning.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminActivationSection(
    isMasterAdminSignedIn: Boolean,
    activationRepo: ActivationRepository,
    adminRepo: AdminControllerRepository,
    onStatusMessage: (String) -> Unit,
    onBanListChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var codes by remember { mutableStateOf<List<ActivationCodeRecord>>(emptyList()) }
    var alerts by remember { mutableStateOf<List<TamperAlertRecord>>(emptyList()) }
    var bans by remember { mutableStateOf<List<BannedClientRecord>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    var labelInput by remember { mutableStateOf("") }
    var maxDevicesInput by remember { mutableStateOf("1") }
    var durationDaysInput by remember { mutableStateOf("30") }
    var customCodeInput by remember { mutableStateOf("") }
    var bulkCountInput by remember { mutableStateOf("1") }
    var selectedPlatforms by remember { mutableStateOf(listOf("apk", "web")) }
    var startImmediately by remember { mutableStateOf(false) }

    var codeSearchQuery by remember { mutableStateOf("") }
    var codeFilter by remember { mutableStateOf("ALL") } // ALL, ACTIVE, EXPIRED, DISABLED, APK, WEB, EXE
    var alertFilter by remember { mutableStateOf("ALL") } // ALL, WRONG, VPN, PLATFORM, TAMPER

    fun csvCell(value: String): String =
        "\"${value.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")}\""

    fun buildCodesCsv(): String {
        val header = "code,label,active,used_devices,max_devices,duration_days,platforms,last_nickname,last_platform,expires_at"
        val rows = codes.map { r ->
            listOf(
                r.code,
                r.label,
                r.active.toString(),
                r.usedDeviceCount.toString(),
                r.maxDevices.toString(),
                r.durationDays.toString(),
                r.allowedPlatforms.joinToString("|"),
                r.lastNickname,
                r.lastPlatform,
                formatLicenseDate(r.expiresAtMs)
            ).joinToString(",") { csvCell(it) }
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    fun refreshAll() {
        if (!isMasterAdminSignedIn) return
        isLoading = true
        scope.launch {
            val codesRes = activationRepo.listActivationCodes(80)
            val alertsRes = activationRepo.fetchTamperAlerts(80)
            val bansRes = adminRepo.fetchBannedClients()
            codesRes.onSuccess { codes = it }
                .onFailure { onStatusMessage(it.message ?: "Could not load activation codes.") }
            alertsRes.onSuccess { alerts = it }
                .onFailure { onStatusMessage(it.message ?: "Could not load tamper alerts.") }
            bansRes.onSuccess { list -> bans = list.filter { it.active } }
                .onFailure { onStatusMessage(it.message ?: "Could not load blocked list.") }
            isLoading = false
        }
    }

    LaunchedEffect(isMasterAdminSignedIn) {
        if (isMasterAdminSignedIn) {
            refreshAll()
            launch { activationRepo.observeActivationCodes(80).collect { codes = it } }
            launch { activationRepo.observeTamperAlerts(80).collect { alerts = it } }
            launch { adminRepo.observeBannedClients(100).collect { bans = it } }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isMasterAdminSignedIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Sign in with the verified Firebase Master Admin Google account to create activation codes or view tamper alerts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
            return@Column
        }

        // --- Live Security Summary Cards ---
        val activeCodesCount = codes.count { it.active }
        val vpnAlertCount = alerts.count { it.reason.contains("VPN", ignoreCase = true) }
        val wrongAttemptCount = alerts.count {
            it.reason.contains("WRONG_ATTEMPT", ignoreCase = true) ||
                it.reason.contains("LOCKED_2_STRIKES", ignoreCase = true)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_security_live_summary")
        ) {
            listOf(
                Triple("Active Codes", activeCodesCount.toString(), MaterialTheme.colorScheme.primary),
                Triple("VPN Alerts", vpnAlertCount.toString(), MaterialTheme.colorScheme.tertiary),
                Triple("Bad Attempts", wrongAttemptCount.toString(), MaterialTheme.colorScheme.secondary),
                Triple("Blocked", bans.size.toString(), MaterialTheme.colorScheme.error)
            ).forEach { (label, value, color) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // --- Create New Activation Code Card ---
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Create Activation Code",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it.take(100) },
                    label = { Text("Customer / Label") },
                    placeholder = { Text("License label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_code_label_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = maxDevicesInput,
                        onValueChange = { maxDevicesInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Max Dev") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_code_max_devices_input")
                    )
                    OutlinedTextField(
                        value = durationDaysInput,
                        onValueChange = { durationDaysInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("Days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_code_days_input")
                    )
                    OutlinedTextField(
                        value = bulkCountInput,
                        onValueChange = { bulkCountInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("admin_code_bulk_qty_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1, 2, 3, 5, 10).forEach { count ->
                        FilterChip(
                            selected = maxDevicesInput == count.toString(),
                            onClick = { maxDevicesInput = count.toString() },
                            label = { Text("$count dev") }
                        )
                    }
                    listOf(7, 30, 90, 365).forEach { days ->
                        FilterChip(
                            selected = durationDaysInput == days.toString(),
                            onClick = { durationDaysInput = days.toString() },
                            label = { Text("${days}d") }
                        )
                    }
                }

                OutlinedTextField(
                    value = customCodeInput,
                    onValueChange = { customCodeInput = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                    label = { Text("Code Prefix (server generates random code)") },
                    placeholder = { Text("Enter prefix") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_code_custom_input")
                )

                Text(
                    text = "Allowed Platforms",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("apk" to "APK", "web" to "Web", "exe" to "EXE").forEach { (key, label) ->
                        val isSelected = key in selectedPlatforms
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedPlatforms = if (isSelected && selectedPlatforms.size > 1) {
                                    selectedPlatforms.filterNot { it == key }
                                } else if (!isSelected) {
                                    (selectedPlatforms + key).distinct()
                                } else {
                                    selectedPlatforms
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("admin_create_platform_$key")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Start expiry countdown immediately",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = startImmediately,
                        onCheckedChange = { startImmediately = it }
                    )
                }

                Button(
                    enabled = !isLoading,
                    onClick = {
                        val maxDev = (maxDevicesInput.toIntOrNull() ?: 1).coerceIn(1, 100)
                        val days = (durationDaysInput.toIntOrNull() ?: 30).coerceIn(1, 3650)
                        val qty = (bulkCountInput.toIntOrNull() ?: 1).coerceIn(1, 20)
                        isLoading = true
                        scope.launch {
                            val generatedCodes = mutableListOf<String>()
                            var firstError: String? = null
                            for (i in 1..qty) {
                                val itemLabel = if (qty > 1) {
                                    "${labelInput.trim().ifBlank { "License" }} #$i"
                                } else {
                                    labelInput
                                }
                                val res = activationRepo.createActivationCode(
                                    label = itemLabel,
                                    maxDevices = maxDev,
                                    durationDays = days,
                                    customCode = if (qty > 1) customCodeInput.take(6) else customCodeInput,
                                    allowedPlatforms = selectedPlatforms,
                                    startExpiryImmediately = startImmediately
                                )
                                res.onSuccess { generatedCodes.add(it.code) }
                                    .onFailure { if (firstError == null) firstError = it.message }
                            }
                            isLoading = false
                            if (generatedCodes.isNotEmpty()) {
                                clipboard.setText(AnnotatedString(generatedCodes.joinToString("\n")))
                                onStatusMessage(
                                    "Created & copied ${generatedCodes.size} code(s): ${generatedCodes.first()}" +
                                        if (generatedCodes.size > 1) " …" else ""
                                )
                                labelInput = ""
                                customCodeInput = ""
                                bulkCountInput = "1"
                                refreshAll()
                            } else {
                                onStatusMessage(firstError ?: "Failed to create activation code.")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_code_create_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate & Save Activation Code(s)", fontWeight = FontWeight.Bold)
                }
            }
        }

        // --- Active Codes Search, Filter, Bulk Actions & Export ---
        val nowCheckMs = System.currentTimeMillis()
        val expiredActiveCount = codes.count { it.active && ActivationCodeRules.isExpired(it.expiresAtMs, nowCheckMs) }
        val filteredCodes = remember(codes, codeSearchQuery, codeFilter) {
            val q = codeSearchQuery.trim().lowercase(Locale.ROOT)
            codes.filter { rec ->
                val isExp = ActivationCodeRules.isExpired(rec.expiresAtMs, System.currentTimeMillis())
                val matchesFilter = when (codeFilter) {
                    "ACTIVE" -> rec.active && !isExp
                    "EXPIRED" -> isExp
                    "DISABLED" -> !rec.active
                    "APK" -> ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, "apk")
                    "WEB" -> ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, "web")
                    "EXE" -> ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, "exe")
                    else -> true
                }
                val matchesQuery = q.isEmpty() ||
                    rec.code.lowercase(Locale.ROOT).contains(q) ||
                    rec.label.lowercase(Locale.ROOT).contains(q) ||
                    rec.lastNickname.lowercase(Locale.ROOT).contains(q)
                matchesFilter && matchesQuery
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Activation Codes (${filteredCodes.size}/${codes.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                enabled = !isLoading,
                onClick = { refreshAll() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_codes_refresh_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh", style = MaterialTheme.typography.labelSmall)
            }
        }

        OutlinedTextField(
            value = codeSearchQuery,
            onValueChange = { codeSearchQuery = it.take(60) },
            label = { Text("Search code, label, or nickname") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_codes_search_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("ALL" to "All", "ACTIVE" to "Active", "EXPIRED" to "Expired", "DISABLED" to "Disabled", "APK" to "APK", "WEB" to "Web", "EXE" to "EXE").forEach { (key, label) ->
                FilterChip(
                    selected = codeFilter == key,
                    onClick = { codeFilter = key },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_code_filter_${key.lowercase()}")
                )
            }
        }

        if (codes.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val csv = buildCodesCsv()
                        clipboard.setText(AnnotatedString(csv))
                        onStatusMessage("Copied CSV for ${codes.size} activation code(s).")
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_export_codes_csv_btn")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy CSV", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        val csv = buildCodesCsv()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Activation Codes Report")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, "Export Codes CSV")) }
                            .onFailure { onStatusMessage("No share target available; CSV copied instead.") }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_share_codes_csv_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share CSV", style = MaterialTheme.typography.labelSmall)
                }
                if (expiredActiveCount > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                activationRepo.disableExpiredActivationCodes(codes)
                                    .onSuccess { n ->
                                        onStatusMessage("Disabled $n expired activation code(s).")
                                        refreshAll()
                                    }
                                    .onFailure { onStatusMessage(it.message ?: "Bulk disable failed.") }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_disable_expired_btn")
                    ) {
                        Text("Disable Expired ($expiredActiveCount)", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (filteredCodes.isEmpty()) {
            Text(
                text = if (codes.isEmpty()) "No activation codes created yet." else "No codes match current filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            filteredCodes.forEach { rec ->
                val isExpired = ActivationCodeRules.isExpired(rec.expiresAtMs, System.currentTimeMillis())
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_code_row_${rec.code}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (rec.active && !isExpired) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = rec.label.ifBlank { "License" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(rec.code))
                                    onStatusMessage("Copied ${rec.code}")
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy activation code")
                            }
                            Switch(
                                checked = rec.active,
                                onCheckedChange = { newActive ->
                                    scope.launch {
                                        activationRepo.toggleActivationCode(rec.code, newActive)
                                            .onSuccess {
                                                onStatusMessage("${rec.code} ${if (newActive) "enabled" else "disabled"}.")
                                                refreshAll()
                                            }
                                            .onFailure { onStatusMessage(it.message ?: "Failed to update code.") }
                                    }
                                }
                            )
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        activationRepo.deleteActivationCode(rec.code)
                                            .onSuccess {
                                                onStatusMessage("Deleted ${rec.code}.")
                                                refreshAll()
                                            }
                                            .onFailure { onStatusMessage(it.message ?: "Failed to delete code.") }
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete activation code",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Devices, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Devices: ${rec.usedDeviceCount}/${rec.maxDevices}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "• ${rec.durationDays}d • Exp: ${if (isExpired) "EXPIRED" else formatLicenseDate(rec.expiresAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isExpired) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (rec.lastNickname.isNotBlank()) {
                            Text(
                                text = "Last user nickname: ${rec.lastNickname}${if (rec.lastPlatform.isNotBlank()) " (${rec.lastPlatform.uppercase()})" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("apk" to "APK", "web" to "Web", "exe" to "EXE").forEach { (key, label) ->
                                val enabled = ActivationCodeRules.isPlatformAllowed(rec.allowedPlatforms, key)
                                FilterChip(
                                    selected = enabled,
                                    onClick = {
                                        val next = if (enabled) {
                                            rec.allowedPlatforms.filterNot { it.equals(key, ignoreCase = true) }
                                        } else {
                                            (rec.allowedPlatforms + key).distinct()
                                        }
                                        if (next.isEmpty()) {
                                            onStatusMessage("Keep at least one platform enabled on ${rec.code}.")
                                            return@FilterChip
                                        }
                                        scope.launch {
                                            activationRepo.updateActivationCodePlatforms(rec.code, next)
                                                .onSuccess {
                                                    onStatusMessage("Updated ${rec.code} platforms: ${next.joinToString(", ").uppercase()}")
                                                }
                                                .onFailure { onStatusMessage(it.message ?: "Could not update platforms.") }
                                        }
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_code_${rec.code}_platform_$key")
                                )
                            }
                        }

                        // Real-time Expiry & Seat Controls
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(7, 30, 90).forEach { addDays ->
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            activationRepo.extendActivationCodeExpiry(rec.code, addDays)
                                                .onSuccess {
                                                    onStatusMessage("Extended ${rec.code} by +${addDays}d.")
                                                    refreshAll()
                                                }
                                                .onFailure { onStatusMessage(it.message ?: "Could not extend expiry.") }
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_code_${rec.code}_ext_$addDays")
                                ) {
                                    Text("+${addDays}d", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            OutlinedButton(
                                enabled = rec.maxDevices > maxOf(1, rec.deviceHashes.size),
                                onClick = {
                                    scope.launch {
                                        activationRepo.updateActivationCodeMaxDevices(rec.code, rec.maxDevices - 1)
                                            .onSuccess { next ->
                                                onStatusMessage("${rec.code} max devices → $next")
                                                refreshAll()
                                            }
                                            .onFailure { onStatusMessage(it.message ?: "Could not reduce limit.") }
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("−1 dev", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                enabled = rec.maxDevices < 100,
                                onClick = {
                                    scope.launch {
                                        activationRepo.updateActivationCodeMaxDevices(rec.code, rec.maxDevices + 1)
                                            .onSuccess { next ->
                                                onStatusMessage("${rec.code} max devices → $next")
                                                refreshAll()
                                            }
                                            .onFailure { onStatusMessage(it.message ?: "Could not increase limit.") }
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("+1 dev", style = MaterialTheme.typography.labelSmall)
                            }
                            if (rec.expiresAtMs > 0L) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            activationRepo.resetActivationCodeTimer(rec.code)
                                                .onSuccess {
                                                    onStatusMessage("Reset expiry timer on ${rec.code}.")
                                                    refreshAll()
                                                }
                                                .onFailure { onStatusMessage(it.message ?: "Could not reset timer.") }
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Reset Timer", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        if (rec.deviceHashes.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rec.deviceHashes.forEachIndexed { idx, devHash ->
                                    val summaryParts = rec.deviceSummaries.getOrNull(idx)
                                        ?.split("|")
                                        ?.map { it.trim() }
                                        .orEmpty()
                                    val hint = when {
                                        summaryParts.size >= 4 -> "${summaryParts[0]} • ${summaryParts[1].take(14)}"
                                        summaryParts.isNotEmpty() && summaryParts[0].isNotBlank() -> summaryParts[0].take(18)
                                        else -> devHash.take(10)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                activationRepo.revokeDeviceFromCode(rec.code, devHash)
                                                    .onSuccess {
                                                        onStatusMessage("Removed device $hint from ${rec.code}.")
                                                        refreshAll()
                                                    }
                                                    .onFailure { onStatusMessage(it.message ?: "Could not remove device.") }
                                            }
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Revoke: ${hint.take(24)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // --- Blocked Devices & IPs (1-Tap Unblock) ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
                text = "Blocked Devices & IPs (${bans.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { refreshAll() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("admin_security_refresh_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh security telemetry")
            }
        }

        if (bans.isEmpty()) {
            Text(
                text = "No permanently blocked devices or IPs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            bans.forEach { ban ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .testTag("admin_blocked_item_${ban.banKey}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "[${ban.banType}] ${ban.targetValue}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "${ban.reason.ifBlank { "Blocked by Admin" }} • ${formatLicenseDate(ban.createdAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (ban.deviceInfo.isNotBlank()) {
                            Text(
                                text = ban.deviceInfo,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    adminRepo.unbanClient(ban.banKey)
                                        .onSuccess {
                                            bans = bans.filterNot { it.banKey == ban.banKey }
                                            onBanListChanged()
                                            onStatusMessage("Unblocked ${ban.banType}: ${ban.targetValue}")
                                        }
                                        .onFailure {
                                            onStatusMessage(it.message ?: "Could not unblock.")
                                        }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_unblock_btn_${ban.banKey}")
                        ) {
                            Text("Unblock ${ban.banType}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // --- Attempt, VPN & Tamper Telemetry Log ---
        val filteredAlerts = remember(alerts, alertFilter) {
            alerts.filter { alert ->
                val r = alert.reason.uppercase(Locale.ROOT)
                when (alertFilter) {
                    "WRONG" -> r.contains("WRONG_ATTEMPT") || r.contains("LOCKED_2_STRIKES")
                    "VPN" -> r.contains("VPN")
                    "PLATFORM" -> r.contains("PLATFORM")
                    "TAMPER" -> !r.contains("WRONG_ATTEMPT") && !r.contains("LOCKED_2_STRIKES") && !r.contains("VPN") && !r.contains("PLATFORM")
                    else -> true
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
                text = "VPN, Attempt & Tamper Log (${filteredAlerts.size}/${alerts.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        if (alerts.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("ALL" to "All", "WRONG" to "Bad Attempts", "VPN" to "VPN", "PLATFORM" to "Platform", "TAMPER" to "Tamper").forEach { (key, label) ->
                    FilterChip(
                        selected = alertFilter == key,
                        onClick = { alertFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (filteredAlerts.isEmpty()) {
            Text(
                text = if (alerts.isEmpty()) "No tamper or reverse-engineering alerts reported." else "No alerts match selected filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            filteredAlerts.forEach { alert ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .testTag("admin_tamper_alert_${alert.alertId}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = alert.reason,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        activationRepo.deleteTamperAlert(alert.alertId)
                                            .onSuccess { refreshAll() }
                                            .onFailure { onStatusMessage(it.message ?: "Could not delete alert.") }
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Dismiss tamper alert")
                            }
                        }
                        Text(
                            text = "${alert.deviceInfo.ifBlank { "Android device" }} • v${alert.appVersion}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = "IP: ${alert.ipAddress} • Device ID: ${alert.deviceId.take(18)} • ${formatLicenseDate(alert.reportedAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (alert.detail.isNotBlank()) {
                            Text(
                                text = alert.detail,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    var blockedAny = false
                                    if (alert.deviceId.isNotBlank()) {
                                        adminRepo.banClient(
                                            banType = "DEVICE",
                                            targetValue = alert.deviceId,
                                            reason = "Permanent block: ${alert.reason}",
                                            deviceInfo = alert.deviceInfo
                                        ).onSuccess { blockedAny = true }
                                    }
                                    if (alert.ipAddress.isNotBlank() && !alert.ipAddress.equals("unknown", ignoreCase = true)) {
                                        adminRepo.banClient(
                                            banType = "IP",
                                            targetValue = alert.ipAddress,
                                            reason = "Permanent IP block: ${alert.reason}",
                                            deviceInfo = alert.deviceInfo
                                        ).onSuccess { blockedAny = true }
                                    }
                                    if (blockedAny) {
                                        onBanListChanged()
                                        onStatusMessage("Permanently blocked device & IP (${alert.ipAddress}) until unblocked.")
                                    } else {
                                        onStatusMessage("Could not write ban entry. Verify Admin login.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_tamper_block_btn_${alert.alertId}")
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Block Device + IP Permanently", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
