package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val uri: String,
    val title: String,
    val subject: String = "Other",
    val timestampAdded: Long = System.currentTimeMillis(),
    val duration: Long = 0L,
    val lastPlayedPosition: Long = 0L,
    val lastWatchedAt: Long = 0L,
    val isPinned: Boolean = false,
    val isCompleted: Boolean = false,
    val linkedPdfUri: String? = null
)

data class VideoWithStudyStats(
    @Embedded val video: VideoEntity,
    val shotsCount: Int = 0,
    val notesCount: Int = 0
) {
    val progressFraction: Float
        get() = if (video.duration > 0L) {
            (video.lastPlayedPosition.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isInProgress: Boolean
        get() = !video.isCompleted &&
            video.lastPlayedPosition > 5_000L &&
            (video.duration == 0L || progressFraction in 0.02f..0.92f)

    val isFinished: Boolean
        get() = video.isCompleted || (video.duration > 0L && progressFraction > 0.92f)

    val remainingMs: Long
        get() = if (video.duration > 0L) {
            (video.duration - video.lastPlayedPosition).coerceAtLeast(0L)
        } else 0L
}
