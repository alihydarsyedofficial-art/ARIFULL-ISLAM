package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.MediaItem
import com.example.model.MediaSource

@Entity(tableName = "offline_media")
data class OfflineMediaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val channel: String,
    val mimeType: String,
    val sizeBytes: Long,
    val filePath: String,
    val thumbnailUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toMediaItem(): MediaItem = MediaItem(
        id = id,
        title = title,
        channel = channel,
        thumbnailUrl = thumbnailUrl,
        durationText = if (mimeType.startsWith("audio/")) "Offline MP3" else "Offline MP4",
        source = MediaSource.OFFLINE_LOCAL,
        localFilePath = filePath,
        mimeType = mimeType
    )
}
