package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoNoteDao {
    @Query("SELECT * FROM video_notes WHERE videoUri = :videoUri ORDER BY timestamp ASC")
    fun getNotesForVideo(videoUri: String): Flow<List<VideoNoteEntity>>

    @Query("SELECT * FROM video_notes ORDER BY id DESC")
    fun getAllNotes(): Flow<List<VideoNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: VideoNoteEntity)

    @Query("UPDATE video_notes SET videoUri = :newUri WHERE videoUri = :oldUri")
    suspend fun updateVideoUri(oldUri: String, newUri: String)

    @Query("DELETE FROM video_notes WHERE id = :noteId")
    suspend fun deleteNote(noteId: Int)

    @Query("DELETE FROM video_notes WHERE videoUri = :videoUri")
    suspend fun deleteNotesForVideo(videoUri: String)
}
