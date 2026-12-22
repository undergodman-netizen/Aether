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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    private val repository: VideoRepository,
    private val appScope: CoroutineScope
) : ViewModel() {

    private val pendingDeletedVideos = MutableStateFlow<Map<Int, VideoEntity>>(emptyMap())
    private val pendingDeletedPdfs = MutableStateFlow<Map<Int, PdfEntity>>(emptyMap())
    private val pendingDeletedShots = MutableStateFlow<Map<Long, VideoShotEntity>>(emptyMap())
    private val pendingDeleteTimers = ConcurrentHashMap<String, Job>()

    val videosWithStats: StateFlow<List<VideoWithStudyStats>> = combine(
        repository.allVideosWithStats,
        pendingDeletedVideos,
        pendingDeletedShots
    ) { list, hiddenVideos, hiddenShots ->
        val hiddenShotCounts = hiddenShots.values.groupingBy { it.videoUri }.eachCount()
        list.filterNot { it.video.id in hiddenVideos }
            .map { item ->
                val subtracted = hiddenShotCounts[item.video.uri] ?: 0
                if (subtracted > 0) {
                    item.copy(shotsCount = (item.shotsCount - subtracted).coerceAtLeast(0))
                } else {
                    item
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allVideos: StateFlow<List<VideoEntity>> = combine(
        repository.allVideos,
        pendingDeletedVideos
    ) { list, hidden ->
        list.filterNot { it.id in hidden }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchedHistory: StateFlow<List<VideoEntity>> = combine(
        repository.watchedHistory,
        pendingDeletedVideos
    ) { list, hidden ->
        list.filterNot { it.id in hidden }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPdfs: StateFlow<List<PdfEntity>> = combine(
        repository.allPdfs,
        pendingDeletedPdfs
    ) { list, hidden ->
        list.filterNot { it.id in hidden }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allShots: StateFlow<List<VideoShotEntity>> = combine(
        repository.allShots,
        pendingDeletedShots,
        pendingDeletedVideos
    ) { list, hiddenShots, hiddenVideos ->
        val hiddenUris = hiddenVideos.values.mapTo(HashSet()) { it.uri }
        list.filterNot { it.id in hiddenShots || it.videoUri in hiddenUris }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allNotes: StateFlow<List<VideoNoteEntity>> = combine(
        repository.allNotes,
        pendingDeletedVideos
    ) { list, hiddenVideos ->
        val hiddenUris = hiddenVideos.values.mapTo(HashSet()) { it.uri }
        list.filterNot { it.videoUri in hiddenUris }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val weakSubjects: StateFlow<Set<String>> = repository.allSubjectMeta
        .map { list -> list.filter { it.isWeakSubject }.map { it.subject }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _uiEvents = MutableSharedFlow<LibraryUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<LibraryUiEvent> = _uiEvents.asSharedFlow()

    private val subjectVideosCache = ConcurrentHashMap<String, StateFlow<List<VideoWithStudyStats>>>()
    private val subjectPdfsCache = ConcurrentHashMap<String, StateFlow<List<PdfEntity>>>()

    fun getVideosForSubject(subject: String): StateFlow<List<VideoWithStudyStats>> =
        subjectVideosCache.getOrPut(subject) {
            combine(
                repository.getVideosBySubjectWithStats(subject),
                pendingDeletedVideos,
                pendingDeletedShots
            ) { list, hiddenVideos, hiddenShots ->
                val hiddenShotCounts = hiddenShots.values.groupingBy { it.videoUri }.eachCount()
                list.filterNot { it.video.id in hiddenVideos }
                    .map { item ->
                        val subtracted = hiddenShotCounts[item.video.uri] ?: 0
                        if (subtracted > 0) {
                            item.copy(shotsCount = (item.shotsCount - subtracted).coerceAtLeast(0))
                        } else {
                            item
                        }
                    }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        }

    fun getPdfsForSubject(subject: String): StateFlow<List<PdfEntity>> =
        subjectPdfsCache.getOrPut(subject) {
            combine(
                repository.getPdfsBySubject(subject),
                pendingDeletedPdfs
            ) { list, hidden ->
                list.filterNot { it.id in hidden }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        }

    fun observePdfByUri(uri: String): Flow<PdfEntity?> = repository.observePdfByUri(uri)

    fun observeVideoByUri(uri: String): Flow<VideoEntity?> = repository.observeVideoByUri(uri)

    fun getShotsForVideo(videoUri: String): Flow<List<VideoShotEntity>> = combine(
        repository.getShotsForVideo(videoUri),
        pendingDeletedShots
    ) { list, hiddenShots ->
        list.filterNot { it.id in hiddenShots }
    }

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
                        val insertedId = repository.insertVideo(
                            VideoEntity(
                                uri = uriStr,
                                title = title,
                                subject = targetSubject,
                                duration = durationMs
                            )
                        )
                        existingUris.add(uriStr)
                        if (insertedId != -1L) addedCount++ else skippedCount++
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
                        val insertedId = repository.insertPdf(
                            PdfEntity(
                                uri = uriStr,
                                title = title,
                                subject = targetSubject
                            )
                        )
                        existingUris.add(uriStr)
                        if (insertedId != -1L) addedCount++ else skippedCount++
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
        val key = "vid:${video.id}"
        pendingDeletedVideos.update { it + (video.id to video) }
        pendingDeleteTimers.remove(key)?.cancel()
        pendingDeleteTimers[key] = appScope.launch {
            delay(PENDING_DELETE_TIMEOUT_MS)
            commitDeleteVideo(video.id)
        }
        _uiEvents.tryEmit(LibraryUiEvent.VideoDeleted(video))
    }

    fun restoreVideo(video: VideoEntity) {
        pendingDeleteTimers.remove("vid:${video.id}")?.cancel()
        pendingDeletedVideos.update { it - video.id }
    }

    fun commitDeleteVideo(videoId: Int) {
        pendingDeleteTimers.remove("vid:$videoId")?.cancel()
        var target: VideoEntity? = null
        pendingDeletedVideos.update { current ->
            target = current[videoId]
            current - videoId
        }
        val toDelete = target ?: return
        appScope.launch {
            withContext(NonCancellable) {
                repository.cascadeDeleteVideo(toDelete)
            }
        }
    }

    fun requestDeletePdf(pdf: PdfEntity) {
        val key = "pdf:${pdf.id}"
        pendingDeletedPdfs.update { it + (pdf.id to pdf) }
        pendingDeleteTimers.remove(key)?.cancel()
        pendingDeleteTimers[key] = appScope.launch {
            delay(PENDING_DELETE_TIMEOUT_MS)
            commitDeletePdf(pdf.id)
        }
        _uiEvents.tryEmit(LibraryUiEvent.PdfDeleted(pdf))
    }

    fun restorePdf(pdf: PdfEntity) {
        pendingDeleteTimers.remove("pdf:${pdf.id}")?.cancel()
        pendingDeletedPdfs.update { it - pdf.id }
    }

    fun commitDeletePdf(pdfId: Int) {
        pendingDeleteTimers.remove("pdf:$pdfId")?.cancel()
        var target: PdfEntity? = null
        pendingDeletedPdfs.update { current ->
            target = current[pdfId]
            current - pdfId
        }
        val toDelete = target ?: return
        appScope.launch {
            withContext(NonCancellable) {
                repository.cascadeDeletePdf(toDelete)
            }
        }
    }

    fun updateShotStrokes(shotId: Long, strokesJson: String) {
        viewModelScope.launch {
            repository.updateShotStrokes(shotId, strokesJson)
        }
    }

    fun requestDeleteShot(shot: VideoShotEntity) {
        val key = "shot:${shot.id}"
        pendingDeletedShots.update { it + (shot.id to shot) }
        pendingDeleteTimers.remove(key)?.cancel()
        pendingDeleteTimers[key] = appScope.launch {
            delay(PENDING_DELETE_TIMEOUT_MS)
            commitDeleteShot(shot.id)
        }
        _uiEvents.tryEmit(LibraryUiEvent.ShotDeleted(shot))
    }

    fun restoreShot(shot: VideoShotEntity) {
        pendingDeleteTimers.remove("shot:${shot.id}")?.cancel()
        pendingDeletedShots.update { it - shot.id }
    }

    fun commitDeleteShot(shotId: Long) {
        pendingDeleteTimers.remove("shot:$shotId")?.cancel()
        var target: VideoShotEntity? = null
        pendingDeletedShots.update { current ->
            target = current[shotId]
            current - shotId
        }
        val toDelete = target ?: return
        appScope.launch {
            withContext(NonCancellable) {
                repository.deleteVideoShot(toDelete.id, deleteFile = true)
            }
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

    override fun onCleared() {
        // Flush any un-undone deferred deletes immediately so nothing is silently lost.
        pendingDeletedVideos.value.keys.toList().forEach(::commitDeleteVideo)
        pendingDeletedPdfs.value.keys.toList().forEach(::commitDeletePdf)
        pendingDeletedShots.value.keys.toList().forEach(::commitDeleteShot)
        super.onCleared()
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

    companion object {
        private const val PENDING_DELETE_TIMEOUT_MS = 6_000L
    }
}
