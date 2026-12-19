package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.UserAiMemoryProfile
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AppLanguage
import com.example.model.CountryFilter
import com.example.model.MediaItem
import com.example.util.AiAttachmentType
import com.example.util.AiMediaAttachment
import com.example.util.AiMediaAttachmentHelper
import kotlinx.coroutines.launch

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
    modifier: Modifier = Modifier,
    memoryProfile: UserAiMemoryProfile = UserAiMemoryProfile(),
    onSendPromptWithMedia: ((String, AiMediaAttachment?) -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
    onOpenYouTubeVideoId: ((String) -> Unit)? = null,
    onAddMemoryFact: (String) -> Unit = {},
    onRemoveMemoryFact: (String) -> Unit = {},
    onClearMemory: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showConfig by remember { mutableStateOf(false) }
    var showMemory by remember { mutableStateOf(false) }
    var revealApiKey by remember { mutableStateOf(false) }
    var keyTestStatus by remember { mutableStateOf<String?>(null) }
    var isTestingKey by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<AiMediaAttachment?>(null) }
    var isDecodingAttachment by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isDecodingAttachment = true
            scope.launch {
                val res = AiMediaAttachmentHelper.loadPhotoAttachment(context, uri)
                isDecodingAttachment = false
                res.onSuccess { pendingAttachment = it }
                    .onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Could not load photo", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isDecodingAttachment = true
            scope.launch {
                val res = AiMediaAttachmentHelper.loadVideoAttachment(context, uri)
                isDecodingAttachment = false
                res.onSuccess { pendingAttachment = it }
                    .onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Could not load video", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    fun dispatchMessage() {
        val clean = promptText.trim()
        val att = pendingAttachment
        if ((clean.isEmpty() && att == null) || isLoading) return
        promptText = ""
        pendingAttachment = null
        if (onSendPromptWithMedia != null) {
            onSendPromptWithMedia(clean, att)
        } else {
            onSendPrompt(clean.ifBlank { "Analyze attached media" })
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Dedicated AI Bot Header Card with Full-Screen Launcher
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = config.name.ifBlank { "A4IF AI Assistant" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Unlimited • Photo/Video • Trained (${memoryProfile.conversationCount})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onOpenFullScreen != null) {
                        Button(
                            onClick = onOpenFullScreen,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_fullscreen_ai_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInFull,
                                contentDescription = "Open Full Screen AI Bot",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Full Screen", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(
                        onClick = {
                            showMemory = !showMemory
                            if (showMemory) showConfig = false
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "AI Self-Training Memory",
                            tint = if (showMemory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            showConfig = !showConfig
                            if (showConfig) showMemory = false
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "AI Settings",
                            tint = if (showConfig) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear AI Chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = showMemory) {
            AiSelfTrainingMemoryCard(
                profile = memoryProfile,
                onAddFact = onAddMemoryFact,
                onRemoveFact = onRemoveMemoryFact,
                onClearMemory = onClearMemory
            )
        }

        AnimatedVisibility(visible = showConfig) {
            AiEngineSettingsCard(
                config = config,
                revealApiKey = revealApiKey,
                onToggleReveal = { revealApiKey = !revealApiKey },
                isTestingKey = isTestingKey,
                keyTestStatus = keyTestStatus,
                onUpdateConfig = {
                    onUpdateConfig(it)
                    keyTestStatus = null
                },
                onTestKey = {
                    isTestingKey = true
                    keyTestStatus = null
                    onTestApiKey { result ->
                        isTestingKey = false
                        keyTestStatus = result
                    }
                }
            )
        }

        // Chat Stream
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                AiEmptyStudioWelcome(
                    botName = config.name.ifBlank { "A4IF AI Assistant" },
                    memoryProfile = memoryProfile,
                    countryFilter = countryFilter,
                    onQuickPrompt = { promptText = it },
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideo = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        RichAiChatBubble(
                            msg = msg,
                            botName = config.name.ifBlank { "A4IF AI" },
                            onPlayMedia = onPlayMedia,
                            onPlayAudio = onPlayMedia,
                            onOpenUrl = { url ->
                                openAiUrlSafely(
                                    context = context,
                                    url = url,
                                    onPlayYouTubeId = { ytId ->
                                        if (onOpenYouTubeVideoId != null) {
                                            onOpenYouTubeVideoId(ytId)
                                        } else {
                                            onPlayMedia(
                                                MediaItem(
                                                    id = ytId,
                                                    title = "YouTube Video ($ytId)",
                                                    channel = "Verified Link",
                                                    thumbnailUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
                                                )
                                            )
                                        }
                                    }
                                )
                            },
                            onAddToPlaylist = onAddToPlaylist,
                            onDownloadMedia = onDownloadMedia
                        )
                    }
                    if (isLoading) {
                        item(key = "pane_ai_loading") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Thinking & verifying links...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        AnimatedVisibility(visible = pendingAttachment != null || isDecodingAttachment) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isDecodingAttachment) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Loading media...", style = MaterialTheme.typography.labelSmall)
                    } else {
                        val att = pendingAttachment
                        if (att != null) {
                            Image(
                                bitmap = att.previewBitmap.asImageBitmap(),
                                contentDescription = att.summaryLabel,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = att.summaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { pendingAttachment = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove attachment", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Photo/Video Upload Bar + Unlimited Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Attach Photo", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Photo", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = {
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.VideoFile, contentDescription = "Attach Video", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Video", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (onOpenFullScreen != null) {
                Text(
                    text = "Expand ↗",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenFullScreen() }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                placeholder = {
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "মুভি লিংক, প্রশ্ন, বা ছবি/ভিডিও পাঠান..."
                        } else {
                            "Ask AI, request movie links, or attach media..."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { dispatchMessage() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input")
            )
            if (isLoading) {
                IconButton(
                    onClick = onCancelRequest,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                        .testTag("ai_stop_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop AI", tint = MaterialTheme.colorScheme.onError)
                }
            } else {
                IconButton(
                    onClick = { dispatchMessage() },
                    enabled = promptText.isNotBlank() || pendingAttachment != null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (promptText.isNotBlank() || pendingAttachment != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt",
                        tint = if (promptText.isNotBlank() || pendingAttachment != null) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
