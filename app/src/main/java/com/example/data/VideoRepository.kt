package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class VideoRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val videoDao: VideoDao,
    private val pdfDao: PdfDao,
    private val videoShotDao: VideoShotDao,
    private val videoNoteDao: VideoNoteDao,
    private val pdfAnnotationDao: PdfAnnotationDao,
    private val subjectMetaDao: SubjectMetaDao,
    private val aiChatMessageDao: AiChatMessageDao
) {
    val allVideosWithStats: Flow<List<VideoWithStudyStats>> = videoDao.getAllVideosWithStats()
    val allVideos: Flow<List<VideoEntity>> = videoDao.getAllVideos()
    val watchedHistory: Flow<List<VideoEntity>> = videoDao.getWatchedHistory()
    val allPdfs: Flow<List<PdfEntity>> = pdfDao.getAllPdfs()
    val allShots: Flow<List<VideoShotEntity>> = videoShotDao.getAllShots()
    val allNotes: Flow<List<VideoNoteEntity>> = videoNoteDao.getAllNotes()
    val allSubjectMeta: Flow<List<SubjectMetaEntity>> = subjectMetaDao.getAllSubjectMeta()

    fun getVideosBySubjectWithStats(subject: String): Flow<List<VideoWithStudyStats>> =
        videoDao.getVideosBySubjectWithStats(subject)

    fun getPdfsBySubject(subject: String): Flow<List<PdfEntity>> =
        pdfDao.getPdfsBySubject(subject)

    fun observeVideoByUri(uri: String): Flow<VideoEntity?> = videoDao.observeVideoByUri(uri)

    suspend fun getVideoByUri(uri: String): VideoEntity? = videoDao.getVideoByUri(uri)

    fun observePdfByUri(uri: String): Flow<PdfEntity?> = pdfDao.observePdfByUri(uri)

    suspend fun getPdfByUri(uri: String): PdfEntity? = pdfDao.getPdfByUri(uri)

    suspend fun insertVideo(video: VideoEntity): Long = videoDao.insertVideo(video)

    suspend fun updateVideo(video: VideoEntity) = videoDao.updateVideo(video)

    suspend fun relinkVideoUri(video: VideoEntity, newUri: String): Result<VideoEntity> =
        runCatching {
            val cleanedUri = newUri.trim()
            require(cleanedUri.isNotEmpty()) { "Invalid video URI." }
            if (cleanedUri == video.uri) return@runCatching video

            database.withTransaction {
                val existing = videoDao.getVideoByUri(cleanedUri)
                if (existing != null && existing.id != video.id) {
                    throw IllegalStateException(
                        "That video file is already in your library as \"${existing.title}\"."
                    )
                }

                val updated = video.copy(uri = cleanedUri)
                videoDao.updateVideo(updated)
                videoShotDao.updateVideoUri(video.uri, cleanedUri)
                videoNoteDao.updateVideoUri(video.uri, cleanedUri)
                aiChatMessageDao.updateVideoUri(video.uri, cleanedUri)
                updated
            }
        }

    suspend fun savePlaybackProgress(
        videoUri: String,
        positionMs: Long,
        durationMs: Long
    ) {
        val safePos = positionMs.coerceAtLeast(0L)
        val markCompleted = if (
            durationMs > 0L && safePos >= (durationMs * VIDEO_COMPLETION_THRESHOLD).toLong()
        ) 1 else 0
        videoDao.updatePlaybackProgress(
            uri = videoUri,
            positionMs = safePos,
            durationMs = durationMs.coerceAtLeast(0L),
            watchedAt = System.currentTimeMillis(),
            markCompleted = markCompleted
        )
    }

    suspend fun updateLinkedPdf(videoUri: String, pdfUri: String?) =
        videoDao.updateLinkedPdf(videoUri, pdfUri)

    suspend fun setVideoPinned(id: Int, pinned: Boolean) = videoDao.setPinned(id, pinned)

    suspend fun setVideoCompleted(id: Int, completed: Boolean) = videoDao.setCompleted(id, completed)

    suspend fun clearWatchHistory() = videoDao.clearWatchHistory()

    suspend fun insertPdf(pdf: PdfEntity): Long = pdfDao.insertPdf(pdf)

    suspend fun updatePdf(pdf: PdfEntity) = pdfDao.updatePdf(pdf)

    suspend fun updatePdfReadingProgress(
        pdfUri: String,
        pageIndex: Int,
        offsetFraction: Float = 0f
    ) = pdfDao.updateReadingProgress(
        uri = pdfUri,
        pageIndex = pageIndex.coerceAtLeast(0),
        offsetFraction = offsetFraction.coerceIn(0f, 1f),
        openedAt = System.currentTimeMillis()
    )

    fun observeAnnotatedPdfPages(pdfUri: String): Flow<List<Int>> =
        pdfAnnotationDao.observeAnnotatedPages(pdfUri)

    suspend fun setPdfPinned(id: Int, pinned: Boolean) = pdfDao.setPinned(id, pinned)

    suspend fun setWeakSubject(subject: String, isWeak: Boolean) =
        subjectMetaDao.upsert(SubjectMetaEntity(subject = subject, isWeakSubject = isWeak))

    // Notes
    fun getNotesForVideo(videoUri: String): Flow<List<VideoNoteEntity>> =
        videoNoteDao.getNotesForVideo(videoUri)

    suspend fun insertNote(note: VideoNoteEntity) = videoNoteDao.insertNote(note)

    suspend fun deleteNote(id: Int) = videoNoteDao.deleteNote(id)

    // Shots (durable storage in filesDir/video_shots)
    fun getShotsForVideo(videoUri: String): Flow<List<VideoShotEntity>> =
        videoShotDao.getShotsForVideo(videoUri)

    suspend fun insertVideoShot(shot: VideoShotEntity): Long = videoShotDao.insert(shot)

    suspend fun updateShotStrokes(shotId: Long, strokesJson: String) =
        videoShotDao.updateStrokes(shotId, strokesJson)

    suspend fun deleteVideoShot(shotId: Long, deleteFile: Boolean = true) {
        val shot = videoShotDao.getShotById(shotId)
        videoShotDao.deleteShot(shotId)
        if (deleteFile && shot != null) {
            withContext(Dispatchers.IO) {
                runCatching { File(shot.imagePath).delete() }
            }
        }
    }

    suspend fun deleteShotsForVideo(videoUri: String) {
        val shots = database.withTransaction {
            val list = videoShotDao.getShotsForVideoSync(videoUri)
            videoShotDao.deleteShotsForVideo(videoUri)
            list
        }
        withContext(Dispatchers.IO) {
            shots.forEach { runCatching { File(it.imagePath).delete() } }
        }
    }

    suspend fun cascadeDeleteVideo(video: VideoEntity) {
        val (shots, messages) = database.withTransaction {
            val s = videoShotDao.getShotsForVideoSync(video.uri)
            val m = aiChatMessageDao.getMessagesForVideoSync(video.uri)
            videoDao.deleteVideoById(video.id)
            videoShotDao.deleteShotsForVideo(video.uri)
            videoNoteDao.deleteNotesForVideo(video.uri)
            aiChatMessageDao.clearMessagesForVideo(video.uri)
            s to m
        }
        withContext(Dispatchers.IO) {
            shots.forEach { runCatching { File(it.imagePath).delete() } }
            messages.mapNotNull { it.attachedImagePath }.forEach { runCatching { File(it).delete() } }
        }
    }

    suspend fun cascadeDeletePdf(pdf: PdfEntity) {
        database.withTransaction {
            pdfDao.deletePdfById(pdf.id)
            pdfAnnotationDao.deleteAnnotationsForPdf(pdf.uri)
        }
    }

    // AI Chat Messages
    fun getAiMessagesForVideo(videoUri: String): Flow<List<AiChatMessageEntity>> =
        aiChatMessageDao.getMessagesForVideo(videoUri)

    suspend fun getAiMessagesSync(videoUri: String): List<AiChatMessageEntity> =
        aiChatMessageDao.getMessagesForVideoSync(videoUri)

    suspend fun insertAiMessage(message: AiChatMessageEntity): Long =
        aiChatMessageDao.insertMessage(message)

    suspend fun updateAiMessageContent(id: Long, content: String) =
        aiChatMessageDao.updateContent(id, content)

    suspend fun deleteAiMessage(id: Long) =
        aiChatMessageDao.deleteMessageById(id)

    suspend fun clearAiMessages(videoUri: String) {
        val existing = database.withTransaction {
            val list = aiChatMessageDao.getMessagesForVideoSync(videoUri)
            aiChatMessageDao.clearMessagesForVideo(videoUri)
            list
        }
        withContext(Dispatchers.IO) {
            existing.mapNotNull { it.attachedImagePath }.forEach { runCatching { File(it).delete() } }
        }
    }

    /**
     * Captures a high-resolution frame and stores it permanently in internal filesDir/video_shots.
     */
    suspend fun captureVideoShot(videoUri: String, positionMs: Long): VideoShotEntity? =
        withContext(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                if (videoUri.startsWith("content://") || videoUri.startsWith("file://")) {
                    retriever.setDataSource(context, Uri.parse(videoUri))
                } else {
                    retriever.setDataSource(videoUri, HashMap())
                }
                val bitmap = retriever.getFrameAtTime(
                    positionMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: return@withContext null

                val dir = File(context.filesDir, "video_shots").apply { if (!exists()) mkdirs() }
                val file = File(dir, "shot_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                bitmap.recycle()

                val entity = VideoShotEntity(
                    videoUri = videoUri,
                    timestamp = positionMs.coerceAtLeast(0L),
                    imagePath = file.absolutePath
                )
                val insertedId = videoShotDao.insert(entity)
                entity.copy(id = insertedId)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to capture video shot for $videoUri at $positionMs ms", e)
                null
            } finally {
                runCatching { retriever?.release() }
            }
        }

    /**
     * Captures a compact JPEG frame (<= 1024px) for Gemini Vision Q&A and saves a local preview copy.
     */
    suspend fun captureFrameForAi(videoUri: String, positionMs: Long): Pair<String, ByteArray>? =
        withContext(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                if (videoUri.startsWith("content://") || videoUri.startsWith("file://")) {
                    retriever.setDataSource(context, Uri.parse(videoUri))
                } else {
                    retriever.setDataSource(videoUri, HashMap())
                }
                val raw = retriever.getFrameAtTime(
                    positionMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: return@withContext null
                val result = saveBitmapForAi(raw)
                raw.recycle()
                result
            } catch (e: Exception) {
                Log.e(TAG, "Failed to capture AI frame for $videoUri at $positionMs ms", e)
                null
            } finally {
                runCatching { retriever?.release() }
            }
        }

    suspend fun saveBitmapForAi(source: Bitmap): Pair<String, ByteArray> =
        withContext(Dispatchers.IO) {
            val maxDim = 1024
            val scaled = if (source.width > maxDim || source.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * ratio).toInt().coerceAtLeast(1),
                    (source.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                source
            }

            val bytes = ByteArrayOutputStream().use { baos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                baos.toByteArray()
            }
            if (scaled !== source) scaled.recycle()

            val dir = File(context.filesDir, "ai_frames").apply { if (!exists()) mkdirs() }
            val file = File(dir, "frame_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { it.write(bytes) }
            file.absolutePath to bytes
        }

    companion object {
        private const val TAG = "VideoRepository"
    }
}
