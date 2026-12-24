package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.util.Batch10SystemManager
import com.example.util.Batch10SystemSettings
import com.example.util.SystemProfileId
import com.example.util.UiDensityMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Batch10SystemSection(
    settings: Batch10SystemSettings,
    isAdminAuthorized: Boolean,
    announcementEnabled: Boolean,
    onUpdateSettings: (Batch10SystemSettings) -> Unit,
    onSwitchProfile: (SystemProfileId) -> Unit,
    onLockNow: () -> Unit,
    onProbeLatency: () -> Unit
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var telemetryExpanded by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf("") }
    var pinStatus by remember { mutableStateOf("") }
    var rawUrlInput by remember { mutableStateOf("") }
    var copyFeedback by remember { mutableStateOf("") }
    var telemetryTick by remember { mutableIntStateOf(0) }

    val hasPin = remember(settings.pinHashHex, settings.pinSaltHex) {
        Batch10SystemManager.hasPinConfigured(settings)
    }
    val cleanedPreview = remember(rawUrlInput) {
        Batch10SystemManager.cleanTrackingUrl(rawUrlInput)
    }
    val usageStats = remember(telemetryTick, telemetryExpanded) {
        Batch10SystemManager.loadFeatureUsageStats(context)
    }
    val latencyStats = remember(telemetryTick, telemetryExpanded) {
        Batch10SystemManager.computeLatencyStats(context)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("batch10_section_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Profiles, Lock & Accessibility",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                Spacer(Modifier.height(8.dp))

                // #91 Multi-Profile Family Switcher
                Text(
                    text = "Family Profile (Isolated Local State)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SystemProfileId.entries.forEach { profile ->
                        FilterChip(
                            selected = settings.activeProfile == profile,
                            onClick = { onSwitchProfile(profile) },
                            label = { Text(profile.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // #92 Auto-Lock After Inactivity
                Text(
                    text = "Auto-Lock After Inactivity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 5, 15, 30).forEach { min ->
                        FilterChip(
                            selected = settings.autoLockMinutes == min,
                            onClick = { onUpdateSettings(settings.copy(autoLockMinutes = min)) },
                            label = { Text(if (min == 0) "Off" else "${min}m") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (hasPin) {
                        OutlinedButton(
                            onClick = onLockNow,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lock")
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { pinDraft = it.filter(Char::isDigit).take(8) },
                        label = { Text(if (hasPin) "New 4–8 digit PIN" else "Set 4–8 digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val pair = Batch10SystemManager.hashPinWithNewSalt(pinDraft)
                            if (pair == null) {
                                pinStatus = "PIN must be 4 to 8 digits."
                            } else {
                                onUpdateSettings(
                                    settings.copy(
                                        pinSaltHex = pair.first,
                                        pinHashHex = pair.second,
                                        autoLockMinutes = if (settings.autoLockMinutes > 0) settings.autoLockMinutes else 5
                                    )
                                )
                                pinDraft = ""
                                pinStatus = "PIN saved locally (salted SHA-256)."
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Save") }
                }
                if (hasPin) {
                    OutlinedButton(
                        onClick = {
                            onUpdateSettings(settings.copy(pinSaltHex = "", pinHashHex = "", autoLockMinutes = 0))
                            pinStatus = "PIN cleared."
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .heightIn(min = 48.dp)
                    ) { Text("Clear PIN") }
                }
                if (pinStatus.isNotEmpty()) {
                    Text(
                        text = pinStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                // #93 Custom Accent Color Picker
                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Batch10SystemManager.ACCENT_PRESETS.forEach { preset ->
                        val swatchColor = if (preset.hex.isNotEmpty()) {
                            runCatching { Color(android.graphics.Color.parseColor(preset.hex)) }
                                .getOrDefault(MaterialTheme.colorScheme.primary)
                        } else {
                            Color(0xFFE5E7EB)
                        }
                        FilterChip(
                            selected = settings.accentColorHex == preset.hex,
                            onClick = { onUpdateSettings(settings.copy(accentColorHex = preset.hex)) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                )
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // #94 UI Density & Font Scale
                Text(
                    text = "UI Density",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiDensityMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.uiDensity == mode,
                            onClick = { onUpdateSettings(settings.copy(uiDensity = mode)) },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Font Scale",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format("%.2fx", settings.fontScale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Slider(
                    value = settings.fontScale,
                    onValueChange = { onUpdateSettings(settings.copy(fontScale = it)) },
                    valueRange = 0.9f..1.25f,
                    steps = 6
                )

                // #95 High-Contrast Mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "High-Contrast Accessibility",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = settings.highContrastMode,
                        onCheckedChange = { onUpdateSettings(settings.copy(highContrastMode = it)) }
                    )
                }

                Spacer(Modifier.height(8.dp))

                // #96 Tracking-Free Share Link Cleaner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Strip Tracking Params on Share",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = settings.stripTrackingOnShare,
                        onCheckedChange = { onUpdateSettings(settings.copy(stripTrackingOnShare = it)) }
                    )
                }
                OutlinedTextField(
                    value = rawUrlInput,
                    onValueChange = {
                        rawUrlInput = it
                        copyFeedback = ""
                    },
                    label = { Text("Paste URL to strip si=, pp=, utm_*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (cleanedPreview.valid && rawUrlInput.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = cleanedPreview.cleaned,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Clean URL", cleanedPreview.cleaned))
                            copyFeedback = if (cleanedPreview.removedParams.isNotEmpty()) {
                                "Removed: ${cleanedPreview.removedParams.joinToString(", ")}"
                            } else {
                                "Copied clean link."
                            }
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .heightIn(min = 48.dp)
                    ) { Text("Copy Clean URL") }
                    if (copyFeedback.isNotEmpty()) {
                        Text(
                            text = copyFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // #97, #98, #99 Admin Telemetry, Schedule & Latency Canvas Chart
                if (isAdminAuthorized) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { telemetryExpanded = !telemetryExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Admin Telemetry & Schedule",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Icon(
                            imageVector = if (telemetryExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle Admin Telemetry"
                        )
                    }

                    if (telemetryExpanded) {
                        // #97 Anonymized feature counters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Anonymized Counters (Zero PII)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    Batch10SystemManager.resetFeatureUsageStats(context)
                                    telemetryTick += 1
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Reset") }
                        }
                        if (usageStats.isEmpty()) {
                            Text(
                                text = "No feature events recorded yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                usageStats.forEach { (k, v) ->
                                    Text(
                                        text = "$k: $v",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // #98 Announcement Schedule quick controls
                        Text(
                            text = "Announcement Schedule (${if (announcementEnabled) "Banner ON" else "Banner OFF"})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    onUpdateSettings(
                                        settings.copy(
                                            announcementStartAtMs = now,
                                            announcementEndAtMs = now + 24L * 3600_000L
                                        )
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("24h Window") }
                            OutlinedButton(
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    onUpdateSettings(
                                        settings.copy(
                                            announcementStartAtMs = now,
                                            announcementEndAtMs = now + 7L * 24L * 3600_000L
                                        )
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("7d Window") }
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings(settings.copy(announcementStartAtMs = 0L, announcementEndAtMs = 0L))
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Clear Window") }
                        }

                        Spacer(Modifier.height(8.dp))

                        // #99 Worker Latency & Error History Chart (Compose Canvas)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "24h Worker Latency (${latencyStats.count} req)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        onProbeLatency()
                                        telemetryTick += 1
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Probe") }
                                OutlinedButton(
                                    onClick = {
                                        Batch10SystemManager.clearLatencySamples(context)
                                        telemetryTick += 1
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Clear") }
                            }
                        }
                        Text(
                            text = "Avg: ${latencyStats.avgMs}ms · P95: ${latencyStats.p95Ms}ms · Err: ${latencyStats.errorRatePct}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        val lineColor = MaterialTheme.colorScheme.primary
                        if (latencyStats.samples.isNotEmpty()) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(76.dp)
                                    .background(Color(0xFF0B0B10), RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            ) {
                                val samples = latencyStats.samples
                                val maxVal = maxOf(200L, latencyStats.maxMs).toFloat()
                                val path = Path()
                                samples.forEachIndexed { idx, s ->
                                    val x = if (samples.size == 1) size.width / 2f else (idx.toFloat() / (samples.size - 1)) * size.width
                                    val y = size.height - 6f - (s.latencyMs / maxVal).coerceIn(0f, 1f) * (size.height - 14f)
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    if (!s.ok) {
                                        drawCircle(color = Color(0xFFFB7185), radius = 4f, center = Offset(x, y))
                                    }
                                }
                                drawPath(path = path, color = lineColor, style = Stroke(width = 3f))
                            }
                        } else {
                            Text(
                                text = "No live Worker latency samples recorded in the last 24h.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
