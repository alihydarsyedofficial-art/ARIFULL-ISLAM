package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.MediaItem
import com.example.model.MediaSource

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val mediaId: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String,
    val durationSec: Long,
    val durationText: String,
    val sourceName: String,
    val streamUrl: String?,
    val audioUrl: String?,
    val localFilePath: String?,
    val mimeType: String?,
    val watchedAt: Long = System.currentTimeMillis()
) {
    fun toMediaItem(): MediaItem = MediaItem(
        id = mediaId,
        title = title,
        channel = channel,
        thumbnailUrl = thumbnailUrl,
        durationSec = durationSec,
        durationText = durationText,
        source = runCatching { MediaSource.valueOf(sourceName) }.getOrDefault(MediaSource.YOUTUBE),
        streamUrl = streamUrl,
        audioUrl = audioUrl,
        localFilePath = localFilePath,
        mimeType = mimeType
    )

    companion object {
        fun fromMediaItem(item: MediaItem): WatchHistoryEntity = WatchHistoryEntity(
            mediaId = item.id,
            title = item.title,
            channel = item.channel,
            thumbnailUrl = item.thumbnailUrl,
            durationSec = item.durationSec,
            durationText = item.durationText,
            sourceName = item.source.name,
            streamUrl = item.streamUrl,
            audioUrl = item.audioUrl,
            localFilePath = item.localFilePath,
            mimeType = item.mimeType,
            watchedAt = System.currentTimeMillis()
        )
    }
}
