package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.CountryFilter
import com.example.model.MediaItem
import com.example.util.AppStrings
import com.example.util.UrlSecurity

@Composable
fun PersonalAiBotPane(
    config: AiConfig,
    messages: List<AiChatMessage>,
    isLoading: Boolean,
    errorMessage: String?,
    onUpdateConfig: (AiConfig) -> Unit,
    onTestApiKey: ((String) -> Unit) -> Unit = {},
    onSendPrompt: (String) -> Unit,
    onCancelRequest: () -> Unit,
    onClearChat: () -> Unit = {},
    onPlayMedia: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit,
    language: AppLanguage = AppLanguage.EN,
    countryFilter: CountryFilter = CountryFilter.BD,
    modifier: Modifier = Modifier
) {
    var showConfig by remember { mutableStateOf(false) }
    var revealApiKey by remember { mutableStateOf(false) }
    var keyTestStatus by remember { mutableStateOf<String?>(null) }
    var isTestingKey by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf("") }

    val customUrlValidation = remember(config.provider, config.customEndpoint) {
        if (config.provider == AiProvider.CUSTOM && config.customEndpoint.isNotBlank()) {
            UrlSecurity.validateStrictHttpsUrl(config.customEndpoint)
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.name.ifBlank { "A4IF Assistant" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (config.apiKey.isBlank()) {
                            "Built-in AI • ${countryFilter.flag} ${countryFilter.label}"
                        } else {
                            "${config.provider.label} • ${countryFilter.flag} ${countryFilter.label}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("ai_clear_chat_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear AI chat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showConfig = !showConfig }
                        .testTag("ai_config_toggle_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_ai_config),
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Settings", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Collapsible AI Configuration Panel
        AnimatedVisibility(visible = showConfig) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = config.name,
                        onValueChange = { onUpdateConfig(config.copy(name = it)) },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AiProvider.entries) { provider ->
                            FilterChip(
                                selected = config.provider == provider,
                                onClick = {
                                    onUpdateConfig(
                                        config.copy(
                                            provider = provider,
                                            model = provider.defaultModel
                                        )
                                    )
                                },
                                label = { Text(provider.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }

                    if (config.provider == AiProvider.CUSTOM) {
                        OutlinedTextField(
                            value = config.customEndpoint,
                            onValueChange = { onUpdateConfig(config.copy(customEndpoint = it)) },
                            label = { Text("Custom Endpoint (Strict https://)") },
                            placeholder = { Text("https://api.example.com/v1/chat/completions") },
                            isError = customUrlValidation?.valid == false,
                            supportingText = {
                                if (customUrlValidation?.valid == false) {
                                    Text(customUrlValidation.reason.orEmpty())
                                } else {
                                    Text("Blocks http://, localhost, and private/local IPs.")
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_endpoint_input")
                        )
                    }

                    if (config.provider == AiProvider.GEMINI) {
                        val geminiModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(geminiModels) { modelId ->
                                FilterChip(
                                    selected = config.model == modelId,
                                    onClick = { onUpdateConfig(config.copy(model = modelId)) },
                                    label = { Text(modelId, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                    )
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = config.model,
                        onValueChange = { onUpdateConfig(config.copy(model = it)) },
                        label = { Text("Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = config.apiKey,
                        onValueChange = {
                            keyTestStatus = null
                            onUpdateConfig(config.copy(apiKey = it))
                        },
                        label = { Text("Optional Personal API Key") },
                        placeholder = { Text("Leave blank to use built-in AI") },
                        visualTransformation = if (revealApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { revealApiKey = !revealApiKey }) {
                                Icon(
                                    imageVector = if (revealApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (revealApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        supportingText = {
                            Text("Optional: leave blank to use built-in TRICK A4IF AI automatically.")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                isTestingKey = true
                                keyTestStatus = if (config.apiKey.isBlank()) {
                                    "Testing built-in AI connection…"
                                } else {
                                    "Testing API key…"
                                }
                                onTestApiKey { msg ->
                                    isTestingKey = false
                                    keyTestStatus = msg
                                }
                            },
                            enabled = !isTestingKey,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.testTag("ai_test_key_btn")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isTestingKey -> "Testing…"
                                    config.apiKey.isBlank() -> "Test Auto AI"
                                    else -> "Test API Key"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        if (!keyTestStatus.isNullOrBlank()) {
                            Text(
                                text = keyTestStatus.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    val quickPrompts = remember(countryFilter, language) {
                        when (countryFilter) {
                            CountryFilter.IN -> listOf(
                                "Find verified Bollywood & Hindi songs trending in India",
                                "Check if a new Hindi movie on YouTube is official or fake clickbait",
                                "How can I tell if a YouTube movie upload is fake?",
                                "Explain YouTube Shorts & monetization rules"
                            )
                            CountryFilter.ALL -> listOf(
                                "Find verified trending videos worldwide",
                                "Check if a newly released movie is officially on YouTube",
                                "How does YouTube Content ID and copyright work?",
                                "Best Google Search tips for finding official channels"
                            )
                            CountryFilter.BD -> listOf(
                                "Find verified Bangla Natok & Bangladeshi songs",
                                "Check if a new Bangla movie on YouTube is official or fake",
                                "How to spot fake movie thumbnails on YouTube?",
                                "Best verified Bangladeshi tech & news channels"
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = AppStrings.aiGreeting(language),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Text(
                            text = "${countryFilter.flag} Quick Actions (${countryFilter.label})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        quickPrompts.forEachIndexed { idx, qp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !isLoading) { onSendPrompt(qp) }
                                    .testTag("ai_quick_prompt_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = qp,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (msg.isUser) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (msg.isUser) 28.dp else 0.dp,
                            end = if (msg.isUser) 0.dp else 12.dp
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.isUser) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )

                        if (msg.candidates.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                msg.candidates.forEach { item ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${item.channel}${if (item.durationText.isNotBlank()) " • ${item.durationText}" else ""}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .widthIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onPlayMedia(item) }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Filled.PlayArrow,
                                                        contentDescription = stringResource(R.string.cd_play),
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .widthIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onAddToPlaylist(item) }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.PlaylistAdd,
                                                        contentDescription = "Add to playlist",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onDownloadMedia(item, "mp4") }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Download,
                                                        contentDescription = stringResource(R.string.cd_download_mp4),
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text("MP4", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onDownloadMedia(item, "mp3") }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Filled.MusicNote,
                                                        contentDescription = stringResource(R.string.cd_download_mp3),
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text("MP3", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prompt Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                placeholder = { Text("Ask AI to find & play…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (promptText.isNotBlank() && !isLoading) {
                            onSendPrompt(promptText)
                            promptText = ""
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input")
            )

            if (isLoading) {
                IconButton(
                    onClick = onCancelRequest,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.secondary)
                        .testTag("ai_cancel_btn")
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.cd_ai_cancel),
                        tint = MaterialTheme.colorScheme.onSecondary
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        if (promptText.isNotBlank()) {
                            onSendPrompt(promptText)
                            promptText = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("ai_send_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_ai_send),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}
