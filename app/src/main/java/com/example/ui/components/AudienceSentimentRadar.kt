package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MovieVerificationState
import com.example.model.MovieVerifyVerdict
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact Audience Sentiment Summary card for VideoCard displaying a triangular
 * radar chart (Positive / Neutral / Negative) derived from real YouTube viewer comments.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudienceSentimentRadarCard(
    verificationState: MovieVerificationState,
    modifier: Modifier = Modifier
) {
    val totalComments = maxOf(
        verificationState.comments.size,
        verificationState.realCommentCount + verificationState.fakeCommentCount
    )
    if (totalComments <= 0) {
        if (verificationState.verdict == MovieVerifyVerdict.UNKNOWN) return
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
            modifier = modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp)
                )
                .testTag("audience_sentiment_empty_${verificationState.videoId}")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AUDIENCE SENTIMENT SUMMARY",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "0 comments",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = verificationState.commentSummary.ifBlank {
                        "No public viewer comments yet. Sentiment radar will appear once viewers comment."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val posCount = verificationState.realCommentCount.coerceAtLeast(0)
    val negCount = verificationState.fakeCommentCount.coerceAtLeast(0)
    val positivePct = ((posCount * 100f) / totalComments.toFloat()).toInt().coerceIn(0, 100)
    val negativePct = ((negCount * 100f) / totalComments.toFloat()).toInt().coerceIn(0, 100)
    val neutralPct = (100 - positivePct - negativePct).coerceIn(0, 100)

    val isAvoid = negCount >= 2 || (negCount > posCount && verificationState.verdict == MovieVerifyVerdict.NON_VERIFIED_FAKE)
    val isPopular = !isAvoid && posCount >= 2 && posCount > negCount
    val verdictLabel = when {
        isAvoid -> "Avoid"
        isPopular -> "Popular"
        else -> "Mixed"
    }
    val strokeColor = when {
        isAvoid -> Color(0xFFF87171)
        isPopular -> Color(0xFF4ADE80)
        else -> Color(0xFF38BDF8)
    }
    val fillColor = strokeColor.copy(alpha = 0.28f)
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            )
            .testTag("audience_sentiment_summary_${verificationState.videoId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AUDIENCE SENTIMENT SUMMARY",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$verdictLabel • $totalComments comments",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    fontWeight = FontWeight.Bold,
                    color = strokeColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 66.dp)
                        .semantics {
                            contentDescription =
                                "Audience sentiment radar chart: Positive $positivePct percent, Neutral $neutralPct percent, Negative $negativePct percent"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(64.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height * 0.54f
                        val maxR = size.minDimension * 0.42f
                        // 3 axes: Top = Positive (-90°), Bottom-Right = Neutral (30°), Bottom-Left = Negative (150°)
                        val angles = listOf(-90.0, 30.0, 150.0).map { it * PI / 180.0 }

                        fun pointAt(angleRad: Double, fraction: Float): Offset {
                            val r = maxR * fraction.coerceIn(0.10f, 1.0f)
                            return Offset(
                                x = cx + (r * cos(angleRad)).toFloat(),
                                y = cy + (r * sin(angleRad)).toFloat()
                            )
                        }

                        // Concentric triangular radar rings
                        listOf(0.35f, 0.68f, 1.0f).forEach { ring ->
                            val ringPath = Path().apply {
                                angles.forEachIndexed { idx, a ->
                                    val pt = pointAt(a, ring)
                                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                                }
                                close()
                            }
                            drawPath(ringPath, color = gridColor, style = Stroke(width = 1.dp.toPx()))
                        }

                        // Axis spokes
                        angles.forEach { a ->
                            drawLine(
                                color = gridColor,
                                start = Offset(cx, cy),
                                end = pointAt(a, 1.0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // Data polygon
                        val values = listOf(
                            positivePct / 100f,
                            neutralPct / 100f,
                            negativePct / 100f
                        )
                        val dataPath = Path().apply {
                            angles.forEachIndexed { idx, a ->
                                val pt = pointAt(a, values[idx].coerceAtLeast(0.14f))
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                            close()
                        }
                        drawPath(dataPath, color = fillColor)
                        drawPath(dataPath, color = strokeColor, style = Stroke(width = 2.dp.toPx()))

                        // Axis dots
                        val dotColors = listOf(Color(0xFF4ADE80), Color(0xFF94A3B8), Color(0xFFF87171))
                        angles.forEachIndexed { idx, a ->
                            val pt = pointAt(a, values[idx].coerceAtLeast(0.14f))
                            drawCircle(color = dotColors[idx], radius = 2.5.dp.toPx(), center = pt)
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SentimentPctPill("Pos $positivePct%", Color(0xFF4ADE80))
                        SentimentPctPill("Neu $neutralPct%", Color(0xFFCBD5E1))
                        SentimentPctPill("Neg $negativePct%", Color(0xFFF87171))
                    }
                    if (verificationState.commentSummary.isNotBlank()) {
                        Text(
                            text = verificationState.commentSummary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SentimentPctPill(label: String, tint: Color) {
    Box(
        modifier = Modifier
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .border(0.8.dp, tint.copy(alpha = 0.36f), RoundedCornerShape(999.dp))
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}
