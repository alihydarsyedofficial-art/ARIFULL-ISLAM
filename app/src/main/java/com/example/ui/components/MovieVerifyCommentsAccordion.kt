package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.model.ChannelTrustStatus
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict

/**
 * Togglable "AI Movie Verify & Viewer Comments" panel placed directly beneath the video player.
 * Displays:
 * - Verified (Real) vs Non-Verified (Fake/Mismatch) verdict pill
 * - AI-suggested Real Movie/Natok Name vs Uploaded Title
 * - Thumbnail Vision Check + Web/Google Cross-Check + Viewer Comment Sentiment
 * - Scrollable real YouTube viewer comments with fake-warning highlights
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieVerifyCommentsAccordion(
    currentVideoId: String,
    state: MovieVerificationState,
    appLanguage: AppLanguage,
    onToggleExpanded: () -> Unit,
    onRequestVerify: () -> Unit,
    isReportedFake: Boolean = false,
    onReportFake: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val matchesCurrent = state.videoId == currentVideoId
    val isChecking = state.isLoading && (matchesCurrent || state.videoId.isBlank())
    val hasResult = matchesCurrent && state.verdict != MovieVerifyVerdict.UNKNOWN
    val isVerifiedReal = hasResult && state.verdict == MovieVerifyVerdict.VERIFIED_REAL
    val isNonVerified = hasResult && state.verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE

    val verifiedColor = Color(0xFF16A34A)
    val nonVerifiedColor = Color(0xFFDC2626)
    val accentColor = when {
        isVerifiedReal -> verifiedColor
        isNonVerified -> nonVerifiedColor
        else -> MaterialTheme.colorScheme.secondary
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (state.isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "movie_verify_chevron"
    )

    val titleLabel = when (appLanguage) {
        AppLanguage.BN -> "AI মুভি ভেরিফাই ও কমেন্ট"
        AppLanguage.HI -> "AI मूवी वेरिफाई और कमेंट्स"
        else -> "AI Movie Verify & Comments"
    }

    val badgeLabel = when {
        isChecking -> "Checking..."
        isVerifiedReal -> "Verified • Real"
        isNonVerified -> "Non-Verified"
        else -> "Verify"
    }

    val subtitleText = when {
        isChecking -> "Scanning thumbnail, web & viewer comments…"
        hasResult && state.detectedRealTitle.isNotBlank() -> "Real Title: ${state.detectedRealTitle}"
        matchesCurrent && !state.error.isNullOrBlank() -> "Tap to retry authenticity check"
        else -> "Tap to verify real movie name, thumbnail & viewer comments"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (hasResult || state.isExpanded) {
                    accentColor.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                },
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("movie_verify_comments_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (min 50dp accessible touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clickable(role = Role.Button) { onToggleExpanded() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("movie_verify_toggle_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isChecking -> CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = accentColor
                            )
                            isVerifiedReal -> Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = "Verified real movie",
                                tint = verifiedColor,
                                modifier = Modifier.size(17.dp)
                            )
                            isNonVerified -> Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Non-verified movie mismatch",
                                tint = nonVerifiedColor,
                                modifier = Modifier.size(17.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = "Verify movie and analyze comments",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = titleLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accentColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (state.isExpanded) "Collapse verification panel" else "Expand verification panel",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }

            AnimatedVisibility(
                visible = state.isExpanded,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (isChecking) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Inspecting thumbnail, Google/Web facts & YouTube comments…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (hasResult) {
                        // Real Title vs Uploaded Title Box
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentColor.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = accentColor.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isVerifiedReal) "✓ VERIFIED • 100% REAL" else "⚠ NON-VERIFIED • FAKE / MISMATCH",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    )
                                    if (state.confidencePercent > 0) {
                                        Text(
                                            text = "${state.confidencePercent}% confidence",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "AI Suggested Real Movie/Natok Name:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = state.detectedRealTitle.ifBlank { state.uploadedTitle },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (state.fakeTitleDetected && state.uploadedTitle.isNotBlank()) {
                                    Text(
                                        text = "Uploaded Title (Flagged): ${state.uploadedTitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = nonVerifiedColor.copy(alpha = 0.9f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Flagged Fake Uploader Channel Alert Box (72h Channel Account Audit)
                        val chRep = state.channelReputation
                        if (chRep != null && (chRep.status == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL || chRep.status == ChannelTrustStatus.SUSPICIOUS)) {
                            val isFlaggedFakeCh = chRep.status == ChannelTrustStatus.FAKE_UPLOADER_CHANNEL
                            val chColor = if (isFlaggedFakeCh) nonVerifiedColor else Color(0xFFD97706)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = chColor.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, chColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .testTag("fake_uploader_channel_alert")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = if (isFlaggedFakeCh) {
                                            "🚫 FLAGGED FAKE UPLOADER CHANNEL (ফেক চ্যানেল)"
                                        } else {
                                            "⚠ SUSPICIOUS UPLOADER ACCOUNT"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chColor
                                    )
                                    Text(
                                        text = "${chRep.channelName} • ${chRep.fakeUploadCount} fake upload(s) flagged • 72h channel audit",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (chRep.reasons.isNotEmpty()) {
                                        Text(
                                            text = chRep.reasons.first(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Thumbnail, Web & Comment Signal Breakdown
                        if (state.thumbnailMatchSummary.isNotBlank()) {
                            VerifyInfoRow(
                                icon = Icons.Filled.RemoveRedEye,
                                label = "4-Frame Thumbnail vs Inside-Video Check",
                                body = state.thumbnailMatchSummary,
                                tint = accentColor
                            )
                        }
                        if (state.webCrossCheckSummary.isNotBlank()) {
                            VerifyInfoRow(
                                icon = Icons.Filled.Public,
                                label = "Web / Google Cross-Check",
                                body = state.webCrossCheckSummary,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (state.commentSummary.isNotBlank()) {
                            VerifyInfoRow(
                                icon = Icons.Filled.ChatBubbleOutline,
                                label = "Viewer Comment Analysis",
                                body = state.commentSummary,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (state.fromCloudCache) {
                                MiniStatChip(
                                    text = "☁ Global Cloud Cache",
                                    tint = Color(0xFF0EA5E9)
                                )
                            }
                            if (state.communityFlagged || state.communityFakeReports > 0 || isReportedFake) {
                                val reportCount = state.communityFakeReports.coerceAtLeast(if (isReportedFake) 1 else 0)
                                MiniStatChip(
                                    text = if (state.communityFlagged || reportCount >= 3) {
                                        "🚩 Community Flagged ($reportCount)"
                                    } else {
                                        "🚩 $reportCount Community Report${if (reportCount == 1) "" else "s"}"
                                    },
                                    tint = Color(0xFFEA580C)
                                )
                            }
                            if (state.heroMismatchDetected || state.thumbnailVsVideoMismatch) {
                                MiniStatChip(
                                    text = "⚠ Hero / Inside-Video Mismatch",
                                    tint = nonVerifiedColor
                                )
                            }
                            if (state.isNonMovieBlogOrVlog) {
                                MiniStatChip(
                                    text = "⚠ Non-Movie Vlog/Blog Detected",
                                    tint = Color(0xFFD97706)
                                )
                            }
                            if (state.inVideoFramesChecked > 0) {
                                MiniStatChip(
                                    text = "${state.inVideoFramesChecked} In-Video Frames • 72h Cache",
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            MiniStatChip(
                                text = "${state.comments.size} Comments Analyzed",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            if (state.fakeCommentCount > 0) {
                                MiniStatChip(
                                    text = "⚠ ${state.fakeCommentCount} Fake Warnings",
                                    tint = nonVerifiedColor
                                )
                            }
                            if (state.realCommentCount > 0) {
                                MiniStatChip(
                                    text = "✓ ${state.realCommentCount} Positive",
                                    tint = verifiedColor
                                )
                            }
                        }

                        // Real YouTube Viewer Comments Preview
                        if (state.comments.isNotEmpty()) {
                            Text(
                                text = "Real YouTube Viewer Comments",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.comments.take(10).forEach { c ->
                                    val commentBorder = when {
                                        c.flagsFake -> nonVerifiedColor.copy(alpha = 0.45f)
                                        c.flagsReal -> verifiedColor.copy(alpha = 0.35f)
                                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, commentBorder, RoundedCornerShape(9.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = c.author,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (c.flagsFake) {
                                                    Text(
                                                        text = "⚠ Fake Flag",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = nonVerifiedColor,
                                                        fontSize = 10.sp
                                                    )
                                                } else if (c.flagsReal) {
                                                    Text(
                                                        text = "✓ Authentic",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = verifiedColor,
                                                        fontSize = 10.sp
                                                    )
                                                } else if (c.publishedText.isNotBlank()) {
                                                    Text(
                                                        text = c.publishedText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                            Text(
                                                text = c.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onRequestVerify,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("movie_reverify_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Re-Verify Title, Thumbnail & Comments")
                        }
                        if (onReportFake != null) {
                            val reportLabel = when {
                                isReportedFake && appLanguage == AppLanguage.BN -> "ফেক রিপোর্ট করা হয়েছে ✓ (পুনরায় দেখুন)"
                                isReportedFake -> "Reported Fake ✓ (View / Re-Audit)"
                                appLanguage == AppLanguage.BN -> "ফেক মুভি / চ্যানেল রিপোর্ট করুন"
                                appLanguage == AppLanguage.HI -> "फेक मूवी / चैनल रिपोर्ट करें"
                                else -> "Report Fake Movie / Channel"
                            }
                            OutlinedButton(
                                onClick = onReportFake,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = nonVerifiedColor
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("movie_report_fake_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Flag,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(reportLabel)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onRequestVerify,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("movie_verify_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Analyze Comments & Verify Real Movie Title")
                        }
                        if (onReportFake != null) {
                            val reportLabel = when {
                                isReportedFake && appLanguage == AppLanguage.BN -> "ফেক রিপোর্ট করা হয়েছে ✓"
                                isReportedFake -> "Reported Fake ✓"
                                appLanguage == AppLanguage.BN -> "ফেক মুভি / চ্যানেল রিপোর্ট করুন"
                                appLanguage == AppLanguage.HI -> "फेक मूवी / चैनल रिपोर्ट करें"
                                else -> "Report Fake Movie / Channel"
                            }
                            OutlinedButton(
                                onClick = onReportFake,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = nonVerifiedColor
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("movie_report_fake_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Flag,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(reportLabel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerifyInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    body: String,
    tint: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniStatChip(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
