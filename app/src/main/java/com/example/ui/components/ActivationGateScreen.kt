package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.firebase.ActivationAccessState
import com.example.firebase.ActivationCodeRules
import com.example.firebase.ActivationRepository
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AppControllerConfig
import kotlinx.coroutines.launch

/**
 * Unbypassable fail-closed Activation & Ban Gate screen.
 * Master Admin access is intentionally hidden — tap the brand logo or team footer 5 times
 * to open the hidden Admin Studio (authenticated via Firebase Google Sign-In).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivationGateScreen(
    state: ActivationAccessState,
    controllerConfig: AppControllerConfig,
    customLogoVersion: Long,
    activationRepo: ActivationRepository,
    adminRepo: AdminControllerRepository,
    onAccessGranted: (ActivationAccessState.Allowed) -> Unit,
    onRetryCheck: () -> Unit,
    onOpenAdminPanel: () -> Unit
) {
    // Consume system Back press so users cannot dismiss or bypass the activation gate.
    BackHandler(enabled = true) {}

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nicknameInput by remember { mutableStateOf(activationRepo.savedNickname()) }
    var codeInput by remember { mutableStateOf(activationRepo.savedCode()) }
    var isBusy by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    var secretTapCount by remember { mutableIntStateOf(0) }
    var lastSecretTapMs by remember { mutableLongStateOf(0L) }
    val registerSecretTap: () -> Unit = {
        val now = System.currentTimeMillis()
        if (now - lastSecretTapMs > 2500L) {
            secretTapCount = 0
        }
        lastSecretTapMs = now
        secretTapCount += 1
        if (secretTapCount >= 5) {
            secretTapCount = 0
            onOpenAdminPanel()
        }
    }

    val submitCode: () -> Unit = {
        val cleaned = ActivationCodeRules.normalizeCode(codeInput)
        val cleanNick = nicknameInput.trim().take(60)
        codeInput = cleaned
        when {
            !ActivationCodeRules.isValidCodeFormat(cleaned) -> {
                localError = "Enter a valid activation code."
            }
            cleanNick.length < 2 -> {
                localError = "Please enter your nickname (at least 2 characters)."
            }
            else -> {
                isBusy = true
                localError = null
                scope.launch {
                    val res = activationRepo.redeemActivationCode(cleaned, adminRepo, cleanNick)
                    isBusy = false
                    res.onSuccess { allowed ->
                        onAccessGranted(allowed)
                    }.onFailure { err ->
                        localError = err.message ?: "Activation failed. Please verify your code."
                        if (err is SecurityException || activationRepo.isLocallyLocked()) {
                            onRetryCheck()
                        }
                    }
                }
            }
        }
    }

    val openSupportIntent: (Intent) -> Unit = { intent ->
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    val hasSupportContacts = controllerConfig.supportEmail.isNotBlank() ||
        controllerConfig.supportWhatsapp.isNotBlank() ||
        controllerConfig.supportPhone.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("activation_gate_root"),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    RoundedCornerShape(24.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = registerSecretTap
                        )
                        .testTag("activation_logo_secret_trigger")
                ) {
                    AppBrandLogoBadge(
                        config = controllerConfig,
                        logoVersion = customLogoVersion,
                        sizeDp = 64
                    )
                }

                Text(
                    text = controllerConfig.appDisplayName.ifBlank { "TRICK A4IF TUBE" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = controllerConfig.promoTeamName.ifBlank { "TRICK A4IF Team" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = registerSecretTap
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("activation_team_secret_trigger")
                )

                when (state) {
                    is ActivationAccessState.Checking -> {
                        Spacer(Modifier.height(8.dp))
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("activation_checking_spinner")
                        )
                        Text(
                            text = "Verifying device security & Firebase license…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    is ActivationAccessState.BlockedBan -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activation_blocked_ban_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Block,
                                    contentDescription = "Device or IP restricted",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Access Permanently Restricted",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = state.banStatus.reason.ifBlank {
                                        "This device or IP/Wi-Fi network has been permanently blocked by Admin. Reinstalling the app will not bypass this block."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Type: ${state.banStatus.banType} • IP: ${state.banStatus.ipAddress} • ID: ${state.banStatus.deviceId.take(14)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onRetryCheck,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("activation_ban_retry_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Re-check Ban Status")
                        }
                    }

                    is ActivationAccessState.VpnBlocked -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activation_vpn_blocked_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "VPN detected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "VPN / Tunnel Detected",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Access is paused while a VPN, proxy, or DNS tunnel (such as 1.1.1.1 or AdGuard) is active. Admin has been alerted. Turn it off and tap below to continue.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center
                                )
                                if (state.ipAddress.isNotBlank() || state.deviceInfo.isNotBlank()) {
                                    Text(
                                        text = "${state.deviceInfo.take(36)} • IP: ${state.ipAddress.ifBlank { "Checking" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onRetryCheck,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("activation_vpn_retry_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("I Turned Off VPN — Re-check")
                        }
                    }

                    is ActivationAccessState.RequiresActivation -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Protected activation",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Enter your Admin-issued Activation Code and your Nickname to unlock this device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = nicknameInput,
                            onValueChange = {
                                nicknameInput = it.take(40)
                                localError = null
                            },
                            label = { Text("Your Nickname") },
                            placeholder = { Text("Your name") },
                            leadingIcon = {
                                Icon(Icons.Filled.Person, contentDescription = null)
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activation_nickname_input")
                        )

                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = {
                                codeInput = it.uppercase().replace(" ", "")
                                localError = null
                            },
                            label = { Text("Activation Code") },
                            placeholder = { Text("Enter activation code") },
                            leadingIcon = {
                                Icon(Icons.Filled.Key, contentDescription = null)
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitCode() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activation_code_input")
                        )

                        val errorText = localError ?: state.errorMessage
                        if (!errorText.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("activation_error_banner")
                            ) {
                                Text(
                                    text = errorText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Button(
                            enabled = !isBusy && codeInput.isNotBlank() && nicknameInput.trim().length >= 2,
                            onClick = submitCode,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("activation_redeem_btn")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Verifying…")
                            } else {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Activate & Continue", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (state.deviceId.isNotBlank() || state.ipAddress.isNotBlank()) {
                            Text(
                                text = "Device Ref: ${state.deviceId.take(16)} • IP: ${state.ipAddress.ifBlank { "Checking" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is ActivationAccessState.Allowed -> Unit
                }

                // Live-synced Admin Support Contacts (only shown when configured in Admin Studio)
                if (hasSupportContacts) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Need a code or help? Contact Admin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (controllerConfig.supportWhatsapp.isNotBlank()) {
                            val waDigits = controllerConfig.supportWhatsapp.filter { it.isDigit() }
                            OutlinedButton(
                                onClick = {
                                    openSupportIntent(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$waDigits"))
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("activation_support_whatsapp_btn")
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = "WhatsApp support", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WhatsApp", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (controllerConfig.supportEmail.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    openSupportIntent(
                                        Intent(
                                            Intent.ACTION_SENDTO,
                                            Uri.parse("mailto:${controllerConfig.supportEmail.trim()}")
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("activation_support_email_btn")
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = "Email support", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Email", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (controllerConfig.supportPhone.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    openSupportIntent(
                                        Intent(
                                            Intent.ACTION_DIAL,
                                            Uri.parse("tel:${controllerConfig.supportPhone.trim()}")
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("activation_support_phone_btn")
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Call support", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Call", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
