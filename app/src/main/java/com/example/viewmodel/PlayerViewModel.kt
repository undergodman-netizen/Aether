package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatMessageEntity
import com.example.data.GeminiApiClient
import com.example.data.GeminiStreamEvent
import com.example.data.VideoEntity
import com.example.data.VideoNoteEntity
import com.example.data.VideoRepository
import com.example.data.VideoShotEntity
import com.example.media.PlayerManager
import com.example.model.AnnotationConfig
import com.example.util.TimeFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerUiState(
    val videoUri: String = "",
    val videoTitle: String = "",
    val videoSubject: String = "",
    val showControls: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val isLongPressBoost: Boolean = false,
    val isLocked: Boolean = false,
    val studyPdfUri: String? = null,
    val isSplitPdfOpen: Boolean = false,
    val pdfAnnotationConfig: AnnotationConfig = AnnotationConfig(),
    val showAiChat: Boolean = false,
    val showNotesSheet: Boolean = false,
    val showPdfPicker: Boolean = false,
    val isCapturingShot: Boolean = false,
    val isAiStreaming: Boolean = false,
    val aiError: String? = null,
    val isCapturingAiFrame: Boolean = false,
    val pendingAiAttachmentPath: String? = null,
    val pendingAiAttachmentBytes: ByteArray? = null,
    val pendingAiAttachmentLabel: String? = null,
    val hudBanner: String? = null,
    val hudBannerId: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
    private val repository: VideoRepository,
    val playerManager: PlayerManager,
    private val appScope: CoroutineScope
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying
    val playbackState: StateFlow<Int> = playerManager.playbackState
    val currentPosition: StateFlow<Long> = playerManager.currentPosition
    val bufferedPosition: StateFlow<Long> = playerManager.bufferedPosition
    val duration: StateFlow<Long> = playerManager.duration
    val playbackError: StateFlow<String?> = playerManager.playbackError

    private val activeVideoUri = MutableStateFlow("")

    val shots: StateFlow<List<VideoShotEntity>> = activeVideoUri
        .flatMapLatest { uri ->
            if (uri.isBlank()) flowOf(emptyList()) else repository.getShotsForVideo(uri)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val notes: StateFlow<List<VideoNoteEntity>> = activeVideoUri
        .flatMapLatest { uri ->
            if (uri.isBlank()) flowOf(emptyList()) else repository.getNotesForVideo(uri)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val aiMessages: StateFlow<List<AiChatMessageEntity>> = activeVideoUri
        .flatMapLatest { uri ->
            if (uri.isBlank()) flowOf(emptyList()) else repository.getAiMessagesForVideo(uri)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var initializedUri: String? = null
    private var videoEntity: VideoEntity? = null
    private var preBoostSpeed: Float = 1.0f
    private var pollingJob: Job? = null
    private var metadataJob: Job? = null
    private var aiStreamJob: Job? = null
    private var hudDismissJob: Job? = null

    fun initialize(videoUri: String, explicitStartPosition: Long, defaultSpeed: Float) {
        if (initializedUri == videoUri && videoUri.isNotBlank()) return
        initializedUri = videoUri
        activeVideoUri.value = videoUri

        val safeSpeed = defaultSpeed.coerceIn(0.5f, 3.0f)
        preBoostSpeed = safeSpeed
        _uiState.update {
            it.copy(
                videoUri = videoUri,
                playbackSpeed = safeSpeed,
                showControls = true
            )
        }

        metadataJob?.cancel()
        metadataJob = viewModelScope.launch {
            val initialVideo = repository.getVideoByUri(videoUri)
            videoEntity = initialVideo

            val startPos = when {
                explicitStartPosition >= 0L -> explicitStartPosition
                initialVideo != null && !initialVideo.isCompleted -> initialVideo.lastPlayedPosition
                else -> 0L
            }

            _uiState.update {
                it.copy(
                    videoTitle = initialVideo?.title ?: "Lecture",
                    videoSubject = initialVideo?.subject ?: "",
                    studyPdfUri = initialVideo?.linkedPdfUri,
                    isSplitPdfOpen = initialVideo?.linkedPdfUri != null
                )
            }

            playerManager.prepareMedia(videoUri, startPos, safeSpeed)
            startPollingLoop()

            repository.observeVideoByUri(videoUri).collect { updated ->
                if (updated != null) {
                    videoEntity = updated
                    _uiState.update {
                        it.copy(
                            videoTitle = updated.title,
                            videoSubject = updated.subject
                        )
                    }
                }
            }
        }
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                playerManager.pollPosition()
                tickCount++
                if (tickCount % 20 == 0 && playerManager.isPlaying.value) {
                    flushProgress()
                }
                delay(500L)
            }
        }
    }

    fun flushProgress() {
        val uri = activeVideoUri.value
        if (uri.isBlank()) return
        val pos = playerManager.currentPositionSnapshot()
        val dur = playerManager.durationSnapshot()
        appScope.launch {
            withContext(NonCancellable) {
                repository.savePlaybackProgress(uri, pos, dur)
            }
        }
    }

    fun toggleControls() {
        _uiState.update { it.copy(showControls = !it.showControls) }
    }

    fun setControlsVisible(visible: Boolean) {
        _uiState.update { it.copy(showControls = visible) }
    }

    fun toggleLock() {
        _uiState.update { it.copy(isLocked = !it.isLocked, showControls = true) }
    }

    fun togglePlayPause() {
        val wasPlaying = playerManager.isPlaying.value
        playerManager.togglePlayPause()
        if (wasPlaying) {
            flushProgress()
        }
    }

    fun pausePlayback() {
        playerManager.pause()
        flushProgress()
    }

    fun seekTo(positionMs: Long) {
        playerManager.seekTo(positionMs)
    }

    fun seekBy(deltaMs: Long) {
        playerManager.seekBy(deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        preBoostSpeed = clamped
        playerManager.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped, isLongPressBoost = false) }
    }

    fun startLongPressBoost() {
        if (_uiState.value.isLongPressBoost) return
        preBoostSpeed = _uiState.value.playbackSpeed
        val boosted = maxOf(2.0f, preBoostSpeed)
        playerManager.setPlaybackSpeed(boosted)
        _uiState.update { it.copy(isLongPressBoost = true) }
    }

    fun endLongPressBoost() {
        if (!_uiState.value.isLongPressBoost) return
        playerManager.setPlaybackSpeed(preBoostSpeed)
        _uiState.update { it.copy(isLongPressBoost = false) }
    }

    fun setLinkedPdf(pdfUri: String?) {
        val videoUri = activeVideoUri.value
        _uiState.update {
            it.copy(
                studyPdfUri = pdfUri,
                isSplitPdfOpen = pdfUri != null,
                showPdfPicker = false,
                pdfAnnotationConfig = if (pdfUri == null) it.pdfAnnotationConfig.copy(isEnabled = false) else it.pdfAnnotationConfig
            )
        }
        if (videoUri.isNotBlank()) {
            viewModelScope.launch {
                repository.updateLinkedPdf(videoUri, pdfUri)
            }
        }
    }

    fun setSplitPdfOpen(open: Boolean) {
        _uiState.update { state ->
            val canOpen = open && state.studyPdfUri != null
            state.copy(
                isSplitPdfOpen = canOpen,
                pdfAnnotationConfig = if (!canOpen) state.pdfAnnotationConfig.copy(isEnabled = false) else state.pdfAnnotationConfig
            )
        }
    }

    fun updatePdfAnnotationConfig(config: AnnotationConfig) {
        _uiState.update { it.copy(pdfAnnotationConfig = config) }
    }

    fun updatePdfPage(pdfUri: String, pageIndex: Int, offsetFraction: Float = 0f) {
        viewModelScope.launch {
            repository.updatePdfReadingProgress(pdfUri, pageIndex, offsetFraction)
        }
    }

    fun setShowPdfPicker(show: Boolean) {
        _uiState.update { it.copy(showPdfPicker = show) }
    }

    fun setShowNotesSheet(show: Boolean, autoPause: Boolean = false) {
        if (show && autoPause && playerManager.isPlaying.value) {
            playerManager.pause()
        }
        _uiState.update { it.copy(showNotesSheet = show) }
    }

    fun setShowAiChat(show: Boolean, autoPause: Boolean = false) {
        if (show && autoPause && playerManager.isPlaying.value) {
            playerManager.pause()
        }
        _uiState.update { it.copy(showAiChat = show) }
    }

    fun captureShot() {
        val uri = activeVideoUri.value
        if (uri.isBlank() || _uiState.value.isCapturingShot) return
        val timestamp = playerManager.currentPositionSnapshot()

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingShot = true) }
            val captured = repository.captureVideoShot(uri, timestamp)
            _uiState.update { it.copy(isCapturingShot = false) }
            if (captured != null) {
                showHudBanner("Shot saved at ${formatTimestamp(timestamp)}")
            } else {
                showHudBanner("Could not capture frame")
            }
        }
    }

    fun addUserNote(noteText: String) {
        val cleaned = noteText.trim()
        val uri = activeVideoUri.value
        if (cleaned.isEmpty() || uri.isBlank()) return
        val timestamp = playerManager.currentPositionSnapshot()

        viewModelScope.launch {
            repository.insertNote(
                VideoNoteEntity(
                    videoUri = uri,
                    timestamp = timestamp,
                    noteText = cleaned,
                    source = VideoNoteEntity.SOURCE_USER
                )
            )
            showHudBanner("Note saved at ${formatTimestamp(timestamp)}")
        }
    }

    fun saveAiResponseAsNote(content: String, timestampMs: Long) {
        val cleaned = content.trim()
        val uri = activeVideoUri.value
        if (cleaned.isEmpty() || uri.isBlank()) return

        viewModelScope.launch {
            repository.insertNote(
                VideoNoteEntity(
                    videoUri = uri,
                    timestamp = timestampMs.coerceAtLeast(0L),
                    noteText = cleaned,
                    source = VideoNoteEntity.SOURCE_AI
                )
            )
            showHudBanner("AI note saved at ${formatTimestamp(timestampMs)}")
        }
    }

    fun deleteNote(noteId: Int) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
        }
    }

    fun attachCurrentVideoFrame() {
        val uri = activeVideoUri.value
        if (uri.isBlank() || _uiState.value.isCapturingAiFrame) return
        val timestamp = playerManager.currentPositionSnapshot()

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingAiFrame = true) }
            val result = repository.captureFrameForAi(uri, timestamp)
            if (result != null) {
                val (path, bytes) = result
                _uiState.update {
                    it.copy(
                        isCapturingAiFrame = false,
                        pendingAiAttachmentPath = path,
                        pendingAiAttachmentBytes = bytes,
                        pendingAiAttachmentLabel = "Frame ${formatTimestamp(timestamp)}"
                    )
                }
            } else {
                _uiState.update { it.copy(isCapturingAiFrame = false) }
                showHudBanner("Could not capture video frame")
            }
        }
    }

    fun attachPdfPageBitmap(bitmap: Bitmap?, pageNumberOneBased: Int) {
        if (bitmap == null || _uiState.value.isCapturingAiFrame) {
            showHudBanner("PDF page not ready yet")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingAiFrame = true) }
            val result = runCatching { repository.saveBitmapForAi(bitmap) }.getOrNull()
            if (result != null) {
                val (path, bytes) = result
                _uiState.update {
                    it.copy(
                        isCapturingAiFrame = false,
                        pendingAiAttachmentPath = path,
                        pendingAiAttachmentBytes = bytes,
                        pendingAiAttachmentLabel = "PDF Page $pageNumberOneBased"
                    )
                }
            } else {
                _uiState.update { it.copy(isCapturingAiFrame = false) }
                showHudBanner("Could not capture PDF page")
            }
        }
    }

    fun clearPendingAiAttachment() {
        _uiState.update {
            it.copy(
                pendingAiAttachmentPath = null,
                pendingAiAttachmentBytes = null,
                pendingAiAttachmentLabel = null
            )
        }
    }

    fun clearAiError() {
        _uiState.update { it.copy(aiError = null) }
    }

    fun sendAiMessage(
        prompt: String,
        apiKey: String,
        modelName: String,
        customSystemPrompt: String
    ) {
        val cleaned = prompt.trim()
        val uri = activeVideoUri.value
        if (cleaned.isEmpty() || uri.isBlank() || _uiState.value.isAiStreaming) return

        val timestamp = playerManager.currentPositionSnapshot()
        val attachmentPath = _uiState.value.pendingAiAttachmentPath
        val attachmentBytes = _uiState.value.pendingAiAttachmentBytes

        aiStreamJob?.cancel()
        aiStreamJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAiStreaming = true,
                    aiError = null,
                    pendingAiAttachmentPath = null,
                    pendingAiAttachmentBytes = null,
                    pendingAiAttachmentLabel = null
                )
            }

            repository.insertAiMessage(
                AiChatMessageEntity(
                    videoUri = uri,
                    timestampMs = timestamp,
                    role = AiChatMessageEntity.ROLE_USER,
                    content = cleaned,
                    attachedImagePath = attachmentPath
                )
            )

            // Cap outgoing history to the most recent 20 turns starting on a user turn.
            val historyPairs = repository.getAiMessagesSync(uri)
                .takeLast(MAX_AI_HISTORY_TURNS)
                .map { it.content to it.isUser }
                .dropWhile { (_, isUser) -> !isUser }

            val placeholderId = repository.insertAiMessage(
                AiChatMessageEntity(
                    videoUri = uri,
                    timestampMs = timestamp,
                    role = AiChatMessageEntity.ROLE_MODEL,
                    content = ""
                )
            )

            val state = _uiState.value
            val lectureContext = buildString {
                if (state.videoTitle.isNotBlank()) append("Title: ${state.videoTitle}. ")
                if (state.videoSubject.isNotBlank()) append("Subject: ${state.videoSubject}. ")
                append("Current timestamp: ${formatTimestamp(timestamp)}.")
            }

            val accumulated = StringBuilder()
            var streamError: String? = null
            try {
                GeminiApiClient.chatWithGeminiStream(
                    history = historyPairs,
                    contextText = lectureContext,
                    apiKey = apiKey,
                    modelName = modelName,
                    customSystemPrompt = customSystemPrompt,
                    attachedImageBytes = attachmentBytes
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.Text -> {
                            accumulated.append(event.delta)
                            repository.updateAiMessageContent(placeholderId, accumulated.toString())
                        }
                        is GeminiStreamEvent.Error -> {
                            streamError = event.message
                        }
                    }
                }

                when {
                    accumulated.isEmpty() && streamError != null -> {
                        repository.deleteAiMessage(placeholderId)
                        _uiState.update { it.copy(aiError = streamError) }
                    }
                    accumulated.isEmpty() -> {
                        repository.deleteAiMessage(placeholderId)
                        _uiState.update {
                            it.copy(aiError = "No response received. Check your API key or network connection.")
                        }
                    }
                    streamError != null -> {
                        _uiState.update { it.copy(aiError = streamError) }
                    }
                }
            } catch (e: CancellationException) {
                if (accumulated.isEmpty()) {
                    withContext(NonCancellable) { repository.deleteAiMessage(placeholderId) }
                }
                throw e
            } catch (e: Exception) {
                if (accumulated.isEmpty()) {
                    repository.deleteAiMessage(placeholderId)
                }
                _uiState.update {
                    it.copy(aiError = e.localizedMessage ?: "Request failed. Please try again.")
                }
            } finally {
                _uiState.update { it.copy(isAiStreaming = false) }
            }
        }
    }

    fun clearAiChat() {
        val uri = activeVideoUri.value
        if (uri.isBlank()) return
        aiStreamJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAiStreaming = false,
                    aiError = null,
                    pendingAiAttachmentPath = null,
                    pendingAiAttachmentBytes = null,
                    pendingAiAttachmentLabel = null
                )
            }
            repository.clearAiMessages(uri)
        }
    }

    fun relinkVideoFile(context: Context, newUri: Uri) {
        val appContext = context.applicationContext
        val current = videoEntity ?: return
        viewModelScope.launch {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    newUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val newUriStr = newUri.toString()
            repository.relinkVideoUri(current, newUriStr)
                .onSuccess { updated ->
                    videoEntity = updated
                    initializedUri = newUriStr
                    activeVideoUri.value = newUriStr
                    _uiState.update { it.copy(videoUri = newUriStr) }
                    playerManager.prepareMedia(
                        newUriStr,
                        updated.lastPlayedPosition,
                        _uiState.value.playbackSpeed
                    )
                    showHudBanner("Video relinked")
                }
                .onFailure { err ->
                    showHudBanner(err.localizedMessage ?: "Could not relink video")
                }
        }
    }

    fun showHudBanner(message: String) {
        hudDismissJob?.cancel()
        val id = System.currentTimeMillis()
        _uiState.update { it.copy(hudBanner = message, hudBannerId = id) }
        hudDismissJob = viewModelScope.launch {
            delay(2_200L)
            _uiState.update { current ->
                if (current.hudBannerId == id) current.copy(hudBanner = null) else current
            }
        }
    }

    override fun onCleared() {
        flushProgress()
        pollingJob?.cancel()
        metadataJob?.cancel()
        aiStreamJob?.cancel()
        playerManager.release()
        super.onCleared()
    }

    private fun formatTimestamp(ms: Long): String = TimeFormatters.formatDuration(ms)

    companion object {
        private const val MAX_AI_HISTORY_TURNS = 20
    }
}
