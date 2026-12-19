package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.ActivationRepository
import com.example.firebase.AdminControllerRepository
import com.example.firebase.AppControllerConfig
import com.example.firebase.FeedbackRepository
import com.example.firebase.UserFeedbackRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatUserFeedbackDate(ms: Long): String {
    if (ms <= 0L) return "Just now"
    return runCatching {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("")
}

/**
 * User-facing Support & Feedback tab inside the Control Panel.
 * Displays live-synced Admin contact buttons (Email / WhatsApp / Phone) and lets users
 * submit feedback and read Admin replies.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportFeedbackDrawerTab(
    controllerConfig: AppControllerConfig
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activationRepo = remember(context) { ActivationRepository(context.applicationContext) }
    val adminRepo = remember(context) { AdminControllerRepository(context.applicationContext) }
    val feedbackRepo = remember(context) { FeedbackRepository(context.applicationContext) }

    var nickname by remember { mutableStateOf(activationRepo.savedNickname()) }
    var message by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var myFeedbacks by remember { mutableStateOf<List<UserFeedbackRecord>>(emptyList()) }

    fun loadReplies() {
        isRefreshing = true
        scope.launch {
            myFeedbacks = feedbackRepo.fetchMyFeedbacks()
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        loadReplies()
    }

    val openSupportIntent: (Intent) -> Unit = { intent ->
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    val hasContacts = controllerConfig.supportEmail.isNotBlank() ||
        controllerConfig.supportWhatsapp.isNotBlank() ||
        controllerConfig.supportPhone.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (hasContacts) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Contact Admin Support",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Live contact info synced from Admin Panel.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    .testTag("drawer_support_whatsapp_btn")
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = "WhatsApp", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WhatsApp")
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
                                    .testTag("drawer_support_email_btn")
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = "Email", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Email")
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
                                    .testTag("drawer_support_phone_btn")
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Call", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Call")
                            }
                        }
                    }
                }
            }
        }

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
                    Icon(Icons.Filled.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Send Feedback to Admin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = nickname,
                    onValueChange = {
                        nickname = it.take(40)
                        activationRepo.saveNickname(nickname)
                    },
                    label = { Text("Your Nickname") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_feedback_nickname_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it.take(1000)
                        statusText = null
                    },
                    label = { Text("Write feedback, bug report, or request") },
                    placeholder = { Text("Example: Video buffering slow or need feature…") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_feedback_message_input")
                )

                if (!statusText.isNullOrBlank()) {
                    Text(
                        text = statusText.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                    )
                }

                Button(
                    enabled = !isSubmitting && message.trim().length >= 3,
                    onClick = {
                        isSubmitting = true
                        statusText = null
                        isError = false
                        scope.launch {
                            val res = feedbackRepo.submitFeedback(adminRepo, nickname, message)
                            isSubmitting = false
                            res.onSuccess {
                                message = ""
                                statusText = "Feedback sent! Admin replies will appear below."
                                isError = false
                                loadReplies()
                            }.onFailure { err ->
                                statusText = err.message ?: "Failed to send feedback."
                                isError = true
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("drawer_feedback_send_btn")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sending…")
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Submit Feedback", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "My Feedback & Replies (${myFeedbacks.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                enabled = !isRefreshing,
                onClick = { loadReplies() },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("drawer_feedback_refresh_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Check", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (myFeedbacks.isEmpty()) {
            Text(
                text = "You haven't submitted any feedback yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            myFeedbacks.forEach { fb ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_feedback_item_${fb.feedbackId}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${fb.nickname} • ${formatUserFeedbackDate(fb.createdAtMs)} • ${fb.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = fb.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (fb.adminReply.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Admin Reply:",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = fb.adminReply,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
