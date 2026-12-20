package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PdfEntity
import com.example.data.VideoEntity
import com.example.data.VideoNoteEntity
import com.example.data.VideoRepository
import com.example.data.VideoShotEntity
import com.example.data.VideoWithStudyStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

sealed interface LibraryUiEvent {
    data class Message(val text: String) : LibraryUiEvent
    data class VideoDeleted(val video: VideoEntity) : LibraryUiEvent
    data class PdfDeleted(val pdf: PdfEntity) : LibraryUiEvent
    data class ShotDeleted(val shot: VideoShotEntity) : LibraryUiEvent
}

class VideoViewModel(
    private val repository: VideoRepository
) : ViewModel() {

    val videosWithStats: StateFlow<List<VideoWithStudyStats>> = repository.allVideosWithStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allVideos: StateFlow<List<VideoEntity>> = repository.allVideos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchedHistory: StateFlow<List<VideoEntity>> = repository.watchedHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPdfs: StateFlow<List<PdfEntity>> = repository.allPdfs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allShots: StateFlow<List<VideoShotEntity>> = repository.allShots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allNotes: StateFlow<List<VideoNoteEntity>> = repository.allNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val weakSubjects: StateFlow<Set<String>> = repository.allSubjectMeta
        .map { list -> list.filter { it.isWeakSubject }.map { it.subject }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _uiEvents = MutableSharedFlow<LibraryUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<LibraryUiEvent> = _uiEvents.asSharedFlow()

    private val subjectVideosCache = ConcurrentHashMap<String, StateFlow<List<VideoWithStudyStats>>>()
    private val subjectPdfsCache = ConcurrentHashMap<String, StateFlow<List<PdfEntity>>>()

    fun getVideosForSubject(subject: String): StateFlow<List<VideoWithStudyStats>> =
        subjectVideosCache.getOrPut(subject) {
            repository.getVideosBySubjectWithStats(subject)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        }

    fun getPdfsForSubject(subject: String): StateFlow<List<PdfEntity>> =
        subjectPdfsCache.getOrPut(subject) {
            repository.getPdfsBySubject(subject)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        }

    fun observePdfByUri(uri: String): Flow<PdfEntity?> = repository.observePdfByUri(uri)

    fun observeVideoByUri(uri: String): Flow<VideoEntity?> = repository.observeVideoByUri(uri)

    fun getShotsForVideo(videoUri: String): Flow<List<VideoShotEntity>> =
        repository.getShotsForVideo(videoUri)

    fun getNotesForVideo(videoUri: String): Flow<List<VideoNoteEntity>> =
        repository.getNotesForVideo(videoUri)

    fun importVideos(context: Context, uris: List<Uri>, subject: String) {
        if (uris.isEmpty()) return
        val appContext = context.applicationContext
        val targetSubject = subject.trim().ifBlank { "Other" }

        viewModelScope.launch {
            var addedCount = 0
            var skippedCount = 0
            val existingUris = repository.allVideos.first().map { it.uri }.toHashSet()

            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val uriStr = uri.toString()
                    if (uriStr in existingUris) {
                        skippedCount++
                    } else {
                        val title = queryDisplayName(appContext, uri)
                            .removeFileExtension()
                            .ifBlank { "Untitled Lecture" }
                        val durationMs = extractVideoDurationMs(appContext, uri)
                        repository.insertVideo(
                            VideoEntity(
                                uri = uriStr,
                                title = title,
                                subject = targetSubject,
                                duration = durationMs
                            )
                        )
                        existingUris.add(uriStr)
                        addedCount++
                    }
                }
            }

            val message = when {
                addedCount > 0 && skippedCount > 0 ->
                    "Added $addedCount lecture${if (addedCount == 1) "" else "s"} ($skippedCount already in library)"
                addedCount > 0 ->
                    "Added $addedCount lecture${if (addedCount == 1) "" else "s"} to $targetSubject"
                else -> "Selected video${if (uris.size == 1) " is" else "s are"} already in your library"
            }
            _uiEvents.tryEmit(LibraryUiEvent.Message(message))
        }
    }

    fun importPdfs(context: Context, uris: List<Uri>, subject: String) {
        if (uris.isEmpty()) return
        val appContext = context.applicationContext
        val targetSubject = subject.trim().ifBlank { "Other" }

        viewModelScope.launch {
            var addedCount = 0
            var skippedCount = 0
            val existingUris = repository.allPdfs.first().map { it.uri }.toHashSet()

            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val uriStr = uri.toString()
                    if (uriStr in existingUris) {
                        skippedCount++
                    } else {
                        val title = queryDisplayName(appContext, uri)
                            .removeFileExtension()
                            .ifBlank { "Untitled Notes" }
                        repository.insertPdf(
                            PdfEntity(
                                uri = uriStr,
                                title = title,
                                subject = targetSubject
                            )
                        )
                        existingUris.add(uriStr)
                        addedCount++
                    }
                }
            }

            val message = when {
                addedCount > 0 && skippedCount > 0 ->
                    "Added $addedCount PDF${if (addedCount == 1) "" else "s"} ($skippedCount already in library)"
                addedCount > 0 ->
                    "Added $addedCount PDF${if (addedCount == 1) "" else "s"} to $targetSubject"
                else -> "Selected PDF${if (uris.size == 1) " is" else "s are"} already in your library"
            }
            _uiEvents.tryEmit(LibraryUiEvent.Message(message))
        }
    }

    fun updateVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.updateVideo(video)
        }
    }

    fun updatePdf(pdf: PdfEntity) {
        viewModelScope.launch {
            repository.updatePdf(pdf)
        }
    }

    fun updatePdfReadingProgress(pdfUri: String, pageIndex: Int, offsetFraction: Float = 0f) {
        viewModelScope.launch {
            repository.updatePdfReadingProgress(pdfUri, pageIndex, offsetFraction)
        }
    }

    fun observeAnnotatedPdfPages(pdfUri: String): Flow<List<Int>> =
        repository.observeAnnotatedPdfPages(pdfUri)

    fun togglePinVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.setVideoPinned(video.id, !video.isPinned)
        }
    }

    fun toggleCompleteVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.setVideoCompleted(video.id, !video.isCompleted)
        }
    }

    fun togglePinPdf(pdf: PdfEntity) {
        viewModelScope.launch {
            repository.setPdfPinned(pdf.id, !pdf.isPinned)
        }
    }

    fun toggleWeakSubject(subject: String) {
        viewModelScope.launch {
            val currentlyWeak = subject in weakSubjects.value
            repository.setWeakSubject(subject, !currentlyWeak)
        }
    }

    fun requestDeleteVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.deleteVideoOnly(video.id)
            _uiEvents.tryEmit(LibraryUiEvent.VideoDeleted(video))
        }
    }

    fun restoreVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.insertVideo(video)
        }
    }

    fun finalizeDeleteVideo(video: VideoEntity) {
        viewModelScope.launch {
            repository.cascadeDeleteVideo(video)
        }
    }

    fun requestDeletePdf(pdf: PdfEntity) {
        viewModelScope.launch {
            repository.deletePdfOnly(pdf.id)
            _uiEvents.tryEmit(LibraryUiEvent.PdfDeleted(pdf))
        }
    }

    fun restorePdf(pdf: PdfEntity) {
        viewModelScope.launch {
            repository.insertPdf(pdf)
        }
    }

    fun finalizeDeletePdf(pdf: PdfEntity) {
        viewModelScope.launch {
            repository.cascadeDeletePdf(pdf)
        }
    }

    fun updateShotStrokes(shotId: Long, strokesJson: String) {
        viewModelScope.launch {
            repository.updateShotStrokes(shotId, strokesJson)
        }
    }

    fun requestDeleteShot(shot: VideoShotEntity) {
        viewModelScope.launch {
            repository.deleteVideoShot(shot.id, deleteFile = false)
            _uiEvents.tryEmit(LibraryUiEvent.ShotDeleted(shot))
        }
    }

    fun restoreShot(shot: VideoShotEntity) {
        viewModelScope.launch {
            repository.insertVideoShot(shot)
        }
    }

    fun finalizeDeleteShot(shot: VideoShotEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { java.io.File(shot.imagePath).delete() }
        }
    }

    fun deleteShotsForVideo(videoUri: String) {
        viewModelScope.launch {
            repository.deleteShotsForVideo(videoUri)
            _uiEvents.tryEmit(LibraryUiEvent.Message("Deleted shot collection"))
        }
    }

    fun deleteNote(noteId: Int) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
            _uiEvents.tryEmit(LibraryUiEvent.Message("Watch history cleared"))
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx).orEmpty()
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }

    private fun extractVideoDurationMs(context: Context, uri: Uri): Long {
        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever?.release() }
        }
    }

    private fun String.removeFileExtension(): String {
        val lastDot = lastIndexOf('.')
        return if (lastDot > 0) substring(0, lastDot) else this
    }
}
