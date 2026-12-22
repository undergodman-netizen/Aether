package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "video_notes",
    indices = [
        Index(value = ["videoUri"], name = "index_video_notes_videoUri")
    ]
)
data class VideoNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoUri: String,
    val timestamp: Long,
    val noteText: String,
    val source: String = SOURCE_USER
) {
    val isAiGenerated: Boolean
        get() = source == SOURCE_AI

    companion object {
        const val SOURCE_USER = "USER"
        const val SOURCE_AI = "AI"
    }
}
