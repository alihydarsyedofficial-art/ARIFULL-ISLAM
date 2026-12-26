package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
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
import com.example.model.DurationFilter
import com.example.model.EqPreset
import com.example.model.MediaItem
import com.example.model.SafetySettings
import com.example.util.ShieldFilterStats
import com.example.model.SearchSortOption
import com.example.model.ThemeMode
import com.example.model.ThermalGuardSnapshot
import com.example.util.AppStrings
import com.example.util.ZoneCatalog

@Composable
fun SlideDrawerContent(
    activeZoneId: String,
    customTopicLock: String,
    safety: SafetySettings,
    playlists: List<PlaylistWithItems>,
    selectedPlaylistId: Long?,
    aiConfig: AiConfig = AiConfig(),
    aiMessages: List<AiChatMessage> = emptyList(),
    isAiLoading: Boolean = false,
    aiError: String? = null,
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
    onUpdateAiConfig: (AiConfig) -> Unit = {},
    onSendAiPrompt: (String) -> Unit = {},
    onCancelAiRequest: () -> Unit = {},
    onPlayMedia: (MediaItem) -> Unit = {},
    onAddToPlaylist: (MediaItem) -> Unit = {},
    onDownloadMedia: (MediaItem, String) -> Unit = { _, _ -> },
    onTogglePriorityChannel: (String) -> Unit = {},
    controllerConfig: AppControllerConfig = AppControllerConfig(),
    customLogoVersion: Long = 0L,
    onTestAiApiKey: ((String) -> Unit) -> Unit = {},
    appUpdateState: AppUpdateState = AppUpdateState(),
    thermalGuard: ThermalGuardSnapshot = ThermalGuardSnapshot(),
    durationFilter: DurationFilter = DurationFilter.ALL,
    searchSort: SearchSortOption = SearchSortOption.MOST_RELEVANT,
    onDurationFilterChange: (DurationFilter) -> Unit = {},
    onSortChange: (SearchSortOption) -> Unit = {},
    onResetFilters: () -> Unit = {},
    onOpenHiddenController: () -> Unit = {},
    onOpenFullScreenAi: () -> Unit = {},
    activeLicenseCode: String = "",
    activeLicenseExpiresAtMs: Long = 0L,
    onLogoutLicense: (() -> Unit)? = null,
    shieldBlockedStats: ShieldFilterStats = ShieldFilterStats(),
    feedToolsSlot: (@Composable () -> Unit)? = null,
    batch5Slot: (@Composable () -> Unit)? = null
) {
    var activeTab by remember { mutableStateOf(DrawerTab.ZONES) }
    var secretTapCount by remember { mutableStateOf(0) }
    var lastSecretTapMs by remember { mutableStateOf(0L) }
    val features = controllerConfig.features
    val activeFilterCount = (if (durationFilter != DurationFilter.ALL) 1 else 0) +
        (if (safety.countryFilter != CountryFilter.ALL) 1 else 0) +
        (if (safety.verifiedOnly) 1 else 0)

    LaunchedEffect(activeTab, features.zones, features.playlists) {
        if ((activeTab == DrawerTab.ZONES && !features.zones) ||
            (activeTab == DrawerTab.PLAYLISTS && !features.playlists)
        ) {
            activeTab = DrawerTab.SAFETY
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .testTag("slide_drawer_sheet")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1120.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            .size(48.dp)
                            .testTag("drawer_back_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 34
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = controllerConfig.appDisplayName.ifBlank { stringResource(R.string.brand_header) },
                            style = MaterialTheme.typography.titleMedium,
                            color = parseAdminAccentColor(
                                controllerConfig.accentColorHex,
                                MaterialTheme.colorScheme.primary
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${controllerConfig.promoTeamName.ifBlank { "TRICK A4IF CYBER TEAM" }} • Control Panel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onCloseDrawer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_drawer_btn")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_drawer),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (features.zones) {
                        item(key = "tab_zones") {
                            DrawerTabButton(
                                label = "Categories",
                                icon = Icons.Filled.Explore,
                                selected = activeTab == DrawerTab.ZONES,
                                onClick = { activeTab = DrawerTab.ZONES },
                                modifier = Modifier
                                    .widthIn(min = 96.dp)
                                    .testTag("drawer_tab_zones")
                            )
                        }
                    }
                    if (features.playlists) {
                        item(key = "tab_playlists") {
                            DrawerTabButton(
                                label = "Playlists",
                                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                selected = activeTab == DrawerTab.PLAYLISTS,
                                onClick = { activeTab = DrawerTab.PLAYLISTS },
                                modifier = Modifier
                                    .widthIn(min = 96.dp)
                                    .testTag("drawer_tab_playlists")
                            )
                        }
                    }
                    item(key = "tab_safety") {
                        DrawerTabButton(
                            label = if (activeFilterCount > 0) "Filters & Safety" else "Safety",
                            icon = Icons.Filled.Shield,
                            selected = activeTab == DrawerTab.SAFETY,
                            onClick = { activeTab = DrawerTab.SAFETY },
                            modifier = Modifier
                                .widthIn(min = 96.dp)
                                .testTag("drawer_tab_safety")
                        )
                    }
                    item(key = "tab_playback") {
                        DrawerTabButton(
                            label = "Playback",
                            icon = Icons.Filled.Tune,
                            selected = activeTab == DrawerTab.PLAYBACK,
                            onClick = { activeTab = DrawerTab.PLAYBACK },
                            modifier = Modifier
                                .widthIn(min = 92.dp)
                                .testTag("drawer_tab_playback")
                        )
                    }
                    item(key = "tab_downloads") {
                        DrawerTabButton(
                            label = "Downloads",
                            icon = Icons.Filled.Download,
                            selected = activeTab == DrawerTab.DOWNLOADS,
                            onClick = { activeTab = DrawerTab.DOWNLOADS },
                            modifier = Modifier
                                .widthIn(min = 96.dp)
                                .testTag("drawer_tab_downloads")
                        )
                    }
                    item(key = "tab_support") {
                        DrawerTabButton(
                            label = "Support",
                            icon = Icons.Filled.Forum,
                            selected = activeTab == DrawerTab.SUPPORT,
                            onClick = { activeTab = DrawerTab.SUPPORT },
                            modifier = Modifier
                                .widthIn(min = 92.dp)
                                .testTag("drawer_tab_support")
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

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
                            durationFilter = durationFilter,
                            searchSort = searchSort,
                            activeFilterCount = activeFilterCount,
                            onDurationFilterChange = onDurationFilterChange,
                            onSortChange = onSortChange,
                            onResetFilters = onResetFilters,
                            onUpdateSafety = onUpdateSafety,
                            onPinSubmit = onPinSubmit,
                            shieldBlockedStats = shieldBlockedStats,
                            feedToolsSlot = feedToolsSlot
                        )

                        DrawerTab.PLAYBACK -> PlaybackControlPanelTab(
                            safety = safety,
                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                            sleepTimerEndOfVideo = sleepTimerEndOfVideo,
                            thermalGuard = thermalGuard,
                            onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                            onSetSleepTimerEndOfVideo = onSetSleepTimerEndOfVideo,
                            onExtendSleepTimer = onExtendSleepTimer,
                            onUpdateSafety = onUpdateSafety
                        )

                        DrawerTab.DOWNLOADS -> DownloadsControlPanelTab(
                            safety = safety,
                            onUpdateSafety = onUpdateSafety,
                            onTogglePriorityChannel = onTogglePriorityChannel,
                            batch5Slot = batch5Slot
                        )

                        DrawerTab.SUPPORT -> SupportFeedbackDrawerTab(
                            controllerConfig = controllerConfig
                        )
                    }
                }

                if (activeLicenseCode.isNotBlank() && onLogoutLicense != null) {
                    val expiryLabel = if (activeLicenseExpiresAtMs > 0L) {
                        val fmt = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                        "Exp: ${fmt.format(java.util.Date(activeLicenseExpiresAtMs))}"
                    } else {
                        "Active"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeLicenseCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = expiryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = onLogoutLicense,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("license_logout_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = "Log out",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Log Out", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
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
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("hidden_admin_controller_trigger")
                    )
                }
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
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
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
private fun ControlPanelSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(16.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (trailing != null) {
                    trailing()
                }
            }
            content()
        }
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
            placeholder = { Text("Artist or topic lock") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_topic_lock_input")
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 230.dp),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(ZoneCatalog.ZONES, key = { it.id }) { zone ->
                val selected = zone.id == activeZoneId
                val isCategoryLocked = zone.id == lockedCategoryId
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        isCategoryLocked -> MaterialTheme.colorScheme.secondaryContainer
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            isCategoryLocked -> MaterialTheme.colorScheme.secondary
                            selected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectZone(zone.id) }
                        .testTag("drawer_zone_${zone.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = zone.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected || isCategoryLocked) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isCategoryLocked -> MaterialTheme.colorScheme.onSecondaryContainer
                                selected -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                        } else {
                            Spacer(Modifier.height(48.dp))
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

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 300.dp),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (playlists.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_local_playlists") {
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
    durationFilter: DurationFilter,
    searchSort: SearchSortOption,
    activeFilterCount: Int,
    onDurationFilterChange: (DurationFilter) -> Unit,
    onSortChange: (SearchSortOption) -> Unit,
    onResetFilters: () -> Unit,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit,
    onPinSubmit: (String) -> String?,
    shieldBlockedStats: ShieldFilterStats = ShieldFilterStats(),
    feedToolsSlot: (@Composable () -> Unit)? = null
) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var feedToolsExpanded by remember { mutableStateOf(false) }

    val filtersAndRegionCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Feed & Search Filters",
            icon = Icons.Filled.FilterList,
            trailing = if (activeFilterCount > 0) {
                {
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_search_filters_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset ($activeFilterCount)", style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else null
        ) {
            CountryRegionDropdownCard(
                selectedCountry = safety.countryFilter,
                appLanguage = safety.appLanguage,
                onSelectCountry = { country -> onUpdateSafety { it.copy(countryFilter = country) } },
                testTagPrefix = "drawer"
            )

            ControlPanelDropdownCard(
                label = AppStrings.languageLabel(safety.appLanguage),
                selectedLabel = safety.appLanguage.nativeLabel,
                options = AppLanguage.entries.map { it to it.nativeLabel },
                selectedValue = safety.appLanguage,
                onSelect = { lang -> onUpdateSafety { it.copy(appLanguage = lang) } },
                testTag = "drawer_language_dropdown"
            )

            ControlPanelDropdownCard(
                label = "Duration",
                selectedLabel = durationFilter.label,
                options = DurationFilter.entries.map { it to it.label },
                selectedValue = durationFilter,
                onSelect = onDurationFilterChange,
                testTag = "drawer_duration_dropdown"
            )

            SafetySwitchRow(
                label = AppStrings.verifiedOnlyLabel(safety.appLanguage),
                checked = safety.verifiedOnly,
                enabled = !safety.isLocked
            ) { checked ->
                onUpdateSafety { it.copy(verifiedOnly = checked) }
            }
        }
    }

    val safetyShieldsCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Safety Shields & Content Lock",
            icon = Icons.Filled.Shield
        ) {
            SafetySwitchRow("18+ Safe Filter", safety.safe18Plus, !safety.isLocked) { checked ->
                onUpdateSafety { it.copy(safe18Plus = checked) }
            }
            SafetySwitchRow("Kids Zone", safety.kidsZone, !safety.isLocked) { checked ->
                onUpdateSafety { it.copy(kidsZone = checked) }
            }
            SafetySwitchRow(
                label = "Islamic Mode",
                checked = safety.islamicMode,
                enabled = !safety.isLocked,
                subtitle = if (safety.islamicMode) "Educational & Islamic whitelist ON" else "Filter music & non-educational feeds",
                switchTestTag = "drawer_islamic_mode_switch"
            ) { checked ->
                onUpdateSafety { it.copy(islamicMode = checked) }
            }
            SafetySwitchRow("Shorts Blocker (Hide <60s)", safety.blockShorts, true) { checked ->
                onUpdateSafety { it.copy(blockShorts = checked) }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        ControlPanelSectionCard(
            title = "TRICK A4IF Content Shield",
            icon = Icons.Filled.Shield,
            trailing = {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.testTag("shield_blocked_count_badge")
                ) {
                    Text(
                        text = "${shieldBlockedStats.totalBlocked} Blocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        ) {
            SafetySwitchRow(
                label = "ফেক ও ডামি ভিডিও ব্লক",
                checked = safety.blockFakeVideos,
                enabled = true,
                subtitle = "Block fake thumbnails & bogus short full movies",
                switchTestTag = "drawer_block_fake_switch"
            ) { checked ->
                onUpdateSafety { it.copy(blockFakeVideos = checked) }
            }
            SafetySwitchRow(
                label = "ট্রেলার ও টিজার অফ",
                checked = safety.blockTrailers,
                enabled = true,
                subtitle = "Hide trailers, teasers, promos & first looks",
                switchTestTag = "drawer_block_trailers_switch"
            ) { checked ->
                onUpdateSafety { it.copy(blockTrailers = checked) }
            }
            SafetySwitchRow(
                label = "রোস্টিং ভিডিও ব্লক",
                checked = safety.blockRoasting,
                enabled = true,
                subtitle = "Hide roasting, diss & troll videos",
                switchTestTag = "drawer_block_roasting_switch"
            ) { checked ->
                onUpdateSafety { it.copy(blockRoasting = checked) }
            }
            SafetySwitchRow(
                label = "AI এক্সপ্লেইন ও ভংচং ব্লক",
                checked = safety.blockExplainClickbait,
                enabled = true,
                subtitle = "Feed check + play-time AI scan for recap/clickbait",
                switchTestTag = "drawer_block_explain_switch"
            ) { checked ->
                onUpdateSafety { it.copy(blockExplainClickbait = checked) }
            }
        }
    }

    val parentalPinCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "4-Digit Parental PIN",
            icon = if (safety.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
            trailing = {
                Text(
                    text = when {
                        !safety.hasPin -> "Not Set"
                        safety.isLocked -> "Locked"
                        else -> "Unlocked"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (safety.isLocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        ) {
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("parental_pin_action_btn")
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 700.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        filtersAndRegionCard()
                        if (feedToolsSlot != null) {
                            ControlPanelSectionCard(
                                title = "Feed & Discovery Tools",
                                icon = Icons.Filled.Tune,
                                trailing = {
                                    TextButton(
                                        onClick = { feedToolsExpanded = !feedToolsExpanded },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("drawer_toggle_feed_tools_btn")
                                    ) {
                                        Text(
                                            text = if (feedToolsExpanded) "Hide" else "Open",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            ) {
                                if (feedToolsExpanded) {
                                    feedToolsSlot()
                                } else {
                                    Text(
                                        text = "Pinned channels, topics, Surprise Me, upload date, duration range, moods, dedupe, continue watching, series & blocklist.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        parentalPinCard()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        safetyShieldsCard()
                    }
                }
            } else {
                filtersAndRegionCard()
                if (feedToolsSlot != null) {
                    ControlPanelSectionCard(
                        title = "Feed & Discovery Tools",
                        icon = Icons.Filled.Tune,
                        trailing = {
                            TextButton(
                                onClick = { feedToolsExpanded = !feedToolsExpanded },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("drawer_toggle_feed_tools_btn")
                            ) {
                                Text(
                                    text = if (feedToolsExpanded) "Hide" else "Open",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    ) {
                        if (feedToolsExpanded) {
                            feedToolsSlot()
                        } else {
                            Text(
                                text = "Pinned channels, topics, Surprise Me, upload date, duration range, moods, dedupe, continue watching, series & blocklist.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                safetyShieldsCard()
                parentalPinCard()
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackControlPanelTab(
    safety: SafetySettings,
    sleepTimerRemainingSec: Int?,
    sleepTimerEndOfVideo: Boolean,
    thermalGuard: ThermalGuardSnapshot,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerEndOfVideo: (Boolean) -> Unit,
    onExtendSleepTimer: (Int) -> Unit,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit
) {
    var loopADraft by remember(safety.abLoopA) { mutableStateOf(safety.abLoopA?.toString() ?: "") }
    var loopBDraft by remember(safety.abLoopB) { mutableStateOf(safety.abLoopB?.toString() ?: "") }

    val videoQualityCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Video Quality & Playback",
            icon = Icons.Filled.Tune
        ) {
            SafetySwitchRow("HD Clarity Preferred", safety.hdClarity, true) { checked ->
                onUpdateSafety { it.copy(hdClarity = checked) }
            }
            SafetySwitchRow(
                label = stringResource(R.string.smooth_1080p_title),
                checked = safety.smooth1080pEnabled,
                enabled = true,
                switchTestTag = "smooth_1080p_switch"
            ) { checked ->
                onUpdateSafety { it.copy(smooth1080pEnabled = checked) }
            }
            SafetySwitchRow(
                label = stringResource(R.string.thermal_guard_title),
                checked = safety.thermalGuardEnabled,
                enabled = true,
                subtitle = if (safety.thermalGuardEnabled) {
                    thermalGuard.statusLabel
                } else {
                    "Auto-cooling disabled • Full 1080p60 uncapped"
                },
                switchTestTag = "thermal_guard_switch"
            ) { checked ->
                onUpdateSafety { it.copy(thermalGuardEnabled = checked) }
            }
            SafetySwitchRow("Auto-Queue (Next Search Video)", safety.autoQueue, true) { checked ->
                onUpdateSafety { it.copy(autoQueue = checked) }
            }
            SafetySwitchRow("Bilingual Captions", safety.bilingualCaptions, true) { checked ->
                onUpdateSafety { it.copy(bilingualCaptions = checked) }
            }
            SafetySwitchRow("Sleep Guard (Wake Lock)", safety.sleepGuard, true) { checked ->
                onUpdateSafety { it.copy(sleepGuard = checked) }
            }
            Text("AI Dubbing Voice Profile", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DubVoiceGender.entries.forEach { voice ->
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
            val drawerDubSpeed = safety.dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
            val drawerDubSpeedLabel = String.format(java.util.Locale.US, "%.2fx", drawerDubSpeed)
                .replace(Regex("0+x$"), "x")
                .replace(".x", ".0x")
            val drawerDubSpeedDesc = stringResource(R.string.cd_dub_voice_speed_slider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.dub_voice_speed_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = drawerDubSpeedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (kotlin.math.abs(drawerDubSpeed - 1.0f) >= 0.01f) {
                    TextButton(
                        onClick = { onUpdateSafety { it.copy(dubVoiceSpeed = 1.0f) } },
                        modifier = Modifier.testTag("drawer_dub_speed_reset")
                    ) {
                        Text(
                            text = stringResource(R.string.dub_voice_speed_reset),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f).forEach { preset ->
                    val presetLabel = String.format(java.util.Locale.US, "%.2fx", preset)
                        .replace(Regex("0+x$"), "x")
                        .replace(".x", ".0x")
                    FilterChip(
                        selected = kotlin.math.abs(drawerDubSpeed - preset) < 0.02f,
                        onClick = { onUpdateSafety { it.copy(dubVoiceSpeed = preset) } },
                        label = { Text(presetLabel, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.testTag("drawer_dub_speed_${(preset * 100).toInt()}")
                    )
                }
            }
            Slider(
                value = drawerDubSpeed,
                onValueChange = { raw ->
                    val stepped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.5f, 2.0f)
                    onUpdateSafety { it.copy(dubVoiceSpeed = stepped) }
                },
                valueRange = 0.5f..2.0f,
                steps = 29,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_dub_voice_speed_slider")
                    .semantics { contentDescription = drawerDubSpeedDesc }
            )
        }
    }

    val sleepAndLoopCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = stringResource(R.string.sleep_timer_title),
            icon = Icons.Filled.NightsStay,
            trailing = {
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
        ) {
            val currentSleepKey = when {
                sleepTimerEndOfVideo -> -1
                sleepTimerRemainingSec == null -> 0
                sleepTimerRemainingSec in 1..900 -> 15
                sleepTimerRemainingSec in 901..1800 -> 30
                sleepTimerRemainingSec in 1801..2700 -> 45
                else -> 60
            }
            val sleepOptions = listOf(
                0 to stringResource(R.string.sleep_timer_off),
                15 to "15 min",
                30 to "30 min",
                45 to "45 min",
                60 to "60 min",
                -1 to stringResource(R.string.sleep_timer_end_of_video)
            )
            ControlPanelDropdownCard(
                label = stringResource(R.string.sleep_timer_title),
                selectedLabel = sleepOptions.firstOrNull { it.first == currentSleepKey }?.second
                    ?: stringResource(R.string.sleep_timer_off),
                options = sleepOptions,
                selectedValue = currentSleepKey,
                onSelect = { key ->
                    if (key == -1) {
                        onSetSleepTimerEndOfVideo(true)
                    } else {
                        if (sleepTimerEndOfVideo) onSetSleepTimerEndOfVideo(false)
                        onSetSleepTimerMinutes(key)
                    }
                },
                testTag = "drawer_sleep_timer_dropdown"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("A-B Loop (seconds)", style = MaterialTheme.typography.labelMedium)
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
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    val themeComfortCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Theme & Visual Comfort",
            icon = Icons.Filled.Palette
        ) {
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
            DrawerSliderSection(
                label = "Eye Protection Warmth",
                valueLabel = "${((safety.eyeWarmth / 0.45f) * 100).toInt()}%",
                value = safety.eyeWarmth,
                valueRange = 0f..0.45f,
                accentColor = MaterialTheme.colorScheme.secondary,
                sliderTag = "eye_warmth_slider",
                onValueChange = { v -> onUpdateSafety { it.copy(eyeWarmth = v) } }
            )
        }
    }

    val audioDspCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Audio DSP & Speed",
            icon = Icons.Filled.GraphicEq
        ) {
            SafetySwitchRow("Audio DSP: Noise Filter", safety.noiseFilter, true) { checked ->
                onUpdateSafety { it.copy(noiseFilter = checked) }
            }
            Text("Audio DSP EQ Preset", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EqPreset.entries.forEach { preset ->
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
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 700.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        videoQualityCard()
                        themeComfortCard()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        sleepAndLoopCard()
                        audioDspCard()
                    }
                }
            } else {
                videoQualityCard()
                sleepAndLoopCard()
                themeComfortCard()
                audioDspCard()
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadsControlPanelTab(
    safety: SafetySettings,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit,
    onTogglePriorityChannel: (String) -> Unit,
    batch5Slot: (@Composable () -> Unit)? = null
) {
    val qualityAndDestCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Download Quality & Gallery",
            icon = Icons.Filled.Download
        ) {
            Text("Download Quality (MP4)", style = MaterialTheme.typography.labelMedium)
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

            Text("Download Destination (Gallery / App Library)", style = MaterialTheme.typography.labelMedium)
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
                        ),
                        modifier = Modifier.testTag("download_dest_${dest.name.lowercase()}")
                    )
                }
            }

        }
    }

    val priorityChannelsCard: @Composable () -> Unit = {
        ControlPanelSectionCard(
            title = "Priority Feed Channels",
            icon = Icons.Filled.Star
        ) {
            if (safety.priorityChannels.isEmpty()) {
                Text(
                    text = "Tap the ★ star on any video card to pin its channel to the top of your Explore feed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    safety.priorityChannels.forEach { channel ->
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
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 700.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) { qualityAndDestCard() }
                    Box(modifier = Modifier.weight(1f)) { priorityChannelsCard() }
                }
            } else {
                qualityAndDestCard()
                priorityChannelsCard()
            }

            if (batch5Slot != null) {
                batch5Slot()
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SafetySwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    subtitle: String? = null,
    switchTestTag: String = "",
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
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = if (switchTestTag.isNotBlank()) {
                    Modifier.testTag(switchTestTag)
                } else {
                    Modifier
                }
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

@Composable
private fun <T> ControlPanelDropdownCard(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(
                width = 1.dp,
                color = if (expanded) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Select $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 200.dp)
        ) {
            options.forEach { (value, optionLabel) ->
                val isSelected = value == selectedValue
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                    modifier = Modifier.testTag("${testTag}_option_${value.toString().lowercase()}")
                )
            }
        }
    }
}

