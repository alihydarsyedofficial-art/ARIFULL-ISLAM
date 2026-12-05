package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineMediaDao {
    @Query("SELECT * FROM offline_media ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<OfflineMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineMediaEntity)

    @Query("DELETE FROM offline_media WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM offline_media WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}
