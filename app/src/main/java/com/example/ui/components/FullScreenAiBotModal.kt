package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AiAssistantClient
import com.example.data.UserAiMemoryProfile
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.CountryFilter
import com.example.model.MediaItem
import com.example.util.AiAttachmentType
import com.example.util.AiMediaAttachment
import com.example.util.AiMediaAttachmentHelper
import com.example.util.UrlSecurity
import kotlinx.coroutines.launch

/**
 * Dedicated Full-Screen AI Bot Studio Overlay:
 * - Zero-permission Photo & Video upload (Android Photo Picker + MediaMetadataRetriever keyframes)
 * - Unlimited multi-turn chat with clickable verified movie/video links
 * - Per-user self-training memory studio (view, add facts, reset)
 * - Full-screen native BackHandler support
 */
@Composable
fun FullScreenAiBotModal(
    config: AiConfig,
    messages: List<AiChatMessage>,
    isLoading: Boolean,
    errorMessage: String?,
    memoryProfile: UserAiMemoryProfile,
    initialDraft: String = "",
    onConsumeDraft: () -> Unit = {},
    onClose: () -> Unit,
    onUpdateConfig: (AiConfig) -> Unit,
    onTestApiKey: ((String) -> Unit) -> Unit = {},
    onSendPromptWithMedia: (String, AiMediaAttachment?) -> Unit,
    onCancelRequest: () -> Unit,
    onClearChat: () -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onPlayMediaAudio: (MediaItem) -> Unit = onPlayMedia,
    onOpenYouTubeVideoId: (String) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit,
    onAddMemoryFact: (String) -> Unit,
    onRemoveMemoryFact: (String) -> Unit,
    onClearMemory: () -> Unit,
    language: AppLanguage = AppLanguage.EN,
    countryFilter: CountryFilter = CountryFilter.BD,
    dailyAiChatLimit: Int = 5,
    dailyAiUsedCount: Int = 0
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var promptText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<AiMediaAttachment?>(null) }
    var isDecodingAttachment by remember { mutableStateOf(false) }
    var showConfigPanel by remember { mutableStateOf(false) }
    var showMemoryPanel by remember { mutableStateOf(false) }
    var revealApiKey by remember { mutableStateOf(false) }
    var keyTestStatus by remember { mutableStateOf<String?>(null) }
    var isTestingKey by remember { mutableStateOf(false) }

    LaunchedEffect(initialDraft) {
        if (initialDraft.isNotBlank()) {
            promptText = initialDraft
            onConsumeDraft()
        }
    }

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
                res.onSuccess { attachment ->
                    pendingAttachment = attachment
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Could not load photo",
                        Toast.LENGTH_SHORT
                    ).show()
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
                res.onSuccess { attachment ->
                    pendingAttachment = attachment
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Could not load video",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun submitCurrentMessage() {
        val text = promptText.trim()
        val att = pendingAttachment
        if ((text.isEmpty() && att == null) || isLoading) return
        promptText = ""
        pendingAttachment = null
        onSendPromptWithMedia(text, att)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fullscreen_ai_bot_modal"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sleek Full-Screen Top App Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fullscreen_ai_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Close Full-Screen AI Assistant",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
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
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = config.name.ifBlank { "A4IF AI Assistant" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val remainingFree = if (dailyAiChatLimit <= 0) Int.MAX_VALUE else (dailyAiChatLimit - dailyAiUsedCount).coerceAtLeast(0)
                            val quotaBadgeText = if (dailyAiChatLimit <= 0) "FREE" else "$remainingFree/$dailyAiChatLimit FREE"
                            val quotaExhausted = dailyAiChatLimit > 0 && remainingFree == 0
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (quotaExhausted) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = quotaBadgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (quotaExhausted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("fullscreen_ai_quota_badge")
                                )
                            }
                        }
                        Text(
                            text = "Photo + Video AI • Built by TRICK A4IF • 100% Free",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            showMemoryPanel = !showMemoryPanel
                            if (showMemoryPanel) showConfigPanel = false
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fullscreen_ai_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "Self-Training AI Memory",
                            tint = if (showMemoryPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            showConfigPanel = !showConfigPanel
                            if (showConfigPanel) showMemoryPanel = false
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fullscreen_ai_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "AI Engine Settings",
                            tint = if (showConfigPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("fullscreen_ai_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear AI Chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Expandable Self-Training Memory Panel
            AnimatedVisibility(visible = showMemoryPanel) {
                AiSelfTrainingMemoryCard(
                    profile = memoryProfile,
                    onAddFact = onAddMemoryFact,
                    onRemoveFact = onRemoveMemoryFact,
                    onClearMemory = onClearMemory,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // Expandable Free AI & Custom Key Settings Panel
            AnimatedVisibility(visible = showConfigPanel) {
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
                        onTestApiKey { res ->
                            isTestingKey = false
                            keyTestStatus = res
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // Main Conversation Stream (Unlimited)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    AiEmptyStudioWelcome(
                        botName = config.name.ifBlank { "A4IF AI Assistant" },
                        memoryProfile = memoryProfile,
                        countryFilter = countryFilter,
                        onQuickPrompt = { suggestion ->
                            promptText = suggestion
                        },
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            RichAiChatBubble(
                                msg = msg,
                                botName = config.name.ifBlank { "A4IF AI" },
                                onPlayMedia = { item ->
                                    onClose()
                                    onPlayMedia(item)
                                },
                                onPlayAudio = { item ->
                                    onPlayMediaAudio(item)
                                },
                                onOpenUrl = { url ->
                                    openAiUrlSafely(
                                        context = context,
                                        url = url,
                                        onPlayYouTubeId = { ytId ->
                                            onOpenYouTubeVideoId(ytId)
                                        }
                                    )
                                },
                                onAddToPlaylist = onAddToPlaylist,
                                onDownloadMedia = onDownloadMedia
                            )
                        }
                        if (isLoading) {
                            item(key = "ai_typing_indicator") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = if (language == AppLanguage.BN) {
                                                "উত্তর ও ভেরিফাইড লিংক তৈরি হচ্ছে..."
                                            } else {
                                                "Thinking & verifying real links..."
                                            },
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

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live Attachment Preview Pill (Photo or Video keyframes)
            AnimatedVisibility(visible = pendingAttachment != null || isDecodingAttachment) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isDecodingAttachment) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Preparing media frames for AI vision...",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            val att = pendingAttachment
                            if (att != null) {
                                Image(
                                    bitmap = att.previewBitmap.asImageBitmap(),
                                    contentDescription = att.summaryLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (att.type == AiAttachmentType.VIDEO) "Video Attached" else "Photo Attached",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = att.summaryLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { pendingAttachment = null },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove attachment",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Composer with Photo Upload + Video Upload + Unlimited Input + Send/Stop
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_upload_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Upload Photo",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Photo", style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_upload_video_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VideoFile,
                                contentDescription = "Upload Video",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Video", style = MaterialTheme.typography.labelSmall)
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Text(
                            text = "${messages.size} msgs • Unlimited",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            placeholder = {
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "যেকোনো প্রশ্ন, মুভির লিংক, বা ছবি/ভিডিও পাঠান..."
                                    } else {
                                        "Ask anything, request movie links, or attach photo/video..."
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitCurrentMessage() }),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fullscreen_ai_prompt_input")
                        )

                        if (isLoading) {
                            IconButton(
                                onClick = onCancelRequest,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                                    .testTag("fullscreen_ai_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop AI",
                                    tint = MaterialTheme.colorScheme.onError
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { submitCurrentMessage() },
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
                                    .testTag("fullscreen_ai_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send to AI",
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
        }
    }
}

@Composable
internal fun AiEmptyStudioWelcome(
    botName: String,
    memoryProfile: UserAiMemoryProfile,
    countryFilter: CountryFilter,
    onQuickPrompt: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit
) {
    val quickPrompts = remember(countryFilter) {
        when (countryFilter) {
            CountryFilter.BD -> listOf(
                "Bangla new full movie official link dao",
                "Best Bangla Natok 2025 link",
                "Explain this photo or video for me",
                "Mone rakho ami action ar thriller movie pochondo kori"
            )
            CountryFilter.IN -> listOf(
                "Hindi superhit full movie official YouTube link",
                "South Indian dubbed action movie link",
                "Explain this photo or video for me",
                "Remember I prefer Hindi thriller & sci-fi movies"
            )
            CountryFilter.ALL -> listOf(
                "Find verified full movie official YouTube links",
                "Best sci-fi & action trailers 2025",
                "Explain this photo or video for me",
                "Remember my favorite topics for future chats"
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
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
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        item {
            Text(
                text = botName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Unlimited Chat • Verified Movie Links • Photo & Video Analysis • Self-Learning Memory",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (memoryProfile.conversationCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Self-Trained on ${memoryProfile.conversationCount} conversations • ${memoryProfile.totalSignals} learned signals",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPickPhoto() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Upload Photo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("Ask AI about any image", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPickVideo() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideoFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column {
                            Text("Upload Video", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("Multi-frame video AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Try asking:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                quickPrompts.forEach { sample ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onQuickPrompt(sample) }
                    ) {
                        Text(
                            text = sample,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RichAiChatBubble(
    msg: AiChatMessage,
    botName: String,
    onPlayMedia: (MediaItem) -> Unit,
    onPlayAudio: (MediaItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (msg.isUser) 16.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 16.dp
            ),
            color = if (msg.isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            },
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (msg.isUser) "You" else botName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (msg.isUser) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    if (!msg.providerBadge.isNullOrBlank() && !msg.isUser) {
                        Text(
                            text = "• ${msg.providerBadge}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!msg.attachmentLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (msg.attachmentType == "video") Icons.Filled.VideoFile else Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = msg.attachmentLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                ClickableAiResponseText(
                    text = msg.text,
                    textColor = if (msg.isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    linkColor = MaterialTheme.colorScheme.primary,
                    onUrlClick = onOpenUrl
                )

                // Quick clickable link pills if reply contains URLs
                val extractedUrls = remember(msg.text) {
                    if (msg.isUser) emptyList() else AiAssistantClient.extractUrlsFromText(msg.text)
                }
                if (extractedUrls.isNotEmpty() && msg.candidates.isEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(extractedUrls.take(4)) { url ->
                            val isYt = AiAssistantClient.extractYouTubeVideoId(url) != null
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier.clickable { onOpenUrl(url) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isYt) Icons.Filled.PlayArrow else Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isYt) "Play In App" else "Open Link",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Rich Verified Playable Movie/Video Cards
        if (msg.candidates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                msg.candidates.forEach { item ->
                    AiVerifiedMovieCard(
                        item = item,
                        onPlayInApp = { onPlayMedia(item) },
                        onPlayAudio = { onPlayAudio(item) },
                        onOpenExternal = {
                            onOpenUrl("https://www.youtube.com/watch?v=${item.id}")
                        },
                        onCopyLink = {
                            val url = "https://www.youtube.com/watch?v=${item.id}"
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Movie Link", url))
                            Toast.makeText(context, "Link copied!", Toast.LENGTH_SHORT).show()
                        },
                        onDownloadMp4 = { onDownloadMedia(item, "MP4") },
                        onDownloadMp3 = { onDownloadMedia(item, "MP3") },
                        onAddToPlaylist = { onAddToPlaylist(item) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ClickableAiResponseText(
    text: String,
    textColor: Color,
    linkColor: Color,
    onUrlClick: (String) -> Unit
) {
    val urlRegex = remember {
        Regex("(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)", RegexOption.IGNORE_CASE)
    }
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var lastIndex = 0
            for (match in urlRegex.findAll(text)) {
                val start = match.range.first
                val rawUrl = match.value.trimEnd('.', ',', ';', ')', ']', '>', '"', '\'')
                val end = start + rawUrl.length
                if (start > lastIndex) {
                    append(text.substring(lastIndex, start))
                }
                withLink(
                    LinkAnnotation.Clickable(
                        tag = rawUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { onUrlClick(rawUrl) }
                    )
                ) {
                    append(rawUrl)
                }
                lastIndex = end
            }
            if (lastIndex < text.length) {
                append(text.substring(lastIndex))
            }
        }
    }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        color = textColor
    )
}

@Composable
internal fun AiVerifiedMovieCard(
    item: MediaItem,
    onPlayInApp: () -> Unit,
    onPlayAudio: () -> Unit,
    onOpenExternal: () -> Unit,
    onCopyLink: () -> Unit,
    onDownloadMp4: () -> Unit,
    onDownloadMp3: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                RoundedCornerShape(14.dp)
            )
            .clickable { onPlayInApp() }
            .testTag("ai_movie_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AsyncImage(
                        model = item.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg" },
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.durationText.isNotBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = item.durationText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.channel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.isVerifiedChannel || item.isOfficialChannel) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Verified Channel",
                                tint = Color(0xFF22C55E),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Text(
                        text = "https://www.youtube.com/watch?v=${item.id}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Button(
                        onClick = onPlayInApp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_movie_play_${item.id}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play In App", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onCopyLink,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy Link", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onPlayAudio,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("MP3", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onDownloadMp4,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("MP4", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onDownloadMp3,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Audio", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onAddToPlaylist,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onOpenExternal,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiSelfTrainingMemoryCard(
    profile: UserAiMemoryProfile,
    onAddFact: (String) -> Unit,
    onRemoveFact: (String) -> Unit,
    onClearMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var customNote by remember { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_self_training_memory_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Self-Training User Memory",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${profile.conversationCount} chats learned",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (profile.favoriteGenres.isNotEmpty()) {
                Text(
                    text = "Learned Tastes: ${profile.favoriteGenres.joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (profile.displayName.isNotBlank()) {
                Text(
                    text = "Name: ${profile.displayName} • Style: ${profile.preferredLanguage.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (profile.learnedFacts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(profile.learnedFacts) { fact ->
                        FilterChip(
                            selected = true,
                            onClick = { onRemoveFact(fact) },
                            label = {
                                Text(
                                    text = "$fact ×",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it },
                    placeholder = { Text("Teach AI a preference (e.g. Bangla action movies)", maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_memory_fact_input")
                )
                Button(
                    onClick = {
                        if (customNote.isNotBlank()) {
                            onAddFact(customNote.trim())
                            customNote = ""
                        }
                    },
                    enabled = customNote.isNotBlank(),
                    modifier = Modifier.testTag("ai_memory_add_button")
                ) {
                    Text("Train")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onClearMemory,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Reset Memory", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun AiEngineSettingsCard(
    config: AiConfig,
    revealApiKey: Boolean,
    onToggleReveal: () -> Unit,
    isTestingKey: Boolean,
    keyTestStatus: String?,
    onUpdateConfig: (AiConfig) -> Unit,
    onTestKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeModels = remember(config.provider) {
        when (config.provider) {
            AiProvider.GEMINI -> listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash")
            AiProvider.CLAUDE -> listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest")
            AiProvider.OPENAI -> listOf("gpt-4o-mini", "gpt-4o")
            AiProvider.CUSTOM -> listOf("llama-3.3-70b-versatile", "deepseek-chat", "gpt-4o-mini")
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Free Zero-Key AI Pool (18+ Routes Active)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Auto-rotates Firebase AI (Gemini 4 Hydrogen, 3.5 Flash Lite, 3.8 Flash), Cloud AI Relay, OVH Open-Source, Pollinations & HuggingFace Spaces — no key required!",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AiProvider.entries) { p ->
                    FilterChip(
                        selected = config.provider == p,
                        onClick = { onUpdateConfig(config.copy(provider = p, model = p.defaultModel)) },
                        label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(activeModels) { m ->
                    FilterChip(
                        selected = config.model == m,
                        onClick = { onUpdateConfig(config.copy(model = m)) },
                        label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            OutlinedTextField(
                value = config.model,
                onValueChange = { onUpdateConfig(config.copy(model = it)) },
                label = { Text("Active Model ID (Editable)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_model_id_input")
            )

            OutlinedTextField(
                value = config.apiKey,
                onValueChange = { onUpdateConfig(config.copy(apiKey = it)) },
                label = { Text("Optional Personal API Key (Leave blank for Free Pool)") },
                singleLine = true,
                visualTransformation = if (revealApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = onToggleReveal,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (revealApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle API key visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_api_key_input")
            )

            if (config.provider == AiProvider.CUSTOM) {
                Text(
                    text = "Quick Custom Endpoint Presets",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AiAssistantClient.CUSTOM_ENDPOINT_PRESETS) { preset ->
                        val isPresetSelected = config.customEndpoint.trim()
                            .equals(preset.endpointUrl, ignoreCase = true)
                        FilterChip(
                            selected = isPresetSelected,
                            onClick = {
                                onUpdateConfig(
                                    config.copy(
                                        customEndpoint = preset.endpointUrl,
                                        model = preset.defaultModel,
                                        customHeadersRaw = preset.sampleHeaders.ifBlank { config.customHeadersRaw }
                                    )
                                )
                            },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                val normalizedEndpoint = AiAssistantClient.normalizeOpenAiCompatibleEndpoint(config.customEndpoint)
                val urlCheck = UrlSecurity.validateStrictHttpsUrl(normalizedEndpoint)
                OutlinedTextField(
                    value = config.customEndpoint,
                    onValueChange = { onUpdateConfig(config.copy(customEndpoint = it)) },
                    label = { Text("Custom HTTPS Base URL or /chat/completions") },
                    singleLine = true,
                    isError = config.customEndpoint.isNotBlank() && !urlCheck.valid,
                    supportingText = if (config.customEndpoint.isNotBlank()) {
                        {
                            Text(
                                text = if (!urlCheck.valid) {
                                    urlCheck.reason ?: "Enter a valid public https:// URL"
                                } else if (normalizedEndpoint != config.customEndpoint.trim()) {
                                    "Resolved: $normalizedEndpoint"
                                } else {
                                    "Strict HTTPS OpenAI-compatible endpoint ready"
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_ai_endpoint_input")
                )

                OutlinedTextField(
                    value = config.customHeadersRaw,
                    onValueChange = { onUpdateConfig(config.copy(customHeadersRaw = it)) },
                    label = { Text("Optional Headers (Key: Value per line)") },
                    placeholder = { Text("X-Title: TRICK A4IF TUBE") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_ai_headers_input")
                )
            }

            if (config.apiKey.isNotBlank() || config.provider == AiProvider.CUSTOM) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            onUpdateConfig(config.copy(bypassFreePoolFallback = !config.bypassFreePoolFallback))
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Strict Custom Mode (Disable Free Fallback)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Surface exact endpoint/auth errors instead of falling back to the free pool",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.bypassFreePoolFallback,
                        onCheckedChange = {
                            onUpdateConfig(config.copy(bypassFreePoolFallback = it))
                        },
                        modifier = Modifier.testTag("custom_ai_strict_switch")
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTestKey,
                    enabled = !isTestingKey,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_test_connection_button")
                ) {
                    Text(if (isTestingKey) "Testing..." else "Test AI Connection")
                }
                if (!keyTestStatus.isNullOrBlank()) {
                    Text(
                        text = keyTestStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

internal fun openAiUrlSafely(
    context: Context,
    url: String,
    onPlayYouTubeId: (String) -> Unit
) {
    val cleanUrl = url.trim()
    val ytId = AiAssistantClient.extractYouTubeVideoId(cleanUrl)
    if (!ytId.isNullOrBlank()) {
        onPlayYouTubeId(ytId)
        return
    }
    val safeCheck = UrlSecurity.validateStrictHttpsUrl(cleanUrl)
    val targetUrl = if (safeCheck.valid && !safeCheck.normalizedUrl.isNullOrBlank()) {
        safeCheck.normalizedUrl
    } else if (cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.startsWith("http://", ignoreCase = true)) {
        cleanUrl
    } else {
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Link", targetUrl))
        Toast.makeText(context, "Copied link to clipboard", Toast.LENGTH_SHORT).show()
    }
}
