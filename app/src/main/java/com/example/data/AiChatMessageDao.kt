package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AiChatMessageDao {
    @Query("SELECT * FROM ai_chat_messages WHERE videoUri = :videoUri ORDER BY createdAt ASC, id ASC")
    fun getMessagesForVideo(videoUri: String): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages WHERE videoUri = :videoUri ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesForVideoSync(videoUri: String): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiChatMessageEntity): Long

    @Query("UPDATE ai_chat_messages SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)

    @Query("UPDATE ai_chat_messages SET videoUri = :newUri WHERE videoUri = :oldUri")
    suspend fun updateVideoUri(oldUri: String, newUri: String)

    @Query("DELETE FROM ai_chat_messages WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    @Query("DELETE FROM ai_chat_messages WHERE videoUri = :videoUri")
    suspend fun clearMessagesForVideo(videoUri: String)
}
