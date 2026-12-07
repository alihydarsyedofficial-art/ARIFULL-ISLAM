package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.model.MediaItem
import com.example.model.MediaSource

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val itemId: Long = 0L,
    val playlistId: Long,
    val mediaId: String,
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
    val addedAt: Long = System.currentTimeMillis()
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
        fun fromMediaItem(playlistId: Long, item: MediaItem): PlaylistItemEntity = PlaylistItemEntity(
            playlistId = playlistId,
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
            mimeType = item.mimeType
        )
    }
}

data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val items: List<PlaylistItemEntity>
) {
    val orderedItems: List<PlaylistItemEntity>
        get() = items.sortedBy { it.addedAt }
}
