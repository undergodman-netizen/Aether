package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "video_shots",
    indices = [
        Index(value = ["videoUri"], name = "index_video_shots_videoUri")
    ]
)
data class VideoShotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val videoUri: String,
    val timestamp: Long,
    val imagePath: String,
    val strokesJson: String = "[]"
)
