package com.example.data

import com.example.model.MediaItem
import kotlinx.coroutines.flow.Flow

class PlaylistRepository(private val dao: PlaylistDao) {
    val playlistsWithItemsFlow: Flow<List<PlaylistWithItems>> = dao.observePlaylistsWithItems()

    suspend fun createPlaylist(name: String): Long {
        return dao.insertPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        dao.renamePlaylist(playlistId, newName.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addMediaToPlaylist(playlistId: Long, item: MediaItem): Boolean {
        val exists = dao.countMediaInPlaylist(playlistId, item.id) > 0
        if (exists) return false
        dao.insertPlaylistItem(PlaylistItemEntity.fromMediaItem(playlistId, item))
        return true
    }

    suspend fun removePlaylistItem(itemId: Long) {
        dao.deletePlaylistItem(itemId)
    }

    suspend fun swapItemsOrder(first: PlaylistItemEntity, second: PlaylistItemEntity) {
        dao.swapItemOrder(first.itemId, first.addedAt, second.itemId, second.addedAt)
    }
}
