package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.PhoneAndroid
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppUpdateService
import com.example.data.PlaylistWithItems
import com.example.firebase.AppControllerConfig
import com.example.model.AiChatMessage
import com.example.model.AiConfig
import com.example.model.AppLanguage
import com.example.model.AppUpdateState
import com.example.model.CountryFilter
import com.example.model.DownloadDestination
import com.example.model.DownloadQuality
import com.example.model.DrawerTab
import com.example.model.DubVoiceGender
import com.example.model.EqPreset
import com.example.model.FaceBlurMode
import com.example.model.MediaItem
import com.example.model.SafetySettings
import com.example.model.ThemeMode
import com.example.util.AppStrings
import com.example.util.ZoneCatalog

@Composable
fun SlideDrawerContent(
    activeZoneId: String,
    customTopicLock: String,
    safety: SafetySettings,
    playlists: List<PlaylistWithItems>,
    selectedPlaylistId: Long?,
    aiConfig: AiConfig,
    aiMessages: List<AiChatMessage>,
    isAiLoading: Boolean,
    aiError: String?,
    onCloseDrawer: () -> Unit,
    onSelectZone: (String) -> Unit,
    onChangeCustomTopicLock: (String) -> Unit,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit,
    onPinSubmit: (String) -> String?,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onPlayPlaylistSequentially: (PlaylistWithItems, Int) -> Unit,
    onPlayPlaylistShuffled: (PlaylistWithItems) -> Unit,
    onMovePlaylistItem: (PlaylistWithItems, Int, Int) -> Unit,
    onRemovePlaylistItem: (Long) -> Unit,
    sleepTimerRemainingSec: Int?,
    sleepTimerEndOfVideo: Boolean = false,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfVideo: (Boolean) -> Unit = {},
    onExtendSleepTimer: (Int) -> Unit = {},
    onUpdateAiConfig: (AiConfig) -> Unit,
    onSendAiPrompt: (String) -> Unit,
    onCancelAiRequest: () -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onDownloadMedia: (MediaItem, String) -> Unit,
    onTogglePriorityChannel: (String) -> Unit = {},
    controllerConfig: AppControllerConfig = AppControllerConfig(),
    customLogoVersion: Long = 0L,
    onTestAiApiKey: ((String) -> Unit) -> Unit = {},
    appUpdateState: AppUpdateState = AppUpdateState(),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDownload: (String) -> Unit = {},
    onOpenUpdateDetails: () -> Unit = {},
    onOpenHiddenController: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(DrawerTab.ZONES) }
    var secretTapCount by remember { mutableStateOf(0) }
    var lastSecretTapMs by remember { mutableStateOf(0L) }
    val features = controllerConfig.features

    LaunchedEffect(activeTab, features.zones, features.playlists, features.aiAssistant) {
        if ((activeTab == DrawerTab.ZONES && !features.zones) ||
            (activeTab == DrawerTab.PLAYLISTS && !features.playlists) ||
            (activeTab == DrawerTab.AI_BOT && !features.aiAssistant)
        ) {
            activeTab = DrawerTab.SAFETY
        }
    }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.76f)
            .widthIn(max = 280.dp)
            .testTag("slide_drawer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (activeTab == DrawerTab.PLAYLISTS && selectedPlaylistId != null) {
                            onSelectPlaylist(null)
                        } else {
                            onCloseDrawer()
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("drawer_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AppBrandLogoBadge(
                    config = controllerConfig,
                    logoVersion = customLogoVersion,
                    sizeDp = 30
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = controllerConfig.appDisplayName.ifBlank { stringResource(R.string.brand_header) },
                        style = MaterialTheme.typography.titleSmall,
                        color = parseAdminAccentColor(
                            controllerConfig.accentColorHex,
                            MaterialTheme.colorScheme.primary
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${controllerConfig.promoTeamName.ifBlank { "TRICK A4IF CYBER TEAM" }} • Ad-Shielded",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("close_drawer_btn")
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_drawer),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (safety.islamicMode) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (safety.islamicMode) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        RoundedCornerShape(12.dp)
                    )
                    .testTag("drawer_islamic_mode_quick_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (safety.islamicMode) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Islamic Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (safety.islamicMode) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (safety.islamicMode) "Educational & Islamic whitelist ON"
                                else if (safety.isLocked) "Unlock PIN in Safety to change"
                                else "Filter music & non-educational feeds",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (safety.islamicMode) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = safety.islamicMode,
                        enabled = !safety.isLocked,
                        onCheckedChange = { checked ->
                            onUpdateSafety { it.copy(islamicMode = checked) }
                        },
                        modifier = Modifier.testTag("drawer_islamic_mode_switch")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (features.zones) {
                    DrawerTabButton(
                        label = "Zones",
                        icon = Icons.Filled.Explore,
                        selected = activeTab == DrawerTab.ZONES,
                        onClick = { activeTab = DrawerTab.ZONES },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_tab_zones")
                    )
                }
                if (features.playlists) {
                    DrawerTabButton(
                        label = "Playlists",
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        selected = activeTab == DrawerTab.PLAYLISTS,
                        onClick = { activeTab = DrawerTab.PLAYLISTS },
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("drawer_tab_playlists")
                    )
                }
                DrawerTabButton(
                    label = "Safety",
                    icon = Icons.Filled.Shield,
                    selected = activeTab == DrawerTab.SAFETY,
                    onClick = { activeTab = DrawerTab.SAFETY },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_tab_safety")
                )
                if (features.aiAssistant) {
                    DrawerTabButton(
                        label = "AI Bot",
                        icon = Icons.Filled.SmartToy,
                        selected = activeTab == DrawerTab.AI_BOT,
                        onClick = { activeTab = DrawerTab.AI_BOT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_tab_ai")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    DrawerTab.ZONES -> ZonesDrawerTab(
                        activeZoneId = activeZoneId,
                        lockedCategoryId = safety.lockedCategoryId,
                        isPinLocked = safety.isLocked,
                        customTopicLock = customTopicLock,
                        onSelectZone = {
                            onSelectZone(it)
                            onCloseDrawer()
                        },
                        onToggleCategoryLock = { zoneId ->
                            if (!safety.isLocked) {
                                val nextLocked = if (safety.lockedCategoryId == zoneId || zoneId == "explore") "" else zoneId
                                onUpdateSafety { it.copy(lockedCategoryId = nextLocked) }
                                if (nextLocked.isNotBlank()) {
                                    onCloseDrawer()
                                }
                            }
                        },
                        onChangeCustomTopicLock = onChangeCustomTopicLock
                    )

                    DrawerTab.PLAYLISTS -> PlaylistsDrawerTab(
                        playlists = playlists,
                        selectedPlaylistId = selectedPlaylistId,
                        onCreatePlaylist = onCreatePlaylist,
                        onRenamePlaylist = onRenamePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                        onSelectPlaylist = onSelectPlaylist,
                        onPlayPlaylistSequentially = { pl, idx ->
                            onPlayPlaylistSequentially(pl, idx)
                            onCloseDrawer()
                        },
                        onPlayPlaylistShuffled = { pl ->
                            onPlayPlaylistShuffled(pl)
                            onCloseDrawer()
                        },
                        onMovePlaylistItem = onMovePlaylistItem,
                        onRemovePlaylistItem = onRemovePlaylistItem
                    )

                    DrawerTab.SAFETY -> SafetyControlsDrawerTab(
                        safety = safety,
                        sleepTimerRemainingSec = sleepTimerRemainingSec,
                        sleepTimerEndOfVideo = sleepTimerEndOfVideo,
                        appUpdateState = appUpdateState,
                        showUpdateChecker = features.updateChecker,
                        apkDownloadOverrideUrl = controllerConfig.apkDownloadUrl,
                        exeDownloadOverrideUrl = controllerConfig.exeDownloadUrl,
                        onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                        onSetSleepTimerEndOfVideo = onSetSleepTimerEndOfVideo,
                        onExtendSleepTimer = onExtendSleepTimer,
                        onUpdateSafety = onUpdateSafety,
                        onTogglePriorityChannel = onTogglePriorityChannel,
                        onPinSubmit = onPinSubmit,
                        onCheckForUpdates = onCheckForUpdates,
                        onOpenUpdateDownload = onOpenUpdateDownload,
                        onOpenUpdateDetails = onOpenUpdateDetails
                    )

                    DrawerTab.AI_BOT -> PersonalAiBotPane(
                        config = aiConfig,
                        messages = aiMessages,
                        isLoading = isAiLoading,
                        errorMessage = aiError,
                        onUpdateConfig = onUpdateAiConfig,
                        onTestApiKey = onTestAiApiKey,
                        onSendPrompt = onSendAiPrompt,
                        onCancelRequest = onCancelAiRequest,
                        onPlayMedia = {
                            onPlayMedia(it)
                            onCloseDrawer()
                        },
                        onAddToPlaylist = onAddToPlaylist,
                        onDownloadMedia = onDownloadMedia,
                        language = safety.appLanguage,
                        countryFilter = safety.countryFilter
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "v${appUpdateState.currentVersion} • A4IF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            if (now - lastSecretTapMs > 2500L) {
                                secretTapCount = 0
                            }
                            lastSecretTapMs = now
                            secretTapCount += 1
                            if (secretTapCount >= 5) {
                                secretTapCount = 0
                                onCloseDrawer()
                                onOpenHiddenController()
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("hidden_admin_controller_trigger")
                )
            }
        }
    }
}

@Composable
private fun DrawerTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ZonesDrawerTab(
    activeZoneId: String,
    lockedCategoryId: String,
    isPinLocked: Boolean,
    customTopicLock: String,
    onSelectZone: (String) -> Unit,
    onToggleCategoryLock: (String) -> Unit,
    onChangeCustomTopicLock: (String) -> Unit
) {
    var topicDraft by remember(customTopicLock) { mutableStateOf(customTopicLock) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (lockedCategoryId.isNotBlank()) {
            val lockedZone = ZoneCatalog.findById(lockedCategoryId)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(12.dp))
                    .testTag("active_category_lock_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "Category Locked: ${lockedZone.label}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Only this category's videos will show",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!isPinLocked) {
                        TextButton(
                            onClick = { onToggleCategoryLock(lockedCategoryId) },
                            modifier = Modifier.testTag("unlock_category_btn")
                        ) {
                            Text("Unlock", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = topicDraft,
            onValueChange = {
                topicDraft = it
                onChangeCustomTopicLock(it)
            },
            label = { Text("Custom Artist / Topic Lock") },
            placeholder = { Text("e.g. B Praak, Waz, Dua Mahfil") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_topic_lock_input")
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(ZoneCatalog.ZONES, key = { it.id }) { zone ->
                val selected = zone.id == activeZoneId
                val isCategoryLocked = zone.id == lockedCategoryId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isCategoryLocked -> MaterialTheme.colorScheme.secondaryContainer
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectZone(zone.id) }
                        .testTag("drawer_zone_${zone.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = zone.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                isCategoryLocked -> MaterialTheme.colorScheme.onSecondaryContainer
                                selected -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (zone.id != "explore") {
                            IconButton(
                                enabled = !isPinLocked,
                                onClick = { onToggleCategoryLock(zone.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("lock_zone_${zone.id}")
                            ) {
                                Icon(
                                    imageVector = if (isCategoryLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                    contentDescription = if (isCategoryLocked) "Unlock ${zone.label}" else "Lock to ${zone.label}",
                                    tint = when {
                                        isCategoryLocked -> MaterialTheme.colorScheme.secondary
                                        selected -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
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
private fun PlaylistsDrawerTab(
    playlists: List<PlaylistWithItems>,
    selectedPlaylistId: Long?,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onPlayPlaylistSequentially: (PlaylistWithItems, Int) -> Unit,
    onPlayPlaylistShuffled: (PlaylistWithItems) -> Unit,
    onMovePlaylistItem: (PlaylistWithItems, Int, Int) -> Unit,
    onRemovePlaylistItem: (Long) -> Unit
) {
    var newPlaylistName by remember { mutableStateOf("") }
    var renamingPlaylist by remember { mutableStateOf<PlaylistWithItems?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deletingPlaylist by remember { mutableStateOf<PlaylistWithItems?>(null) }

    val openedPlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.playlist.id == selectedPlaylistId }
    }

    if (renamingPlaylist != null) {
        AlertDialog(
            onDismissRequest = { renamingPlaylist = null },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_playlist_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = renamingPlaylist
                        if (target != null && renameDraft.isNotBlank()) {
                            onRenamePlaylist(target.playlist.id, renameDraft)
                        }
                        renamingPlaylist = null
                    },
                    modifier = Modifier.testTag("confirm_rename_playlist_btn")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingPlaylist = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deletingPlaylist != null) {
        val target = deletingPlaylist!!
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            title = { Text("Delete Playlist?") },
            text = {
                Text(
                    text = "Remove \"${target.playlist.name}\" and its ${target.items.size} saved item(s)? Your offline files will not be deleted.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(target.playlist.id)
                        deletingPlaylist = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("confirm_delete_playlist_btn")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (openedPlaylist != null) {
        val ordered = openedPlaylist.orderedItems
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { onSelectPlaylist(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Playlists")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = openedPlaylist.playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${ordered.size} video(s) • Sequential playback",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        renamingPlaylist = openedPlaylist
                        renameDraft = openedPlaylist.playlist.name
                    }
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Rename playlist",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlayPlaylistSequentially(openedPlaylist, 0) },
                    enabled = ordered.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("play_playlist_all_btn")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play All", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onPlayPlaylistShuffled(openedPlaylist) },
                    enabled = ordered.size > 1,
                    modifier = Modifier.testTag("shuffle_playlist_btn")
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Shuffle", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (ordered.isEmpty()) {
                Text(
                    text = "This playlist is empty. Tap the Add-to-Playlist icon on any video in Explore or Offline Library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(ordered, key = { _, it -> it.itemId }) { index, entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayPlaylistSequentially(openedPlaylist, index) }
                                .testTag("playlist_track_${entry.itemId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Box(
                                    modifier = Modifier
                                        .width(52.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (entry.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = entry.thumbnailUrl,
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.channel} • ${entry.durationText.ifBlank { entry.sourceName }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMovePlaylistItem(openedPlaylist, index, -1) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowUp,
                                            contentDescription = "Move track up",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < ordered.lastIndex) {
                                    IconButton(
                                        onClick = { onMovePlaylistItem(openedPlaylist, index, 1) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowDown,
                                            contentDescription = "Move track down",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemovePlaylistItem(entry.itemId) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Remove from playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = newPlaylistName,
                onValueChange = { newPlaylistName = it },
                placeholder = { Text("New playlist name…") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("create_playlist_input")
            )
            IconButton(
                onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("create_playlist_btn")
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Create playlist",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (playlists.isEmpty()) {
                item(key = "empty_local_playlists") {
                    Text(
                        text = "No playlists yet. Create one above to organize videos from Explore and your Offline Library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            } else {
                items(playlists, key = { it.playlist.id }) { pl ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectPlaylist(pl.playlist.id) }
                            .testTag("playlist_row_${pl.playlist.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.items.size} item(s) • Tap to view",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onPlayPlaylistSequentially(pl, 0) },
                                enabled = pl.items.isNotEmpty(),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Play playlist sequentially",
                                    tint = if (pl.items.isNotEmpty()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingPlaylist = pl
                                    renameDraft = pl.playlist.name
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Rename playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { deletingPlaylist = pl },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SafetyControlsDrawerTab(
    safety: SafetySettings,
    sleepTimerRemainingSec: Int?,
    sleepTimerEndOfVideo: Boolean,
    appUpdateState: AppUpdateState,
    showUpdateChecker: Boolean,
    apkDownloadOverrideUrl: String,
    exeDownloadOverrideUrl: String,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfVideo: (Boolean) -> Unit,
    onExtendSleepTimer: (Int) -> Unit,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit,
    onTogglePriorityChannel: (String) -> Unit,
    onPinSubmit: (String) -> String?,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDownload: (String) -> Unit,
    onOpenUpdateDetails: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var loopADraft by remember(safety.abLoopA) { mutableStateOf(safety.abLoopA?.toString() ?: "") }
    var loopBDraft by remember(safety.abLoopB) { mutableStateOf(safety.abLoopB?.toString() ?: "") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (safety.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = if (safety.isLocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("4-Digit Parental PIN", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = when {
                            !safety.hasPin -> "Not Set"
                            safety.isLocked -> "Locked"
                            else -> "Unlocked"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { value ->
                            pinInput = value.filter { it.isDigit() }.take(4)
                        },
                        placeholder = { Text("4-digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("parental_pin_input")
                    )
                    Button(
                        onClick = {
                            val err = onPinSubmit(pinInput)
                            pinError = err
                            if (err == null) pinInput = ""
                        },
                        modifier = Modifier.testTag("parental_pin_action_btn")
                    ) {
                        Text(
                            text = when {
                                !safety.hasPin -> "Set"
                                safety.isLocked -> "Unlock"
                                else -> "Lock"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (pinError != null) {
                    Text(
                        text = pinError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Country / Region Dropdown Selector (Bangladesh gl=BD, India gl=IN, Global gl=US)
        CountryRegionDropdownCard(
            selectedCountry = safety.countryFilter,
            appLanguage = safety.appLanguage,
            onSelectCountry = { country -> onUpdateSafety { it.copy(countryFilter = country) } },
            testTagPrefix = "drawer"
        )

        // App Language Switcher (EN, BN, HI, UR)
        Text(AppStrings.languageLabel(safety.appLanguage), style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AppLanguage.entries) { lang ->
                FilterChip(
                    selected = safety.appLanguage == lang,
                    onClick = { onUpdateSafety { it.copy(appLanguage = lang) } },
                    label = {
                        Text(lang.nativeLabel, style = MaterialTheme.typography.labelSmall)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("drawer_lang_${lang.code}")
                )
            }
        }

        SafetySwitchRow(
            label = AppStrings.verifiedOnlyLabel(safety.appLanguage),
            checked = safety.verifiedOnly,
            enabled = !safety.isLocked
        ) { checked ->
            onUpdateSafety { it.copy(verifiedOnly = checked) }
        }

        Text("AI Dubbing Voice Profile", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DubVoiceGender.entries) { voice ->
                FilterChip(
                    selected = safety.dubVoiceGender == voice,
                    onClick = { onUpdateSafety { it.copy(dubVoiceGender = voice) } },
                    label = { Text(voice.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("drawer_dub_voice_${voice.name.lowercase()}")
                )
            }
        }

        SafetySwitchRow("18+ Safe Filter", safety.safe18Plus, !safety.isLocked) { checked ->
            onUpdateSafety { it.copy(safe18Plus = checked) }
        }
        SafetySwitchRow("Kids Zone", safety.kidsZone, !safety.isLocked) { checked ->
            onUpdateSafety { it.copy(kidsZone = checked) }
        }
        SafetySwitchRow("Islamic Mode", safety.islamicMode, !safety.isLocked) { checked ->
            onUpdateSafety { it.copy(islamicMode = checked) }
        }
        SafetySwitchRow("Sleep Guard (Wake Lock)", safety.sleepGuard, true) { checked ->
            onUpdateSafety { it.copy(sleepGuard = checked) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.sleep_timer_title), style = MaterialTheme.typography.labelLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (sleepTimerEndOfVideo) {
                    Text(
                        text = stringResource(R.string.sleep_timer_end_of_video),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else if (sleepTimerRemainingSec != null) {
                    Text(
                        text = com.example.data.MediaApiClient.formatDuration(sleepTimerRemainingSec.toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    TextButton(
                        onClick = { onExtendSleepTimer(5) },
                        modifier = Modifier.testTag("drawer_sleep_timer_extend_5m")
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_timer_extend_5m),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to stringResource(R.string.sleep_timer_off), 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m").forEach { (mins, label) ->
                val isActive = when (mins) {
                    0 -> sleepTimerRemainingSec == null && !sleepTimerEndOfVideo
                    15 -> !sleepTimerEndOfVideo && sleepTimerRemainingSec != null && sleepTimerRemainingSec in 1..900
                    30 -> !sleepTimerEndOfVideo && sleepTimerRemainingSec != null && sleepTimerRemainingSec in 901..1800
                    45 -> !sleepTimerEndOfVideo && sleepTimerRemainingSec != null && sleepTimerRemainingSec in 1801..2700
                    else -> !sleepTimerEndOfVideo && sleepTimerRemainingSec != null && sleepTimerRemainingSec > 2700
                }
                FilterChip(
                    selected = isActive,
                    onClick = { onSetSleepTimerMinutes(mins) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("sleep_timer_chip_$mins")
                )
            }
            FilterChip(
                selected = sleepTimerEndOfVideo,
                onClick = { onSetSleepTimerEndOfVideo(!sleepTimerEndOfVideo) },
                label = { Text(stringResource(R.string.sleep_timer_end_of_video), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier.testTag("sleep_timer_chip_end_video")
            )
        }

        SafetySwitchRow("Auto Sponsor Skip", safety.autoSponsorSkip, true) { checked ->
            onUpdateSafety { it.copy(autoSponsorSkip = checked) }
        }
        SafetySwitchRow("Auto-Queue (Next Search Video)", safety.autoQueue, true) { checked ->
            onUpdateSafety { it.copy(autoQueue = checked) }
        }
        SafetySwitchRow("Shorts Blocker (Hide <60s)", safety.blockShorts, true) { checked ->
            onUpdateSafety { it.copy(blockShorts = checked) }
        }
        SafetySwitchRow("Bilingual Captions", safety.bilingualCaptions, true) { checked ->
            onUpdateSafety { it.copy(bilingualCaptions = checked) }
        }
        SafetySwitchRow("HD Clarity Preferred", safety.hdClarity, true) { checked ->
            onUpdateSafety { it.copy(hdClarity = checked) }
        }
        SafetySwitchRow("Audio DSP: Noise Filter", safety.noiseFilter, true) { checked ->
            onUpdateSafety { it.copy(noiseFilter = checked) }
        }

        Text("Auto Face Blur (Men & Women)", style = MaterialTheme.typography.labelLarge)
        SafetySwitchRow("Women Face Blur (Auto-Detect)", safety.faceBlurMode.isWomenBlurEnabled, true) { checked ->
            onUpdateSafety { s ->
                s.copy(
                    faceBlurMode = FaceBlurMode.fromGenderTogglesStrict(
                        isWomenBlurEnabled = checked,
                        isMenBlurEnabled = s.faceBlurMode.isMenBlurEnabled
                    )
                )
            }
        }
        SafetySwitchRow("Men Face Blur (Auto-Detect)", safety.faceBlurMode.isMenBlurEnabled, true) { checked ->
            onUpdateSafety { s ->
                s.copy(
                    faceBlurMode = FaceBlurMode.fromGenderTogglesStrict(
                        isWomenBlurEnabled = s.faceBlurMode.isWomenBlurEnabled,
                        isMenBlurEnabled = checked
                    )
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FaceBlurMode.entries) { mode ->
                FilterChip(
                    selected = safety.faceBlurMode == mode,
                    onClick = { onUpdateSafety { it.copy(faceBlurMode = mode) } },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("drawer_face_blur_${mode.name.lowercase()}")
                )
            }
        }

        Text("Priority Feed Channels", style = MaterialTheme.typography.labelLarge)
        if (safety.priorityChannels.isEmpty()) {
            Text(
                text = "Tap the ★ star on any video card to pin its channel to the top of your Explore feed.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(safety.priorityChannels.toList()) { channel ->
                    FilterChip(
                        selected = true,
                        onClick = { onTogglePriorityChannel(channel) },
                        label = { Text("★ $channel ✕", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text("Theme", style = MaterialTheme.typography.labelLarge)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = safety.themeMode == mode,
                    onClick = { onUpdateSafety { it.copy(themeMode = mode) } },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                )
            }
        }

        Text("Download Quality (MP4)", style = MaterialTheme.typography.labelLarge)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DownloadQuality.entries.forEach { q ->
                FilterChip(
                    selected = safety.downloadQuality == q,
                    onClick = { onUpdateSafety { it.copy(downloadQuality = q) } },
                    label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("download_quality_${q.name.lowercase()}")
                )
            }
        }

        Text("Download Destination", style = MaterialTheme.typography.labelLarge)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DownloadDestination.entries.forEach { dest ->
                FilterChip(
                    selected = safety.downloadDestination == dest,
                    onClick = { onUpdateSafety { it.copy(downloadDestination = dest) } },
                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    )
                )
            }
        }

        DrawerSliderSection(
            label = "Eye Protection Warmth",
            valueLabel = "${((safety.eyeWarmth / 0.45f) * 100).toInt()}%",
            value = safety.eyeWarmth,
            valueRange = 0f..0.45f,
            accentColor = MaterialTheme.colorScheme.secondary,
            sliderTag = "eye_warmth_slider",
            onValueChange = { v -> onUpdateSafety { it.copy(eyeWarmth = v) } }
        )

        Text("Audio DSP EQ Preset", style = MaterialTheme.typography.labelLarge)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(EqPreset.entries) { preset ->
                FilterChip(
                    selected = safety.eqPreset == preset,
                    onClick = { onUpdateSafety { it.copy(eqPreset = preset) } },
                    label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        DrawerSliderSection(
            label = "Audio Boost",
            valueLabel = "%.1fx".format(safety.audioBoost),
            value = safety.audioBoost,
            valueRange = 1.0f..2.5f,
            accentColor = MaterialTheme.colorScheme.secondary,
            sliderTag = "audio_boost_slider",
            onValueChange = { v -> onUpdateSafety { it.copy(audioBoost = v) } }
        )

        DrawerSliderSection(
            label = "Playback Speed",
            valueLabel = "%.2fx".format(safety.playbackSpeed),
            value = safety.playbackSpeed,
            valueRange = 0.5f..2.0f,
            steps = 5,
            accentColor = MaterialTheme.colorScheme.primary,
            sliderTag = "playback_speed_slider",
            onValueChange = { v ->
                val snapped = (kotlin.math.round(v * 4f) / 4f).coerceIn(0.5f, 2.0f)
                onUpdateSafety { it.copy(playbackSpeed = snapped) }
            }
        )

        Text("A-B Loop (seconds)", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = loopADraft,
                onValueChange = { v ->
                    loopADraft = v.filter { it.isDigit() }
                    onUpdateSafety { it.copy(abLoopA = loopADraft.toIntOrNull()) }
                },
                label = { Text("A (sec)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = loopBDraft,
                onValueChange = { v ->
                    loopBDraft = v.filter { it.isDigit() }
                    onUpdateSafety { it.copy(abLoopB = loopBDraft.toIntOrNull()) }
                },
                label = { Text("B (sec)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    loopADraft = ""
                    loopBDraft = ""
                    onUpdateSafety { it.copy(abLoopA = null, abLoopB = null) }
                }
            ) {
                Text("Clear", style = MaterialTheme.typography.labelSmall)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (appUpdateState.isUpdateAvailable) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(14.dp)
                )
                .testTag("drawer_app_updates_card")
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = if (appUpdateState.isUpdateAvailable) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("App Updates & Installers", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "v${appUpdateState.currentVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = when {
                        appUpdateState.isChecking -> "Checking GitHub manifest for latest release…"
                        appUpdateState.errorMessage != null -> appUpdateState.errorMessage
                        appUpdateState.isUpdateAvailable && appUpdateState.manifest != null ->
                            "New v${appUpdateState.manifest.version} available on GitHub!"
                        appUpdateState.manifest != null ->
                            "Up to date (Latest: v${appUpdateState.manifest.version})"
                        else -> "Compare installed version with GitHub manifest."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (appUpdateState.isUpdateAvailable) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Auto-checks on startup & every 6h • Last checked: ${formatRelativeUpdateTime(appUpdateState.lastCheckedAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = !appUpdateState.isChecking,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_updates_btn")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (appUpdateState.isChecking) "Checking…" else "Check Now",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    if (appUpdateState.manifest != null) {
                        OutlinedButton(
                            onClick = onOpenUpdateDetails,
                            modifier = Modifier.testTag("view_release_notes_btn")
                        ) {
                            Text("Notes", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (showUpdateChecker) {
                    Text(
                        text = "APK & Windows EXE installers are available in Web Mode only.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        AndroidAudioBufferLoggerPanel()

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SafetySwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

@Composable
private fun DrawerSliderSection(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: androidx.compose.ui.graphics.Color,
    sliderTag: String,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(min = 0.dp)
                .heightIn(min = 48.dp)
                .padding(horizontal = 2.dp)
                .testTag(sliderTag)
        )
    }
}

private fun formatRelativeUpdateTime(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "Not checked yet"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    if (diffSec < 60L) return "Just now"
    val diffMin = diffSec / 60L
    if (diffMin < 60L) return "${diffMin}m ago"
    val diffHours = diffMin / 60L
    if (diffHours < 24L) return "${diffHours}h ago"
    val diffDays = diffHours / 24L
    return "${diffDays}d ago"
}
