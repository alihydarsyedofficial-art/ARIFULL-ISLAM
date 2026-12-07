package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylistsWithItems(): Flow<List<PlaylistWithItems>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistItem(item: PlaylistItemEntity): Long

    @Query("SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun countMediaInPlaylist(playlistId: Long, mediaId: String): Int

    @Query("DELETE FROM playlist_items WHERE itemId = :itemId")
    suspend fun deletePlaylistItem(itemId: Long)

    @Query("UPDATE playlist_items SET addedAt = :addedAt WHERE itemId = :itemId")
    suspend fun updateItemAddedAt(itemId: Long, addedAt: Long)

    @Transaction
    suspend fun swapItemOrder(firstId: Long, firstAddedAt: Long, secondId: Long, secondAddedAt: Long) {
        val safeSecond = if (firstAddedAt == secondAddedAt) secondAddedAt + 1L else secondAddedAt
        updateItemAddedAt(firstId, safeSecond)
        updateItemAddedAt(secondId, firstAddedAt)
    }
}
