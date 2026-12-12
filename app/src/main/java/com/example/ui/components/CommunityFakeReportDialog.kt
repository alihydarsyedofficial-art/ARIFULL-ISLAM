package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppLanguage
import com.example.model.CommunityFakeReasonCode
import com.example.model.MediaItem
import com.example.model.MovieVerificationState

private data class FakeReasonOption(
    val code: CommunityFakeReasonCode,
    val enTitle: String,
    val bnTitle: String,
    val hiTitle: String,
    val enDesc: String,
    val bnDesc: String,
    val hiDesc: String,
    val icon: ImageVector
)

private val FAKE_REASON_OPTIONS = listOf(
    FakeReasonOption(
        code = CommunityFakeReasonCode.HERO_THUMBNAIL_MISMATCH,
        enTitle = "Wrong Hero / Fake Thumbnail",
        bnTitle = "ভুল হিরো / ফেক থাম্বনেইল",
        hiTitle = "गलत हीरो / फेक थंबनेल",
        enDesc = "Thumbnail shows a famous actor or poster that is not inside the video.",
        bnDesc = "থাম্বনেইলে জনপ্রিয় হিরো বা পোস্টার দেওয়া কিন্তু ভিডিওর ভেতরে সে নেই।",
        hiDesc = "थंबनेल में मशहूर हीरो या पोस्टर है जो वीडियो के अंदर नहीं है।",
        icon = Icons.Filled.Warning
    ),
    FakeReasonOption(
        code = CommunityFakeReasonCode.DIFFERENT_MOVIE_INSIDE,
        enTitle = "Different Movie Inside",
        bnTitle = "ভেতরে অন্য মুভি চলছে",
        hiTitle = "अंदर दूसरी मूवी चल रही है",
        enDesc = "Title promises one movie, but a completely different movie plays.",
        bnDesc = "টাইটেলে এক মুভির নাম, কিন্তু প্লে করলে সম্পূর্ণ অন্য মুভি দেখায়।",
        hiDesc = "टाइटल में एक मूवी का नाम है, लेकिन अंदर दूसरी मूवी चलती है।",
        icon = Icons.Filled.Movie
    ),
    FakeReasonOption(
        code = CommunityFakeReasonCode.OLD_REUPLOAD,
        enTitle = "Old Movie Re-uploaded as New",
        bnTitle = "পুরোনো মুভি নতুন বলে রি-আপলোড",
        hiTitle = "पुरानी मूवी को नई बताकर री-अपलोड",
        enDesc = "An old movie disguised as a 2025/2026 brand-new release.",
        bnDesc = "পুরোনো মুভিকে নতুন রিলিজ বা ২০২৫/২০২৬ মুভি হিসেবে চালানো হচ্ছে।",
        hiDesc = "पुरानी मूवी को 2025/2026 की नई रिलीज बताकर अपलोड किया गया है।",
        icon = Icons.Filled.History
    ),
    FakeReasonOption(
        code = CommunityFakeReasonCode.CUT_OR_FAKE_CLIP,
        enTitle = "Cut Clip / Loop / Vlog / Trailer Edit",
        bnTitle = "কাটছাঁট / লুপ / ভুয়া ক্লিপ বা ভ্লগ",
        hiTitle = "कट क्लिप / लूप / फेक वीडियो या व्लॉग",
        enDesc = "Not a full real movie — edited clips, looping scenes, or reaction vlog.",
        bnDesc = "পূর্ণ মুভি নয় — কাটা ক্লিপ, বারবার লুপ, ট্রেইলার এডিট বা ভ্লগ ভিডিও।",
        hiDesc = "पूरी मूवी नहीं — कटी क्लिप, लूप सीन या रिएक्शन व्लॉग है।",
        icon = Icons.Filled.ContentCut
    ),
    FakeReasonOption(
        code = CommunityFakeReasonCode.CLICKBAIT_TITLE,
        enTitle = "Fake / Clickbait Title",
        bnTitle = "ক্লিকবেইট বা ভুয়া টাইটেল",
        hiTitle = "क्लिकबेट या फेक टाइटल",
        enDesc = "Misleading movie name, fake dubbing claim, or spam tags.",
        bnDesc = "বিভ্রান্তিকর মুভির নাম, ভুয়া ডাবিং দাবি বা স্প্যাম টাইটেল।",
        hiDesc = "भ्रामक मूवी नाम, फेक डबिंग दावा या स्पैम टाइटल।",
        icon = Icons.Filled.LocalOffer
    )
)

/**
 * Zero-sign-in Material 3 modal dialog allowing any viewer to flag a fake movie/thumbnail/channel
 * and optionally run a fresh AI forensic re-audit immediately.
 */
@Composable
fun CommunityFakeReportDialog(
    item: MediaItem,
    appLanguage: AppLanguage,
    verificationState: MovieVerificationState?,
    alreadyReported: Boolean,
    onDismiss: () -> Unit,
    onSubmitReport: (CommunityFakeReasonCode, String, Boolean) -> Unit,
    onTriggerReAudit: () -> Unit
) {
    var selectedReason by remember(item.id) { mutableStateOf(CommunityFakeReasonCode.HERO_THUMBNAIL_MISMATCH) }
    var note by remember(item.id) { mutableStateOf("") }
    var runReAudit by remember(item.id) { mutableStateOf(true) }

    val isBn = appLanguage == AppLanguage.BN
    val isHi = appLanguage == AppLanguage.HI
    val crimson = Color(0xFFDC2626)
    val crimsonSoft = Color(0xFFF87171)

    val titleText = when {
        isBn -> "ফেক মুভি / চ্যানেল রিপোর্ট করুন"
        isHi -> "फेक मूवी / चैनल रिपोर्ट करें"
        else -> "Report Fake Movie / Channel"
    }
    val subtitleText = when {
        isBn -> "কোনো সাইন-ইন ছাড়াই রিপোর্ট করুন — তাৎক্ষণিক ফেক ডিটেকশন আপডেট হবে।"
        isHi -> "बिना साइन-इन किए रिपोर्ट करें — तुरंत फेक डिटेक्शन अपडेट होगा।"
        else -> "No sign-in required — flags this upload instantly and refreshes AI forensic checks."
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(
                    width = 1.dp,
                    color = crimsonSoft.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(20.dp)
                )
                .testTag("community_fake_report_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(crimson.copy(alpha = 0.18f))
                                .border(1.dp, crimsonSoft.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flag,
                                contentDescription = stringResource(R.string.cd_report_fake_icon),
                                tint = crimsonSoft,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_report_fake_dialog_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close dialog",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Video Preview Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 84.dp, height = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0F172A))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val existingReports = verificationState?.communityFakeReports ?: 0
                            Text(
                                text = buildString {
                                    append(item.channel)
                                    if (existingReports > 0) {
                                        append(" • 🚩 $existingReports ")
                                        append(if (existingReports == 1) "Report" else "Reports")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (alreadyReported) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x2216A34A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0x554ADE80), RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isBn) {
                                        "আপনি ইতিমধ্যেই এই ভিডিওটি ফেক হিসেবে রিপোর্ট করেছেন"
                                    } else {
                                        "You already reported this video as fake"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4ADE80)
                                )
                            }
                            Text(
                                text = if (isBn) {
                                    "স্প্যাম প্রতিরোধে প্রতিটি ডিভাইস থেকে একটি ভিডিওতে সর্বোচ্চ ১ বার রিপোর্ট করা যায়। চাইলে নিচের বাটনে ট্যাপ করে নতুন AI ফরেনসিক রি-অডিট চালাতে পারেন।"
                                } else {
                                    "One report per video is stored on this device to prevent spam. You can still run a fresh AI forensic re-audit below."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onTriggerReAudit()
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("report_already_reaudit_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isBn) "AI রি-অডিট" else "Run AI Re-Audit")
                                }
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("report_already_close_btn")
                                ) {
                                    Text(if (isBn) "বন্ধ করুন" else "Close")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = when {
                            isBn -> "কেন এটি ফেক মনে হচ্ছে? একটি কারণ বেছে নিন:"
                            isHi -> "यह वीडियो फेक क्यों लग रहा है? एक कारण चुनें:"
                            else -> "Why is this movie fake? Select a reason:"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        FAKE_REASON_OPTIONS.forEach { opt ->
                            val selected = selectedReason == opt.code
                            val label = when {
                                isBn -> opt.bnTitle
                                isHi -> opt.hiTitle
                                else -> opt.enTitle
                            }
                            val desc = when {
                                isBn -> opt.bnDesc
                                isHi -> opt.hiDesc
                                else -> opt.enDesc
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    crimson.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) crimsonSoft.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(role = Role.RadioButton) { selectedReason = opt.code }
                                    .testTag("report_reason_${opt.code.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = null,
                                        tint = if (selected) crimsonSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(16.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(300) },
                        label = {
                            Text(
                                text = if (isBn) {
                                    "অতিরিক্ত নোট (ঐচ্ছিক)"
                                } else {
                                    "Optional note (e.g. actual movie inside)"
                                }
                            )
                        },
                        supportingText = { Text("${note.length}/300") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_fake_note_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Checkbox) { runReAudit = !runReAudit }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = runReAudit,
                            onCheckedChange = { runReAudit = it },
                            colors = CheckboxDefaults.colors(checkedColor = crimson)
                        )
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isBn) {
                                "রিপোর্টের পর সাথে সাথে নতুন AI ফরেনসিক রি-অডিট চালান"
                            } else {
                                "Run fresh AI forensic re-audit immediately after reporting"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cancel_report_fake_btn")
                        ) {
                            Text(if (isBn) "বাতিল" else "Cancel")
                        }
                        Button(
                            onClick = { onSubmitReport(selectedReason, note.trim(), runReAudit) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = crimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("submit_report_fake_btn")
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isBn) "ফেক রিপোর্ট সাবমিট করুন" else "Submit Fake Report",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
