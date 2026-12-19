package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.FeedbackRepository
import com.example.firebase.UserFeedbackRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatFeedbackDate(ms: Long): String {
    if (ms <= 0L) return "Just now"
    return runCatching {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(ms))
    }.getOrDefault("")
}

/**
 * Admin Studio section for reviewing, replying to, and deleting user feedback stored in Firestore.
 */
@Composable
fun AdminFeedbackSection(
    isMasterAdminSignedIn: Boolean,
    feedbackRepo: FeedbackRepository,
    onStatusMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var feedbacks by remember { mutableStateOf<List<UserFeedbackRecord>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    val replyDrafts = remember { mutableStateMapOf<String, String>() }

    fun refresh() {
        if (!isMasterAdminSignedIn) return
        isLoading = true
        scope.launch {
            feedbackRepo.fetchAllFeedbacks(60)
                .onSuccess { list ->
                    feedbacks = list
                    list.forEach { item ->
                        if (replyDrafts[item.feedbackId] == null && item.adminReply.isNotBlank()) {
                            replyDrafts[item.feedbackId] = item.adminReply
                        }
                    }
                }
                .onFailure { onStatusMessage(it.message ?: "Could not load user feedback.") }
            isLoading = false
        }
    }

    LaunchedEffect(isMasterAdminSignedIn) {
        if (isMasterAdminSignedIn) refresh()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isMasterAdminSignedIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Sign in with the verified Firebase Master Admin Google account to read, reply, or delete user feedback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "User Feedback (${feedbacks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                enabled = !isLoading,
                onClick = { refresh() },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("admin_feedback_refresh_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (feedbacks.isEmpty()) {
            Text(
                text = "No user feedback submitted yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            feedbacks.forEach { item ->
                val currentReply = replyDrafts[item.feedbackId] ?: item.adminReply
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .testTag("admin_feedback_card_${item.feedbackId}")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.nickname.ifBlank { "User" }} • ${item.status}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.status == "REPLIED") MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${item.platform.uppercase()} v${item.appVersion} • ID: ${item.deviceId.take(14)} • ${formatFeedbackDate(item.createdAtMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        feedbackRepo.deleteFeedback(item.feedbackId)
                                            .onSuccess {
                                                onStatusMessage("Deleted feedback from ${item.nickname}.")
                                                refresh()
                                            }
                                            .onFailure { onStatusMessage(it.message ?: "Failed to delete feedback.") }
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_feedback_delete_${item.feedbackId}")
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete feedback",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Text(
                            text = item.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = currentReply,
                            onValueChange = { replyDrafts[item.feedbackId] = it.take(1000) },
                            label = { Text("Admin Reply") },
                            placeholder = { Text("Write reply visible to this user…") },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_feedback_reply_input_${item.feedbackId}")
                        )

                        Button(
                            enabled = currentReply.trim().isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    feedbackRepo.replyToFeedback(item.feedbackId, currentReply)
                                        .onSuccess {
                                            onStatusMessage("Reply sent to ${item.nickname}.")
                                            refresh()
                                        }
                                        .onFailure { onStatusMessage(it.message ?: "Failed to send reply.") }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_feedback_reply_btn_${item.feedbackId}")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (item.adminReply.isBlank()) "Send Reply" else "Update Reply")
                        }
                    }
                }
            }
        }
    }
}
