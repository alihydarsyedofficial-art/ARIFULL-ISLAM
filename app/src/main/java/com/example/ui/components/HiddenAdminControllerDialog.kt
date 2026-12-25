package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AiAssistantClient
import com.example.data.MediaApiClient
import com.example.firebase.ActivationRepository
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AdminSessionVerifyState
import com.example.firebase.AppControllerConfig
import com.example.firebase.AppFeatureFlags
import com.example.firebase.FeedbackRepository
import com.example.security.AdminLiveDebugReport
import com.example.security.AppLogoManager
import com.example.security.AppLogoPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context?.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private enum class AdminSectionTab(val label: String, val icon: ImageVector) {
    HEALTH("Health & Mirrors", Icons.Filled.MonitorHeart),
    AI_SUPPORT("Free AI Support", Icons.Filled.SupportAgent),
    PLATFORMS("Platforms", Icons.Filled.Devices),
    BACKUPS("Backups & JSON", Icons.Filled.Backup),
    BRANDING("Brand & Look", Icons.Filled.Brush),
    FEATURES("Features", Icons.Filled.Tune),
    RELEASES("Push & Links", Icons.Filled.Campaign),
    ACTIVATION("Activation & Alerts", Icons.Filled.Key),
    FEEDBACK("User Feedback", Icons.Filled.Forum),
    ACCESS("Logs & Bans", Icons.Filled.VerifiedUser),
    SECURITY("Advanced", Icons.Filled.Security)
}

private val ACCENT_SWATCHES = listOf(
    "#FF2E55" to "Crimson",
    "#22D3EE" to "Cyan",
    "#F59E0B" to "Gold",
    "#22C55E" to "Matrix",
    "#A855F7" to "Violet",
    "#FB923C" to "Amber"
)

fun parseAdminAccentColor(hex: String, fallback: Color): Color {
    val clean = hex.trim()
    if (!Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) return fallback
    return runCatching {
        Color(android.graphics.Color.parseColor(clean))
    }.getOrDefault(fallback)
}

@Composable
fun AppBrandLogoBadge(
    config: AppControllerConfig,
    logoVersion: Long,
    modifier: Modifier = Modifier,
    sizeDp: Int = 34
) {
    val context = LocalContext.current
    val localFile = remember(logoVersion) { AppLogoManager.getCustomLogoFile(context) }
    val remoteUrl = config.customLogoUrl.trim().takeIf { it.startsWith("https://") }
    val preset = remember(config.activeLogoId) { AppLogoPreset.fromId(config.activeLogoId) }
    val accent = parseAdminAccentColor(config.accentColorHex, MaterialTheme.colorScheme.primary)
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(shape)
            .border(1.dp, accent.copy(alpha = 0.65f), shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when {
            localFile != null -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(localFile)
                        .memoryCacheKey("custom_logo_$logoVersion")
                        .diskCacheKey("custom_logo_$logoVersion")
                        .crossfade(true)
                        .build(),
                    contentDescription = "${config.appDisplayName} logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(sizeDp.dp)
                )
            }
            remoteUrl != null -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(remoteUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = "${config.appDisplayName} logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(sizeDp.dp)
                )
            }
            else -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(preset.previewDrawable)
                        .crossfade(false)
                        .build(),
                    contentDescription = "${config.appDisplayName} logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(sizeDp.dp)
                )
            }
        }
    }
}

/**
 * Hidden Master Admin Controller — opens ONLY via the existing secret trigger, and renders a
 * full-page dashboard inside with Left Sidebar (tablet/wide) and Mobile Drawer (phone).
 */
@Composable
fun HiddenAdminControllerDialog(
    config: AppControllerConfig,
    repository: AdminControllerRepository,
    mediaApiClient: MediaApiClient = remember { MediaApiClient() },
    aiAssistantClient: AiAssistantClient = remember { AiAssistantClient() },
    liveDebugReport: AdminLiveDebugReport? = null,
    isDebugRunning: Boolean = false,
    onRunLiveDebug: (AppControllerConfig) -> Unit = {},
    onFixFeatureIssue: (issueId: String, config: AppControllerConfig, onDone: (String) -> Unit) -> Unit = { _, _, _ -> },
    onAutoFixAllIssues: (config: AppControllerConfig, onDone: (String) -> Unit) -> Unit = { _, _ -> },
    onFixMirror: (mirrorKey: String, onDone: (String) -> Unit) -> Unit = { _, _ -> },
    onConfigUpdated: (AppControllerConfig) -> Unit,
    onCustomLogoChanged: (Long) -> Unit = {},
    onBanListChanged: () -> Unit = {},
    onSessionStateChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activationRepo = remember(context) { ActivationRepository(context.applicationContext) }
    val feedbackRepo = remember(context) { FeedbackRepository(context.applicationContext) }

    var isMasterAdminSignedIn by remember {
        mutableStateOf(repository.hasCachedVerifiedSession(config))
    }
    var adminEmail by remember {
        mutableStateOf(if (isMasterAdminSignedIn) repository.currentAdminEmail() else null)
    }
    var isUnlocked by remember { mutableStateOf(isMasterAdminSignedIn) }
    var activeTab by remember { mutableStateOf(AdminSectionTab.HEALTH) }
    var selectedLogo by remember(config.activeLogoId) {
        mutableStateOf(AppLogoPreset.fromId(config.activeLogoId))
    }
    var draft by remember(config) { mutableStateOf(config) }
    var localLogoVersion by remember { mutableLongStateOf(AppLogoManager.getCustomLogoVersion(context)) }
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    // Silent background check once on dialog open: NEVER auto-logs out on transient network errors.
    LaunchedEffect(repository) {
        if (repository.currentAdminEmail() != null) {
            when (repository.verifySessionWithFirebaseState(forceTokenRefresh = false)) {
                AdminSessionVerifyState.VERIFIED -> {
                    isMasterAdminSignedIn = true
                    isUnlocked = true
                    adminEmail = repository.currentAdminEmail()
                    onSessionStateChanged(true)
                }
                AdminSessionVerifyState.DENIED -> {
                    isMasterAdminSignedIn = false
                    isUnlocked = false
                    adminEmail = null
                    onSessionStateChanged(false)
                    statusText = "Access denied: Only the authorized Master Admin account is permitted."
                }
                AdminSessionVerifyState.TRANSIENT_ERROR -> {
                    // Keep active cached session alive until explicit Logout or real server denial
                    if (repository.hasCachedVerifiedSession(config)) {
                        isMasterAdminSignedIn = true
                        isUnlocked = true
                        adminEmail = repository.currentAdminEmail()
                        onSessionStateChanged(true)
                    }
                }
            }
        } else {
            isMasterAdminSignedIn = false
            isUnlocked = false
            adminEmail = null
            onSessionStateChanged(false)
        }
    }

    val customLogoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                AppLogoManager.saveCustomLogoFromUri(context, uri)
            }
            if (saved != null) {
                val ver = AppLogoManager.getCustomLogoVersion(context)
                localLogoVersion = ver
                onCustomLogoChanged(ver)
                statusText = "Custom app logo uploaded! Applied immediately across app header & drawer."
            } else {
                statusText = "Could not decode selected image. Please choose a PNG or JPG."
            }
        }
    }

    val triggerAdminSignIn: () -> Unit = {
        val act = context.findActivity()
        if (act == null) {
            statusText = "Master Admin sign-in requires an active Android screen."
        } else {
            isBusy = true
            statusText = null
            scope.launch {
                try {
                    val res = repository.signInAdmin(act)
                    res.onSuccess {
                        adminEmail = repository.currentAdminEmail()
                        isMasterAdminSignedIn = true
                        isUnlocked = true
                        onSessionStateChanged(true)
                        statusText = "Verified Firebase Master Admin signed in (${adminEmail.orEmpty()})."
                    }.onFailure { err ->
                        isMasterAdminSignedIn = false
                        isUnlocked = false
                        adminEmail = null
                        onSessionStateChanged(false)
                        statusText = err.message ?: "Master Admin Google Sign-In failed. Please try again."
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    isMasterAdminSignedIn = false
                    isUnlocked = false
                    adminEmail = null
                    onSessionStateChanged(false)
                    statusText = e.message ?: "Google Sign-In interrupted. Please try again."
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val publishAllChanges: () -> Unit = {
        isBusy = true
        scope.launch {
            val res = repository.saveConfigToFirebase(
                current = config,
                draft = draft,
                activeLogoPreset = selectedLogo
            )
            isBusy = false
            res.onSuccess { updated ->
                onConfigUpdated(updated)
                draft = updated
                statusText = "Published branding, platform toggles & all settings live to Firebase!"
            }.onFailure { err ->
                statusText = err.message ?: "Failed to publish controller settings."
            }
        }
    }

    // Keep inside the main Activity window (no nested Dialog window) so Google Credential Manager
    // email picker on mobile phones does NOT auto-cancel on window focus loss.
    BackHandler(enabled = true) {
        if (!isBusy) onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .testTag("hidden_admin_studio_root")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            if (!isUnlocked) {
                // Top-aligned scrollable sign-in gate so small mobile screens show the button right at the top
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                RoundedCornerShape(20.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "TRICK A4IF Admin Studio",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Hidden Master Gate",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                IconButton(
                                    enabled = !isBusy,
                                    onClick = onDismiss,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close Admin Gate")
                                }
                            }

                            // Primary Google Sign-In anchored at the TOP for easy one-tap mobile access
                            Button(
                                enabled = !isBusy,
                                onClick = triggerAdminSignIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("admin_master_google_signin_btn")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBusy) "Verifying Admin Account…" else "Sign In with Google (Master Admin)")
                            }

                            if (!statusText.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = statusText.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Sign in with your authorized Master Admin Google account. Verification is enforced strictly by server-side security rules, and every login attempt is audited.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            TextButton(
                                enabled = !isBusy,
                                onClick = onDismiss,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideLayout = maxWidth >= 700.dp
                    val drawerState = rememberDrawerState(DrawerValue.Closed)

                    val sidebarContent: @Composable (onSelectDone: () -> Unit) -> Unit = { onSelectDone ->
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(260.dp)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                AppBrandLogoBadge(config = draft, logoVersion = localLogoVersion, sizeDp = 40)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "TRICK A4IF Studio",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "DEV: TRICK A4IF",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMasterAdminSignedIn) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = if (isMasterAdminSignedIn) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = adminEmail ?: config.adminEmail.ifBlank { "Verified Admin" },
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            AdminSectionTab.entries.forEach { tab ->
                                NavigationDrawerItem(
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                                    selected = activeTab == tab,
                                    onClick = {
                                        activeTab = tab
                                        onSelectDone()
                                    },
                                    icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("admin_nav_${tab.name.lowercase()}")
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider()
                            OutlinedButton(
                                onClick = {
                                    isUnlocked = false
                                    statusText = "Admin controller session locked."
                                    onSelectDone()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lock Session", style = MaterialTheme.typography.labelSmall)
                            }
                            if (isMasterAdminSignedIn) {
                                TextButton(
                                    enabled = !isBusy,
                                    onClick = {
                                        scope.launch {
                                            repository.signOutAdmin()
                                            adminEmail = null
                                            isMasterAdminSignedIn = false
                                            isUnlocked = false
                                            onSessionStateChanged(false)
                                            statusText = "Signed out of Master Admin."
                                        }
                                        onSelectDone()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_firebase_signout_btn")
                                ) {
                                    Text("Sign Out Google Admin", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    val enabledFeatureCount = remember(draft.features) {
                        val f = draft.features
                        listOf(
                            f.apkDownloadInDrawer, f.search, f.zones, f.mp4Mode, f.mp3Mode,
                            f.backgroundAudio, f.downloads, f.aiAssistant, f.autoDub, f.sponsorSkip,
                            f.faceBlur, f.playlists, f.queue, f.offlineLibrary, f.updateChecker
                        ).count { it }
                    }
                    val enabledPlatformCount = remember(draft.platformControls) {
                        listOf(
                            draft.platformControls.web.enabled,
                            draft.platformControls.androidApk.enabled,
                            draft.platformControls.windowsExe.enabled
                        ).count { it }
                    }

                    val mainWorkspace: @Composable (showMenuButton: Boolean) -> Unit = { showMenuButton ->
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top Studio Header Bar
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (showMenuButton) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("admin_drawer_open_btn")
                                        ) {
                                            Icon(Icons.Filled.Menu, contentDescription = "Open admin menu")
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeTab.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "TRICK A4IF Admin Studio • ${if (config.isSyncedFromFirebase) "Cloud Synced" else "Ready"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (!isMasterAdminSignedIn) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = triggerAdminSignIn,
                                            modifier = Modifier.testTag("admin_firebase_connect_btn")
                                        ) {
                                            Text("Sign In", style = MaterialTheme.typography.labelSmall)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onDismiss,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_switch_to_youtube_btn")
                                        ) {
                                            Text("YouTube", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.testTag("admin_studio_close_btn")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Minimize Admin Studio")
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Scrollable Main Section Body
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Compact Live KPI Strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AdminKpiTile("Sync", if (config.isSyncedFromFirebase) "LIVE" else "LOCAL", Modifier.weight(1f))
                                    AdminKpiTile("Features", "$enabledFeatureCount / 15", Modifier.weight(1f))
                                    AdminKpiTile("Platforms", "$enabledPlatformCount / 3", Modifier.weight(1f))
                                    AdminKpiTile("Developer", "TRICK A4IF", Modifier.weight(1f))
                                }

                                if (!statusText.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = statusText.orEmpty(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                when (activeTab) {
                                    AdminSectionTab.HEALTH -> {
                                        AdminHealthMirrorsSection(
                                            mediaApiClient = mediaApiClient,
                                            aiAssistantClient = aiAssistantClient,
                                            cloudflareWorkerUrl = draft.cloudflareWorkerUrl,
                                            cloudflareEnabled = draft.cloudflareEnabled,
                                            cloudflareBackupWorkerUrls = draft.cloudflareBackupWorkerUrls,
                                            liveDebugReport = liveDebugReport,
                                            isDebugRunning = isDebugRunning,
                                            onRunLiveDebug = { onRunLiveDebug(draft) },
                                            onFixFeatureIssue = { issueId ->
                                                onFixFeatureIssue(issueId, draft) { msg ->
                                                    statusText = msg
                                                }
                                            },
                                            onAutoFixAllIssues = {
                                                onAutoFixAllIssues(draft) { msg ->
                                                    statusText = msg
                                                }
                                            },
                                            onFixMirror = { mirrorKey ->
                                                onFixMirror(mirrorKey) { msg ->
                                                    statusText = msg
                                                }
                                            },
                                            onCloudflareConfigChange = { url, enabled, backups ->
                                                draft = draft.copy(
                                                    cloudflareWorkerUrl = url,
                                                    cloudflareEnabled = enabled,
                                                    cloudflareBackupWorkerUrls = backups
                                                )
                                                val total = (if (url.isNotBlank()) 1 else 0) + backups.size
                                                statusText = if (enabled && total > 0) {
                                                    "Cloudflare Edge Pool ready ($total worker${if (total > 1) "s" else ""}). Tap Publish to sync Android & Web."
                                                } else {
                                                    "Cloudflare Edge Relay updated in draft."
                                                }
                                            }
                                        )
                                    }

                                    AdminSectionTab.AI_SUPPORT -> {
                                        AdminFreeAiSupportSection(
                                            aiClient = aiAssistantClient,
                                            mediaApiClient = mediaApiClient,
                                            draft = draft,
                                            onApplyAnnouncement = { title, body ->
                                                draft = draft.copy(
                                                    showCustomAnnouncement = true,
                                                    customAnnouncementTitle = title,
                                                    customAnnouncementBody = body
                                                )
                                                statusText = "Applied AI announcement to draft! Tap Publish below."
                                            },
                                            onApplyWelcomeBanner = { msg ->
                                                draft = draft.copy(showWelcomeBanner = true, welcomeMessage = msg)
                                                statusText = "Applied AI welcome banner to draft! Tap Publish below."
                                            },
                                            onUpdateTrainingNotes = { notes ->
                                                draft = draft.copy(customAiTrainingNotes = notes.take(3000))
                                            },
                                            onSaveTrainingNotes = { notes ->
                                                val cleaned = notes.trim().take(3000)
                                                val updatedDraft = draft.copy(customAiTrainingNotes = cleaned)
                                                draft = updatedDraft
                                                isBusy = true
                                                scope.launch {
                                                    val res = repository.saveConfigToFirebase(
                                                        current = config,
                                                        draft = updatedDraft,
                                                        activeLogoPreset = selectedLogo
                                                    )
                                                    isBusy = false
                                                    res.onSuccess { saved ->
                                                        onConfigUpdated(saved)
                                                        draft = saved
                                                        statusText = "AI Training saved live to Firebase! Active across Web & Android."
                                                    }.onFailure { err ->
                                                        statusText = err.message ?: "Saved locally; sign in as Master Admin to sync live."
                                                    }
                                                }
                                            },
                                            onUpdateDailyAiLimit = { newLimit ->
                                                draft = draft.copy(dailyAiChatLimit = newLimit.coerceIn(0, 500))
                                            },
                                            onSaveDailyAiLimit = { newLimit ->
                                                val cleanLimit = newLimit.coerceIn(0, 500)
                                                val updatedDraft = draft.copy(dailyAiChatLimit = cleanLimit)
                                                draft = updatedDraft
                                                isBusy = true
                                                scope.launch {
                                                    val res = repository.saveConfigToFirebase(
                                                        current = config,
                                                        draft = updatedDraft,
                                                        activeLogoPreset = selectedLogo
                                                    )
                                                    isBusy = false
                                                    res.onSuccess { saved ->
                                                        onConfigUpdated(saved)
                                                        draft = saved
                                                        val label = if (saved.dailyAiChatLimit <= 0) "Unlimited" else "${saved.dailyAiChatLimit}/day"
                                                        statusText = "Free AI Daily Limit ($label) saved live across Android & Web!"
                                                    }.onFailure { err ->
                                                        statusText = err.message ?: "Saved locally; sign in as Master Admin to sync live."
                                                    }
                                                }
                                            },
                                            onStatusMessage = { statusText = it }
                                        )
                                    }

                                    AdminSectionTab.PLATFORMS -> {
                                        AdminPlatformControlsSection(
                                            draft = draft,
                                            onDraftChange = { draft = it }
                                        )
                                    }

                                    AdminSectionTab.BACKUPS -> {
                                        AdminBackupsSection(
                                            draft = draft,
                                            repository = repository,
                                            isMasterAdminSignedIn = isMasterAdminSignedIn,
                                            onRestoreDraft = { restored ->
                                                draft = restored
                                                selectedLogo = AppLogoPreset.fromId(restored.activeLogoId)
                                            },
                                            onStatusMessage = { statusText = it }
                                        )
                                    }

                                    AdminSectionTab.BRANDING -> {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                AppBrandLogoBadge(
                                                    config = draft,
                                                    logoVersion = localLogoVersion,
                                                    sizeDp = 52
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = draft.appDisplayName.ifBlank { "TRICK A4IF TUBE" },
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = parseAdminAccentColor(
                                                            draft.accentColorHex,
                                                            MaterialTheme.colorScheme.primary
                                                        )
                                                    )
                                                    Text(
                                                        text = draft.promoTeamName.ifBlank { "TRICK A4IF" },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = "Custom App Logo (Upload Image or Cloud URL)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    customLogoPicker.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("admin_upload_custom_logo_btn")
                                            ) {
                                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Upload Custom Logo", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    AppLogoManager.clearCustomLogo(context)
                                                    val ver = AppLogoManager.getCustomLogoVersion(context)
                                                    localLogoVersion = ver
                                                    onCustomLogoChanged(ver)
                                                    draft = draft.copy(customLogoUrl = "")
                                                    statusText = "Cleared custom logo; reverted to selected launcher preset."
                                                },
                                                modifier = Modifier.testTag("admin_clear_custom_logo_btn")
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear custom logo", modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        OutlinedTextField(
                                            value = draft.customLogoUrl,
                                            onValueChange = { draft = draft.copy(customLogoUrl = it) },
                                            label = { Text("Remote Custom Logo URL (https:// PNG/JPG/WebP)") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_custom_logo_url_input")
                                        )

                                        Text(
                                            text = "Launcher Icon Presets",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            AppLogoPreset.entries.forEach { preset ->
                                                val isSelected = selectedLogo == preset
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                            else MaterialTheme.colorScheme.surfaceVariant
                                                        )
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.secondary
                                                            else MaterialTheme.colorScheme.outline,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable {
                                                            selectedLogo = preset
                                                            draft = draft.copy(activeLogoId = preset.id)
                                                            val applied = AppLogoManager.applyLogoPreset(context, preset)
                                                            statusText = if (applied) {
                                                                "Launcher icon switched to ${preset.label}."
                                                            } else {
                                                                "Selected ${preset.label}."
                                                            }
                                                        }
                                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                                        .testTag("logo_preset_${preset.id}")
                                                ) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context)
                                                            .data(preset.previewDrawable)
                                                            .crossfade(false)
                                                            .build(),
                                                        contentDescription = preset.label,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = preset.label.substringBefore(" "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = "Brand Accent Color",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            ACCENT_SWATCHES.forEach { (hex, label) ->
                                                val swatchColor = parseAdminAccentColor(hex, MaterialTheme.colorScheme.primary)
                                                val selected = draft.accentColorHex.equals(hex, ignoreCase = true)
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .clickable(onClickLabel = "Select $label accent color") {
                                                            draft = draft.copy(accentColorHex = hex)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(32.dp)
                                                            .clip(CircleShape)
                                                            .background(swatchColor)
                                                            .border(
                                                                width = if (selected) 3.dp else 1.dp,
                                                                color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
                                                                shape = CircleShape
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = draft.accentColorHex,
                                            onValueChange = { draft = draft.copy(accentColorHex = it) },
                                            label = { Text("Custom Accent Hex (blank = default)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = draft.appDisplayName,
                                            onValueChange = { draft = draft.copy(appDisplayName = it) },
                                            label = { Text("App Display Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = draft.promoTeamName,
                                            onValueChange = { draft = draft.copy(promoTeamName = it) },
                                            label = { Text("Developer / Brand Badge Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        ControllerToggleRow(
                                            label = "Show Welcome Banner",
                                            checked = draft.showWelcomeBanner,
                                            onCheckedChange = { draft = draft.copy(showWelcomeBanner = it) }
                                        )
                                        OutlinedTextField(
                                            value = draft.welcomeMessage,
                                            onValueChange = { draft = draft.copy(welcomeMessage = it) },
                                            label = { Text("Welcome Banner Message") },
                                            maxLines = 3,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        Text(
                                            text = "Live-Synced Admin Contact Info (Updates All Apps)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        OutlinedTextField(
                                            value = draft.supportEmail,
                                            onValueChange = { draft = draft.copy(supportEmail = it.take(160)) },
                                            label = { Text("Support Email") },
                                            placeholder = { Text("Support email") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_support_email_input")
                                        )
                                        OutlinedTextField(
                                            value = draft.supportWhatsapp,
                                            onValueChange = { draft = draft.copy(supportWhatsapp = it.take(40)) },
                                            label = { Text("WhatsApp Number (with country code)") },
                                            placeholder = { Text("WhatsApp number") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_support_whatsapp_input")
                                        )
                                        OutlinedTextField(
                                            value = draft.supportPhone,
                                            onValueChange = { draft = draft.copy(supportPhone = it.take(40)) },
                                            label = { Text("Support Phone Number") },
                                            placeholder = { Text("Telegram / Phone") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_support_phone_input")
                                        )
                                    }

                                    AdminSectionTab.FEATURES -> {
                                        Text(
                                            text = "Live Feature Controls & Defaults",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    draft = draft.copy(features = AppFeatureFlags())
                                                    statusText = "All 15 features enabled."
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Enable All", style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    draft = draft.copy(
                                                        features = AppFeatureFlags(
                                                            apkDownloadInDrawer = true,
                                                            search = true,
                                                            zones = true,
                                                            mp4Mode = true,
                                                            mp3Mode = true,
                                                            backgroundAudio = true,
                                                            downloads = false,
                                                            aiAssistant = false,
                                                            autoDub = false,
                                                            sponsorSkip = false,
                                                            faceBlur = false,
                                                            playlists = false,
                                                            queue = false,
                                                            offlineLibrary = false,
                                                            updateChecker = true
                                                        )
                                                    )
                                                    statusText = "Applied Lite / Minimal feature profile."
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Minimal Mode", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Default Mode:",
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            FilterChip(
                                                selected = draft.defaultPlaybackMode != "MP3",
                                                onClick = { draft = draft.copy(defaultPlaybackMode = "MP4") },
                                                label = { Text("MP4 Video") }
                                            )
                                            FilterChip(
                                                selected = draft.defaultPlaybackMode == "MP3",
                                                onClick = { draft = draft.copy(defaultPlaybackMode = "MP3") },
                                                label = { Text("MP3 Audio") }
                                            )
                                        }
                                        OutlinedTextField(
                                            value = draft.defaultZoneId,
                                            onValueChange = { draft = draft.copy(defaultZoneId = it) },
                                            label = { Text("Default Startup Zone ID") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        val f = draft.features
                                        ControllerToggleRow("YouTube Search Bar", f.search) {
                                            draft = draft.copy(features = f.copy(search = it))
                                        }
                                        ControllerToggleRow("Category Zones & Filters", f.zones) {
                                            draft = draft.copy(features = f.copy(zones = it))
                                        }
                                        ControllerToggleRow("MP4 Video Playback Mode", f.mp4Mode) {
                                            draft = draft.copy(features = f.copy(mp4Mode = it))
                                        }
                                        ControllerToggleRow("MP3 Audio-Only Mode (Video Off)", f.mp3Mode) {
                                            draft = draft.copy(features = f.copy(mp3Mode = it))
                                        }
                                        ControllerToggleRow("Background Audio Playback", f.backgroundAudio) {
                                            draft = draft.copy(features = f.copy(backgroundAudio = it))
                                        }
                                        ControllerToggleRow("MP4 / MP3 Downloads", f.downloads) {
                                            draft = draft.copy(features = f.copy(downloads = it))
                                        }
                                        ControllerToggleRow("AI Assistant", f.aiAssistant) {
                                            draft = draft.copy(features = f.copy(aiAssistant = it))
                                        }
                                        ControllerToggleRow("Auto Video Dubbing & Captions", f.autoDub) {
                                            draft = draft.copy(features = f.copy(autoDub = it))
                                        }
                                        ControllerToggleRow("Privacy Face Blur Shield", f.faceBlur) {
                                            draft = draft.copy(features = f.copy(faceBlur = it))
                                        }
                                        ControllerToggleRow("Custom Playlists Tab", f.playlists) {
                                            draft = draft.copy(features = f.copy(playlists = it))
                                        }
                                        ControllerToggleRow("Up Next Queue & History Tab", f.queue) {
                                            draft = draft.copy(features = f.copy(queue = it))
                                        }
                                        ControllerToggleRow("Offline Media Library Tab", f.offlineLibrary) {
                                            draft = draft.copy(features = f.copy(offlineLibrary = it))
                                        }
                                    }

                                    AdminSectionTab.RELEASES -> {
                                        Text(
                                            text = "Live Feature Notice & Announcement Push",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ControllerToggleRow(
                                            label = "Push Live Feature / Notice Banner",
                                            checked = draft.showCustomAnnouncement,
                                            onCheckedChange = { draft = draft.copy(showCustomAnnouncement = it) }
                                        )
                                        OutlinedTextField(
                                            value = draft.customAnnouncementTitle,
                                            onValueChange = { draft = draft.copy(customAnnouncementTitle = it) },
                                            label = { Text("Feature / Update Title") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = draft.customAnnouncementBody,
                                            onValueChange = { draft = draft.copy(customAnnouncementBody = it) },
                                            label = { Text("Feature / Update Details") },
                                            maxLines = 3,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = draft.customAnnouncementUrl,
                                            onValueChange = { draft = draft.copy(customAnnouncementUrl = it) },
                                            label = { Text("Action Link URL (optional https://)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    AdminSectionTab.ACTIVATION -> {
                                        AdminActivationSection(
                                            isMasterAdminSignedIn = isMasterAdminSignedIn,
                                            activationRepo = activationRepo,
                                            adminRepo = repository,
                                            onStatusMessage = { statusText = it },
                                            onBanListChanged = onBanListChanged
                                        )
                                    }

                                    AdminSectionTab.FEEDBACK -> {
                                        AdminFeedbackSection(
                                            isMasterAdminSignedIn = isMasterAdminSignedIn,
                                            feedbackRepo = feedbackRepo,
                                            onStatusMessage = { statusText = it }
                                        )
                                    }

                                    AdminSectionTab.ACCESS -> {
                                        AdminAccessSecuritySection(
                                            draft = draft,
                                            isMasterAdminSignedIn = isMasterAdminSignedIn,
                                            repository = repository,
                                            onDraftChange = { draft = it },
                                            onStatusMessage = { statusText = it },
                                            onBanListChanged = onBanListChanged
                                        )
                                    }

                                    AdminSectionTab.SECURITY -> {
                                        ControllerToggleRow(
                                            label = "Block Logo Change (Firebase Lock)",
                                            checked = draft.logoChangeLocked,
                                            onCheckedChange = { draft = draft.copy(logoChangeLocked = it) }
                                        )
                                        ControllerToggleRow(
                                            label = "Strict Anti-MT / Anti-Tamper Shield",
                                            checked = draft.antiTamperStrict,
                                            onCheckedChange = { draft = draft.copy(antiTamperStrict = it) }
                                        )
                                        ControllerToggleRow(
                                            label = "Maintenance Lock Screen",
                                            checked = draft.maintenanceMode,
                                            onCheckedChange = { draft = draft.copy(maintenanceMode = it) }
                                        )
                                        if (draft.maintenanceMode) {
                                            OutlinedTextField(
                                                value = draft.maintenanceMessage,
                                                onValueChange = { draft = draft.copy(maintenanceMessage = it) },
                                                label = { Text("Maintenance Message") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Text(
                                            text = "Strict Firebase-only security is active: Admin access is enforced exclusively by verified Google Sign-In and server-side Firestore rules with zero local/hardcoded passwords.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                AppLogoManager.clearCustomLogo(context)
                                                val ver = AppLogoManager.getCustomLogoVersion(context)
                                                localLogoVersion = ver
                                                onCustomLogoChanged(ver)
                                                selectedLogo = AppLogoPreset.DEFAULT
                                                draft = AppControllerConfig(
                                                    adminUid = config.adminUid,
                                                    adminEmail = "",
                                                    allowedAdminEmails = emptyList(),
                                                    logoChangeLocked = true
                                                )
                                                statusText = "Reset draft to factory defaults. Tap Publish to save."
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Reset Config to Factory Defaults")
                                        }
                                    }
                                }
                            }

                            // Sticky Footer Action Bar
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        enabled = !isBusy && isMasterAdminSignedIn,
                                        onClick = publishAllChanges,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_save_firebase_btn")
                                    ) {
                                        Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            when {
                                                isBusy -> "Publishing…"
                                                !isMasterAdminSignedIn -> "Sign In to Publish"
                                                else -> "Publish All Changes to Firebase"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(onClick = onDismiss) {
                                        Text("Close")
                                    }
                                }
                            }
                        }
                    }

                    if (isWideLayout) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            sidebarContent {}
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                mainWorkspace(false)
                            }
                        }
                    } else {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet(
                                    drawerContainerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    sidebarContent {
                                        scope.launch { drawerState.close() }
                                    }
                                }
                            }
                        ) {
                            mainWorkspace(true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ControllerToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
