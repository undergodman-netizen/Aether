package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query(
        """
        SELECT v.*,
               (SELECT COUNT(*) FROM video_shots s WHERE s.videoUri = v.uri) AS shotsCount,
               (SELECT COUNT(*) FROM video_notes n WHERE n.videoUri = v.uri) AS notesCount
        FROM videos v
        ORDER BY v.timestampAdded DESC
        """
    )
    fun getAllVideosWithStats(): Flow<List<VideoWithStudyStats>>

    @Query(
        """
        SELECT v.*,
               (SELECT COUNT(*) FROM video_shots s WHERE s.videoUri = v.uri) AS shotsCount,
               (SELECT COUNT(*) FROM video_notes n WHERE n.videoUri = v.uri) AS notesCount
        FROM videos v
        WHERE v.subject = :subject
        ORDER BY v.timestampAdded DESC
        """
    )
    fun getVideosBySubjectWithStats(subject: String): Flow<List<VideoWithStudyStats>>

    @Query("SELECT * FROM videos ORDER BY timestampAdded DESC")
    fun getAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE uri = :uri LIMIT 1")
    suspend fun getVideoByUri(uri: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE uri = :uri LIMIT 1")
    fun observeVideoByUri(uri: String): Flow<VideoEntity?>

    @Query(
        """
        SELECT * FROM videos
        WHERE lastWatchedAt > 0
        ORDER BY lastWatchedAt DESC
        """
    )
    fun getWatchedHistory(): Flow<List<VideoEntity>>

    @Query(
        """
        SELECT * FROM videos
        WHERE isCompleted = 0
          AND lastPlayedPosition > 5000
          AND (duration = 0 OR (lastPlayedPosition * 100.0 / duration) < $VIDEO_COMPLETION_PERCENT.0)
        ORDER BY lastWatchedAt DESC, timestampAdded DESC
        LIMIT 1
        """
    )
    suspend fun getMostRecentUnfinishedVideo(): VideoEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideo(video: VideoEntity): Long

    @Update
    suspend fun updateVideo(video: VideoEntity)

    @Query(
        """
        UPDATE videos
        SET lastPlayedPosition = :positionMs,
            duration = CASE WHEN :durationMs > 0 THEN :durationMs ELSE duration END,
            lastWatchedAt = :watchedAt,
            isCompleted = CASE WHEN :markCompleted = 1 THEN 1 ELSE isCompleted END
        WHERE uri = :uri
        """
    )
    suspend fun updatePlaybackProgress(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        watchedAt: Long,
        markCompleted: Int
    )

    @Query("UPDATE videos SET linkedPdfUri = :pdfUri WHERE uri = :uri")
    suspend fun updateLinkedPdf(uri: String, pdfUri: String?)

    @Query("UPDATE videos SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Int, pinned: Boolean)

    @Query("UPDATE videos SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Int, completed: Boolean)

    @Query("UPDATE videos SET lastWatchedAt = 0")
    suspend fun clearWatchHistory()

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteVideoById(id: Int)
}
