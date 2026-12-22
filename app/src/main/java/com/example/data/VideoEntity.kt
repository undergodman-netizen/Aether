package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val VIDEO_COMPLETION_THRESHOLD = 0.92f
const val VIDEO_COMPLETION_PERCENT = 92

@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["uri"], unique = true, name = "index_videos_uri"),
        Index(value = ["subject"], name = "index_videos_subject"),
        Index(value = ["lastWatchedAt"], name = "index_videos_lastWatchedAt")
    ]
)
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
            (video.duration == 0L || (progressFraction >= 0.02f && progressFraction < VIDEO_COMPLETION_THRESHOLD))

    val isFinished: Boolean
        get() = video.isCompleted || (video.duration > 0L && progressFraction >= VIDEO_COMPLETION_THRESHOLD)

    val remainingMs: Long
        get() = if (video.duration > 0L) {
            (video.duration - video.lastPlayedPosition).coerceAtLeast(0L)
        } else 0L
}
