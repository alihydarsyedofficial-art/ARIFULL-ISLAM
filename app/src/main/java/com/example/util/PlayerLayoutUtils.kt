package com.example.util

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure layout and viewport sizing helpers for expanded/mini video stages across
 * phones, foldables, tablets, and Shorts (9:16) vs Cinema (16:9) streams.
 */
object PlayerLayoutUtils {

    data class ExpandedPlayerBounds(
        val maxWidthDp: Float,
        val maxTotalHeightDp: Float,
        val maxVideoHeightDp: Float,
        val startRailOffsetDp: Float
    )

    data class ViewportTransform(
        val scaleX: Float,
        val scaleY: Float,
        val contentWidth: Float,
        val contentHeight: Float
    )

    fun computeExpandedBounds(
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        isWideScreen: Boolean
    ): ExpandedPlayerBounds {
        val safeW = viewportWidthDp.coerceAtLeast(300f)
        val safeH = viewportHeightDp.coerceAtLeast(360f)
        val railOffset = if (isWideScreen) 80f else 0f
        val availableContentWidth = (safeW - railOffset).coerceAtLeast(300f)

        val playerWidth = if (isWideScreen) {
            (availableContentWidth * 0.70f).coerceIn(480f, 760f)
        } else {
            availableContentWidth
        }

        // Reserve lower viewport for the feed while leaving full room for 16:9 video + controls
        val maxTotalHeight = if (isWideScreen) {
            (safeH * 0.68f).coerceIn(320f, 560f)
        } else {
            (safeH * 0.62f).coerceIn(300f, 520f)
        }

        // Video stage never consumes so much vertical space that controls clip below maxTotalHeight
        val reservedControlsDp = if (safeH < 640f) 118f else 136f
        val idealVideo16x9 = playerWidth * (9f / 16f)
        val maxVideoHeight = min(
            idealVideo16x9.coerceIn(176f, if (isWideScreen) 400f else 300f),
            (maxTotalHeight - reservedControlsDp).coerceAtLeast(168f)
        )

        return ExpandedPlayerBounds(
            maxWidthDp = playerWidth,
            maxTotalHeightDp = maxTotalHeight,
            maxVideoHeightDp = maxVideoHeight,
            startRailOffsetDp = railOffset
        )
    }

    /**
     * Resolves an effective display aspect ratio bounded cleanly inside the stage.
     * Vertical Shorts (e.g. 9:16) retain their portrait framing inside a pillarboxed stage
     * instead of stretching horizontally or overflowing vertically.
     */
    fun resolveDisplayAspectRatio(
        reportedWidth: Int,
        reportedHeight: Int,
        isShortHint: Boolean
    ): Float {
        if (reportedWidth > 0 && reportedHeight > 0) {
            val raw = reportedWidth.toFloat() / reportedHeight.toFloat()
            return raw.coerceIn(0.45f, 2.40f)
        }
        return if (isShortHint) (9f / 16f) else (16f / 9f)
    }

    /**
     * Computes scale & fitted box dimensions for TextureView / WebView viewports.
     * In Fit mode, full frame is visible (letterbox/pillarbox). In FillCrop mode,
     * the frame scales uniformly until both container axes are covered.
     */
    fun computeTextureViewportScale(
        containerWidth: Float,
        containerHeight: Float,
        videoWidth: Int,
        videoHeight: Int,
        fillCrop: Boolean
    ): ViewportTransform {
        if (containerWidth <= 0f || containerHeight <= 0f) {
            return ViewportTransform(1f, 1f, 0f, 0f)
        }
        if (videoWidth <= 0 || videoHeight <= 0) {
            return ViewportTransform(1f, 1f, containerWidth, containerHeight)
        }

        val containerRatio = containerWidth / containerHeight
        val videoRatio = (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.35f, 3.0f)

        val (fitW, fitH) = if (videoRatio > containerRatio) {
            containerWidth to (containerWidth / videoRatio)
        } else {
            (containerHeight * videoRatio) to containerHeight
        }

        if (!fillCrop || abs(videoRatio - containerRatio) < 0.01f) {
            return ViewportTransform(
                scaleX = (fitW / containerWidth).coerceAtLeast(0.1f),
                scaleY = (fitH / containerHeight).coerceAtLeast(0.1f),
                contentWidth = fitW,
                contentHeight = fitH
            )
        }

        val coverScale = max(containerWidth / fitW, containerHeight / fitH)
        val coveredW = fitW * coverScale
        val coveredH = fitH * coverScale
        return ViewportTransform(
            scaleX = coveredW / containerWidth,
            scaleY = coveredH / containerHeight,
            contentWidth = coveredW,
            contentHeight = coveredH
        )
    }
}
