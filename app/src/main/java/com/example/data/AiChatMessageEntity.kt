package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_chat_messages",
    indices = [
        Index(value = ["videoUri"], name = "index_ai_chat_messages_videoUri")
    ]
)
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoUri: String,
    val timestampMs: Long = 0L,
    val role: String, // "user" or "model"
    val content: String,
    val attachedImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isUser: Boolean get() = role == ROLE_USER

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
    }
}
