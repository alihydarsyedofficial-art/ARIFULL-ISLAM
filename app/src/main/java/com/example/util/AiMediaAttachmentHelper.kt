package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

enum class AiAttachmentType {
    PHOTO,
    VIDEO
}

data class AiMediaAttachment(
    val id: String = UUID.randomUUID().toString(),
    val type: AiAttachmentType,
    val displayName: String,
    val mimeType: String,
    val previewBitmap: Bitmap,
    val frames: List<Bitmap>,
    val durationSec: Int = 0,
    val width: Int = 0,
    val height: Int = 0
) {
    val summaryLabel: String
        get() = when (type) {
            AiAttachmentType.PHOTO -> "Photo • $displayName"
            AiAttachmentType.VIDEO -> {
                val mins = durationSec / 60
                val secs = durationSec % 60
                val durStr = if (durationSec > 0) " • %02d:%02d".format(mins, secs) else ""
                "Video • $displayName$durStr (${frames.size} frames)"
            }
        }
}

/**
 * Zero-permission photo and video attachment loader using Android Photo Picker URIs
 * (ActivityResultContracts.PickVisualMedia). Extracts scaled bitmaps or video keyframes
 * safely for Firebase AI Logic multimodal analysis.
 */
object AiMediaAttachmentHelper {

    private const val MAX_PHOTO_DIMENSION = 1024
    private const val MAX_VIDEO_FRAME_DIMENSION = 768
    private const val MAX_VIDEO_KEYFRAMES = 4

    suspend fun loadPhotoAttachment(context: Context, uri: Uri): Result<AiMediaAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "image/jpeg"
                val name = queryDisplayName(context, uri) ?: "photo.jpg"

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: throw IllegalStateException("Could not read selected photo.")

                val srcW = bounds.outWidth.coerceAtLeast(1)
                val srcH = bounds.outHeight.coerceAtLeast(1)
                var sampleSize = 1
                while (max(srcW / sampleSize, srcH / sampleSize) > MAX_PHOTO_DIMENSION * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: throw IllegalStateException("Could not decode selected photo.")

                val scaled = scaleDownIfNeeded(rawBitmap, MAX_PHOTO_DIMENSION)
                if (scaled !== rawBitmap) rawBitmap.recycle()

                AiMediaAttachment(
                    type = AiAttachmentType.PHOTO,
                    displayName = name,
                    mimeType = mimeType,
                    previewBitmap = scaled,
                    frames = listOf(scaled),
                    width = scaled.width,
                    height = scaled.height
                )
            }
        }

    suspend fun loadVideoAttachment(context: Context, uri: Uri): Result<AiMediaAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "video/mp4"
                val name = queryDisplayName(context, uri) ?: "video.mp4"

                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    val durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
                    val videoW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    val videoH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0

                    val samplePointsUs = if (durationMs > 2000L) {
                        val fractions = listOf(0.08, 0.35, 0.65, 0.90)
                        fractions.map { (durationMs * it * 1000.0).toLong() }
                    } else {
                        listOf(0L)
                    }

                    val frames = mutableListOf<Bitmap>()
                    for (timeUs in samplePointsUs.take(MAX_VIDEO_KEYFRAMES)) {
                        val frame = runCatching {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }.getOrNull() ?: continue
                        val scaled = scaleDownIfNeeded(frame, MAX_VIDEO_FRAME_DIMENSION)
                        if (scaled !== frame) frame.recycle()
                        frames.add(scaled)
                    }

                    if (frames.isEmpty()) {
                        val fallbackFrame = runCatching { retriever.getFrameAtTime(0L) }.getOrNull()
                            ?: throw IllegalStateException("Could not extract frames from selected video.")
                        val scaled = scaleDownIfNeeded(fallbackFrame, MAX_VIDEO_FRAME_DIMENSION)
                        if (scaled !== fallbackFrame) fallbackFrame.recycle()
                        frames.add(scaled)
                    }

                    AiMediaAttachment(
                        type = AiAttachmentType.VIDEO,
                        displayName = name,
                        mimeType = mimeType,
                        previewBitmap = frames.first(),
                        frames = frames,
                        durationSec = durationSec,
                        width = videoW,
                        height = videoH
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
