package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.Batch5PrivacyManager
import com.example.util.Batch5PrivacySettings
import com.example.util.FamilyProfileId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch5PrivacySection(
    settings: Batch5PrivacySettings,
    todayScreenTimeSec: Int,
    onUpdateSettings: (Batch5PrivacySettings) -> Unit,
    onSelectProfile: (FamilyProfileId) -> Unit,
    onBackupRestored: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var feedback by remember { mutableStateOf<String?>(null) }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val res = Batch5PrivacyManager.importBackupJson(context, uri)
            feedback = res.fold(
                onSuccess = {
                    onBackupRestored()
                    it
                },
                onFailure = { it.message ?: "Restore failed." }
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("b5_privacy_section")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Privacy, Family & Backup",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // #42 Incognito, #43 Biometric Lock, #46 Screenshot Shield
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = settings.incognitoMode,
                    onClick = { onUpdateSettings(settings.copy(incognitoMode = !settings.incognitoMode)) },
                    label = { Text(if (settings.incognitoMode) "Incognito ON" else "Incognito") },
                    leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b5_incognito_chip")
                )
                FilterChip(
                    selected = settings.biometricLockEnabled,
                    onClick = { onUpdateSettings(settings.copy(biometricLockEnabled = !settings.biometricLockEnabled)) },
                    label = { Text(if (settings.biometricLockEnabled) "Biometric ON" else "Biometric Lock") },
                    leadingIcon = { Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b5_biometric_chip")
                )
                FilterChip(
                    selected = settings.flagSecureEnabled,
                    onClick = { onUpdateSettings(settings.copy(flagSecureEnabled = !settings.flagSecureEnabled)) },
                    label = { Text(if (settings.flagSecureEnabled) "Screen Shield ON" else "Block Screenshots") },
                    leadingIcon = { Icon(Icons.Filled.ScreenshotMonitor, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b5_flag_secure_chip")
                )
            }

            // #45 Family Profiles
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.People, contentDescription = null, modifier = Modifier.size(15.dp))
                Text("Family Profile", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FamilyProfileId.entries.forEach { profile ->
                    FilterChip(
                        selected = settings.activeProfile == profile,
                        onClick = {
                            onUpdateSettings(settings.copy(activeProfile = profile))
                            onSelectProfile(profile)
                        },
                        label = { Text(profile.label) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b5_profile_${profile.id}")
                    )
                }
            }

            // #44 Screen Time & Break Reminder
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(
                    text = "Break Reminder • Today: ${todayScreenTimeSec / 60}m",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Batch5PrivacyManager.BREAK_OPTIONS.forEach { min ->
                    FilterChip(
                        selected = settings.breakReminderMinutes == min,
                        onClick = { onUpdateSettings(settings.copy(breakReminderMinutes = min)) },
                        label = { Text(Batch5PrivacyManager.formatMinutesLabel(min)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b5_break_$min")
                    )
                }
            }
            Text("Daily Screen Time Limit", style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Batch5PrivacyManager.DAILY_LIMIT_OPTIONS.forEach { min ->
                    FilterChip(
                        selected = settings.dailyLimitMinutes == min,
                        onClick = { onUpdateSettings(settings.copy(dailyLimitMinutes = min)) },
                        label = { Text(Batch5PrivacyManager.formatMinutesLabel(min)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("b5_daily_$min")
                    )
                }
            }

            // #47 Local Backup & Restore (.json)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = false,
                    onClick = {
                        val res = Batch5PrivacyManager.exportBackupJson(context)
                        feedback = res.fold(
                            onSuccess = { it },
                            onFailure = { it.message ?: "Backup failed." }
                        )
                    },
                    label = { Text("Export Backup (.json)") },
                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b5_export_backup_chip")
                )
                FilterChip(
                    selected = false,
                    onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain")) },
                    label = { Text("Restore Backup") },
                    leadingIcon = { Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("b5_import_backup_chip")
                )
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("b5_feedback")
                )
            }
        }
    }
}
