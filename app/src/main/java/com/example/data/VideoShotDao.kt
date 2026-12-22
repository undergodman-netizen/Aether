package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoShotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(shot: VideoShotEntity): Long

    @Query("SELECT * FROM video_shots WHERE videoUri = :videoUri ORDER BY timestamp ASC")
    fun getShotsForVideo(videoUri: String): Flow<List<VideoShotEntity>>

    @Query("SELECT * FROM video_shots WHERE videoUri = :videoUri ORDER BY timestamp ASC")
    suspend fun getShotsForVideoSync(videoUri: String): List<VideoShotEntity>

    @Query("SELECT * FROM video_shots WHERE id = :id LIMIT 1")
    suspend fun getShotById(id: Long): VideoShotEntity?

    @Query("SELECT * FROM video_shots ORDER BY id DESC")
    fun getAllShots(): Flow<List<VideoShotEntity>>

    @Query("UPDATE video_shots SET strokesJson = :strokesJson WHERE id = :id")
    suspend fun updateStrokes(id: Long, strokesJson: String)

    @Query("UPDATE video_shots SET videoUri = :newUri WHERE videoUri = :oldUri")
    suspend fun updateVideoUri(oldUri: String, newUri: String)

    @Query("DELETE FROM video_shots WHERE id = :id")
    suspend fun deleteShot(id: Long)

    @Query("DELETE FROM video_shots WHERE videoUri = :videoUri")
    suspend fun deleteShotsForVideo(videoUri: String)
}
