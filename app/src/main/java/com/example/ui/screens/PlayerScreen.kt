package com.example.ui.screens

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.GeminiApiClient
import com.example.data.PdfEntity
import com.example.data.VideoNoteEntity
import com.example.model.AnnotationCommand
import com.example.model.PdfReadingFilter
import com.example.ui.components.AdjustableSplitScreen
import com.example.ui.components.AiChatPanel
import com.example.ui.components.AnnotationToolbar
import com.example.ui.components.PdfRendererState
import com.example.ui.components.PdfViewer
import com.example.ui.components.PlayerOverlayControls
import com.example.ui.components.VideoPlayer
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaTextPrimary
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.MonoTabularSmall
import com.example.ui.theme.ThemeConfig
import com.example.ui.theme.findActivity
import com.example.viewmodel.PlayerViewModel
import com.example.viewmodel.VideoViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun PlayerScreen(
    videoUri: String,
    startPosition: Long,
    videoViewModel: VideoViewModel,
    onOpenShots: (videoUri: String) -> Unit,
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val prefs = remember(context) {
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    }
    val defaultSpeed = remember(prefs) { prefs.getFloat(KEY_DEFAULT_SPEED, 1.0f) }
    val autoPauseTutor = remember(prefs) { prefs.getBoolean(KEY_AUTO_PAUSE_TUTOR, true) }

    val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val isPlaying by playerViewModel.isPlaying.collectAsStateWithLifecycle()
    val currentPosition by playerViewModel.currentPosition.collectAsStateWithLifecycle()
    val duration by playerViewModel.duration.collectAsStateWithLifecycle()
    val playbackError by playerViewModel.playbackError.collectAsStateWithLifecycle()
    val shots by playerViewModel.shots.collectAsStateWithLifecycle()
    val notes by playerViewModel.notes.collectAsStateWithLifecycle()
    val aiMessages by playerViewModel.aiMessages.collectAsStateWithLifecycle()
    val allPdfs by videoViewModel.allPdfs.collectAsStateWithLifecycle()

    val supportsPip = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    // Gesture feedback HUD state
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember { mutableStateOf(false) }
    var gestureHudProgress by remember { mutableFloatStateOf(0f) }
    var gestureHudCounter by remember { mutableIntStateOf(0) }

    // Split PDF renderer reference for AI Frame Vision capture
    var activePdfRenderer by remember { mutableStateOf<PdfRendererState?>(null) }
    var activePdfPageIndex by remember { mutableIntStateOf(0) }
    var activePdfTotalPages by remember { mutableIntStateOf(0) }
    var splitPdfReadingFilter by remember { mutableStateOf(PdfReadingFilter.ORIGINAL) }
    val pdfAnnotationCommands = remember { MutableSharedFlow<AnnotationCommand>(extraBufferCapacity = 8) }

    val relinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            playerViewModel.relinkVideoFile(context, pickedUri)
        }
    }

    val externalPdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            playerViewModel.setLinkedPdf(pickedUri.toString())
        }
    }

    LaunchedEffect(videoUri, startPosition) {
        playerViewModel.initialize(videoUri, startPosition, defaultSpeed)
    }

    // Auto-hide controls while playing
    LaunchedEffect(uiState.showControls, isPlaying, uiState.isLocked) {
        if (uiState.showControls && isPlaying && !uiState.isLocked) {
            delay(3_500L)
            playerViewModel.setControlsVisible(false)
        }
    }

    // Auto-dismiss gesture HUD
    LaunchedEffect(gestureHudCounter) {
        if (gestureHudLabel != null) {
            delay(900L)
            gestureHudLabel = null
        }
    }

    // Save progress on lifecycle pause and restore brightness + system bars on dispose
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    activity?.isInPictureInPictureMode == true
                if (inPip) {
                    playerViewModel.flushProgress()
                } else {
                    playerViewModel.pausePlayback()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerViewModel.flushProgress()
        }
    }

    // Immersive mode + guaranteed screenBrightness restoration on exit
    DisposableEffect(activity, view) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null) {
                val attrs = window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
            }
        }
    }

    BackHandler {
        when {
            uiState.showAiChat -> playerViewModel.setShowAiChat(false)
            uiState.showNotesSheet -> playerViewModel.setShowNotesSheet(false)
            uiState.showPdfPicker -> playerViewModel.setShowPdfPicker(false)
            else -> {
                playerViewModel.flushProgress()
                onBack()
            }
        }
    }

    val videoCanvas: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val paneWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val paneHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            VideoPlayer(
                exoPlayer = playerViewModel.playerManager.exoPlayer,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize()
            )

            // Clean Compose gesture surface (tap, double-tap seek, long-press 2x, brightness/volume drag)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(uiState.isLocked, paneWidthPx) {
                        detectTapGestures(
                            onTap = { playerViewModel.toggleControls() },
                            onDoubleTap = { offset ->
                                if (uiState.isLocked) return@detectTapGestures
                                val ratio = offset.x / paneWidthPx
                                when {
                                    ratio < 0.33f -> {
                                        playerViewModel.seekBy(-10_000L)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        playerViewModel.showHudBanner("−10s")
                                    }
                                    ratio > 0.67f -> {
                                        playerViewModel.seekBy(10_000L)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        playerViewModel.showHudBanner("+10s")
                                    }
                                    else -> playerViewModel.togglePlayPause()
                                }
                            },
                            onPress = {
                                if (!uiState.isLocked) {
                                    var boosted = false
                                    val holdJob = scope.launch {
                                        delay(420L)
                                        boosted = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        playerViewModel.startLongPressBoost()
                                    }
                                    tryAwaitRelease()
                                    holdJob.cancel()
                                    if (boosted) {
                                        playerViewModel.endLongPressBoost()
                                    }
                                }
                            }
                        )
                    }
                    .pointerInput(uiState.isLocked, paneWidthPx, paneHeightPx) {
                        if (uiState.isLocked) return@pointerInput
                        var dragOnLeft = true
                        var accumulatedDelta = 0f
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                dragOnLeft = startOffset.x < paneWidthPx / 2f
                                accumulatedDelta = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val deltaRatio = -dragAmount / (paneHeightPx * 0.65f)
                                if (dragOnLeft) {
                                    val window = activity?.window ?: return@detectVerticalDragGestures
                                    val attrs = window.attributes
                                    val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                    val updated = (current + deltaRatio).coerceIn(0.05f, 1.0f)
                                    attrs.screenBrightness = updated
                                    window.attributes = attrs
                                    gestureHudIsBrightness = true
                                    gestureHudProgress = updated
                                    gestureHudLabel = "${(updated * 100).toInt()}%"
                                    gestureHudCounter++
                                } else {
                                    accumulatedDelta += deltaRatio
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val stepThreshold = 1f / maxVol.toFloat()
                                    if (kotlin.math.abs(accumulatedDelta) >= stepThreshold) {
                                        val steps = (accumulatedDelta / stepThreshold).toInt()
                                        accumulatedDelta -= steps * stepThreshold
                                        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        val targetVol = (currentVol + steps).coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        gestureHudIsBrightness = false
                                        gestureHudProgress = targetVol.toFloat() / maxVol.toFloat()
                                        gestureHudLabel = "${(gestureHudProgress * 100).toInt()}%"
                                        gestureHudCounter++
                                    }
                                }
                            }
                        )
                    }
            )

            // Playback error overlay with Retry & Relink
            playbackError?.let { errorMessage ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.86f))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CinemaSurface,
                        border = BorderStroke(1.dp, CinemaBorder),
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Playback interrupted",
                                style = MaterialTheme.typography.titleMedium,
                                color = CinemaTextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = CinemaTextSecondary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = { playerViewModel.playerManager.retry() }) {
                                    Text("Retry", color = CinemaTextPrimary)
                                }
                                Button(onClick = { relinkLauncher.launch(arrayOf("video/*")) }) {
                                    Text("Relink file")
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = onBack) {
                                Text("Go back", color = CinemaTextSecondary)
                            }
                        }
                    }
                }
            }

            // Player overlay controls
            if (playbackError == null) {
                PlayerOverlayControls(
                    visible = uiState.showControls,
                    isLocked = uiState.isLocked,
                    title = uiState.videoTitle,
                    subject = uiState.videoSubject,
                    isPlaying = isPlaying,
                    currentPosition = currentPosition,
                    duration = duration,
                    playbackSpeed = uiState.playbackSpeed,
                    isSplitPdfActive = uiState.isSplitPdfOpen,
                    isCapturingShot = uiState.isCapturingShot,
                    supportsPip = supportsPip,
                    shots = shots,
                    notes = notes,
                    onBack = {
                        playerViewModel.flushProgress()
                        onBack()
                    },
                    onToggleLock = { playerViewModel.toggleLock() },
                    onEnterPip = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                            playerViewModel.setControlsVisible(false)
                            runCatching {
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                                activity.enterPictureInPictureMode(params)
                            }
                        }
                    },
                    onToggleSplitPdf = {
                        when {
                            uiState.isSplitPdfOpen -> playerViewModel.setSplitPdfOpen(false)
                            uiState.studyPdfUri != null -> playerViewModel.setSplitPdfOpen(true)
                            else -> playerViewModel.setShowPdfPicker(true)
                        }
                    },
                    onOpenAiTutor = {
                        playerViewModel.setShowAiChat(true, autoPause = autoPauseTutor)
                    },
                    onPlayPause = { playerViewModel.togglePlayPause() },
                    onSeekTo = { playerViewModel.seekTo(it) },
                    onSeekBy = { playerViewModel.seekBy(it) },
                    onSpeedChange = { playerViewModel.setPlaybackSpeed(it) },
                    onCaptureShot = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        playerViewModel.captureShot()
                    },
                    onOpenShotsGallery = {
                        playerViewModel.flushProgress()
                        playerViewModel.pausePlayback()
                        onOpenShots(uiState.videoUri.ifBlank { videoUri })
                    },
                    onOpenNotes = {
                        playerViewModel.setShowNotesSheet(true, autoPause = autoPauseTutor)
                    }
                )
            }

            // 2x Boost HUD pill
            AnimatedVisibility(
                visible = uiState.isLongPressBoost,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaSurface,
                    border = BorderStroke(1.dp, CinemaBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FastForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "2.0× speed",
                            style = MonoTabularSmall,
                            color = CinemaTextPrimary
                        )
                    }
                }
            }

            // Brightness / Volume HUD pill
            AnimatedVisibility(
                visible = gestureHudLabel != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaSurface,
                    border = BorderStroke(1.dp, CinemaBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (gestureHudIsBrightness) Icons.Outlined.Brightness6 else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = gestureHudLabel.orEmpty(),
                            style = MonoTabularSmall,
                            color = CinemaTextPrimary
                        )
                    }
                }
            }

            // Ephemeral action HUD banner (replaces raw Android Toasts)
            AnimatedVisibility(
                visible = uiState.hudBanner != null && !uiState.isLongPressBoost,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaSurface,
                    border = BorderStroke(1.dp, CinemaBorder)
                ) {
                    Text(
                        text = uiState.hudBanner.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = CinemaTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val isLandscape = maxWidth > maxHeight
        val splitPdfUri = uiState.studyPdfUri

        if (uiState.isSplitPdfOpen && splitPdfUri != null) {
            val linkedPdfState by produceState(
                initialValue = false to (null as PdfEntity?),
                key1 = splitPdfUri
            ) {
                videoViewModel.observePdfByUri(splitPdfUri).collect { entity ->
                    value = true to entity
                }
            }
            val isLinkedPdfLoaded = linkedPdfState.first
            val linkedPdfEntity = linkedPdfState.second

            AdjustableSplitScreen(
                isHorizontal = isLandscape,
                initialRatio = 0.52f,
                firstPane = videoCanvas,
                secondPane = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact PDF pane header
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isLandscape) Modifier.statusBarsPadding() else Modifier)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = linkedPdfEntity?.title ?: "Linked PDF",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (activePdfTotalPages > 0) {
                                        Text(
                                            text = "${activePdfPageIndex + 1}/$activePdfTotalPages",
                                            style = MonoTabularSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val filters = PdfReadingFilter.entries
                                            splitPdfReadingFilter = filters[(splitPdfReadingFilter.ordinal + 1) % filters.size]
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Contrast,
                                            contentDescription = "PDF reading filter: ${splitPdfReadingFilter.label}",
                                            tint = if (splitPdfReadingFilter != PdfReadingFilter.ORIGINAL) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            playerViewModel.updatePdfAnnotationConfig(
                                                uiState.pdfAnnotationConfig.copy(
                                                    isEnabled = !uiState.pdfAnnotationConfig.isEnabled
                                                )
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Draw,
                                            contentDescription = "Toggle PDF ink dock",
                                            tint = if (uiState.pdfAnnotationConfig.isEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    IconButton(onClick = { playerViewModel.setShowPdfPicker(true) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.FolderOpen,
                                            contentDescription = "Switch PDF",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { playerViewModel.setSplitPdfOpen(false) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Hide split PDF",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Box(modifier = Modifier.weight(1f)) {
                                PdfViewer(
                                    uriString = splitPdfUri,
                                    annotationConfig = uiState.pdfAnnotationConfig,
                                    annotationCommands = pdfAnnotationCommands,
                                    readingFilter = splitPdfReadingFilter,
                                    initialPageIndex = linkedPdfEntity?.lastPageIndex ?: 0,
                                    initialScrollOffsetFraction = linkedPdfEntity?.lastScrollOffsetFraction ?: 0f,
                                    isMetadataLoaded = isLinkedPdfLoaded,
                                    onPageChanged = { pageIdx, total, offsetFrac ->
                                        activePdfPageIndex = pageIdx
                                        activePdfTotalPages = total
                                        playerViewModel.updatePdfPage(splitPdfUri, pageIdx, offsetFrac)
                                    },
                                    onRendererReady = { activePdfRenderer = it },
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (uiState.pdfAnnotationConfig.isEnabled) {
                                    AnnotationToolbar(
                                        config = uiState.pdfAnnotationConfig,
                                        onConfigChange = { playerViewModel.updatePdfAnnotationConfig(it) },
                                        onCommand = { pdfAnnotationCommands.tryEmit(it) },
                                        showFingerDrawToggle = true,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .navigationBarsPadding()
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )
        } else {
            videoCanvas()
        }

        // Persistent AI Tutor panel overlay
        if (uiState.showAiChat) {
            val savedApiKey = remember(prefs, uiState.showAiChat) {
                prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()
            }
            val savedModel = remember(prefs, uiState.showAiChat) {
                GeminiApiClient.normalizeModelId(
                    prefs.getString(KEY_GEMINI_MODEL, GeminiApiClient.DEFAULT_MODEL)
                )
            }
            val savedPrompt = remember(prefs, uiState.showAiChat) {
                prefs.getString(KEY_GEMINI_SYSTEM_PROMPT, "").orEmpty()
            }

            AiChatPanel(
                messages = aiMessages,
                lectureTitle = uiState.videoTitle,
                isStreaming = uiState.isAiStreaming,
                isCapturingFrame = uiState.isCapturingAiFrame,
                hasSplitPdf = uiState.isSplitPdfOpen && uiState.studyPdfUri != null,
                pendingAttachmentPath = uiState.pendingAiAttachmentPath,
                pendingAttachmentLabel = uiState.pendingAiAttachmentLabel,
                aiError = uiState.aiError,
                onDismissError = { playerViewModel.clearAiError() },
                onSend = { prompt ->
                    playerViewModel.sendAiMessage(
                        prompt = prompt,
                        apiKey = savedApiKey,
                        modelName = savedModel,
                        customSystemPrompt = savedPrompt
                    )
                },
                onAttachVideoFrame = { playerViewModel.attachCurrentVideoFrame() },
                onAttachPdfPage = {
                    val renderer = activePdfRenderer
                    val pageIdx = activePdfPageIndex
                    scope.launch {
                        val copy = renderer?.capturePageCopy(pageIdx)
                        playerViewModel.attachPdfPageBitmap(copy, pageIdx + 1)
                    }
                },
                onClearAttachment = { playerViewModel.clearPendingAiAttachment() },
                onSeekToTimestamp = { ts ->
                    playerViewModel.seekTo(ts)
                    playerViewModel.showHudBanner("Jumped to ${formatDuration(ts)}")
                },
                onSaveNote = { text, ts -> playerViewModel.saveAiResponseAsNote(text, ts) },
                onClearChat = { playerViewModel.clearAiChat() },
                onDismiss = { playerViewModel.setShowAiChat(false) }
            )
        }
    }

    // PDF picker sheet
    if (uiState.showPdfPicker) {
        PdfPickerBottomSheet(
            pdfs = allPdfs,
            hasLinkedPdf = uiState.studyPdfUri != null,
            onSelectPdf = { pdf -> playerViewModel.setLinkedPdf(pdf.uri) },
            onBrowseDevice = {
                playerViewModel.setShowPdfPicker(false)
                externalPdfPicker.launch(arrayOf("application/pdf"))
            },
            onUnlinkPdf = { playerViewModel.setLinkedPdf(null) },
            onDismiss = { playerViewModel.setShowPdfPicker(false) }
        )
    }

    // Timestamped Notes sheet
    if (uiState.showNotesSheet) {
        LectureNotesBottomSheet(
            notes = notes,
            currentPositionMs = currentPosition,
            onAddNote = { playerViewModel.addUserNote(it) },
            onJumpToNote = { ts ->
                playerViewModel.seekTo(ts)
                playerViewModel.setShowNotesSheet(false)
            },
            onDeleteNote = { playerViewModel.deleteNote(it) },
            onDismiss = { playerViewModel.setShowNotesSheet(false) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfPickerBottomSheet(
    pdfs: List<PdfEntity>,
    hasLinkedPdf: Boolean,
    onSelectPdf: (PdfEntity) -> Unit,
    onBrowseDevice: () -> Unit,
    onUnlinkPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pair PDF notes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasLinkedPdf) {
                        TextButton(onClick = onUnlinkPdf) {
                            Text("Unlink", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = onBrowseDevice) {
                        Text("Browse device")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (pdfs.isEmpty()) {
                Text(
                    text = "No imported PDFs yet. Tap Browse device to pair any PDF with this lecture.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(pdfs, key = { it.id }) { pdf ->
                        ListItem(
                            headlineContent = {
                                Text(pdf.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = { Text(pdf.subject) },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onSelectPdf(pdf) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LectureNotesBottomSheet(
    notes: List<VideoNoteEntity>,
    currentPositionMs: Long,
    onAddNote: (String) -> Unit,
    onJumpToNote: (Long) -> Unit,
    onDeleteNote: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftNote by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lecture notes (${notes.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "At ${formatDuration(currentPositionMs)}",
                    style = MonoTabularSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    placeholder = { Text("Add timestamped note...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lecture_note_input")
                )
                IconButton(
                    onClick = {
                        val cleaned = draftNote.trim()
                        if (cleaned.isNotEmpty()) {
                            onAddNote(cleaned)
                            draftNote = ""
                        }
                    },
                    enabled = draftNote.trim().isNotEmpty(),
                    modifier = Modifier.testTag("lecture_note_save_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Save note",
                        tint = if (draftNote.trim().isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (notes.isEmpty()) {
                Text(
                    text = "No notes saved for this lecture yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Surface(
                            onClick = { onJumpToNote(note.timestamp) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = formatDuration(note.timestamp),
                                            style = MonoTabularSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (note.isAiGenerated) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "AI",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = note.noteText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete note",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
