package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.example.data.VideoNoteEntity
import com.example.data.VideoShotEntity
import com.example.model.AnnotationCommand
import com.example.model.AnnotationConfig
import com.example.model.AnnotationTool
import com.example.model.PointData
import com.example.model.StrokeData
import com.example.model.StrokeJson
import com.example.ui.components.AnnotationToolbar
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaTextPrimary
import com.example.ui.theme.MonoTabularSmall
import com.example.viewmodel.LibraryUiEvent
import com.example.viewmodel.VideoViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.encodeToString
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoShotsScreen(
    videoUri: String,
    viewModel: VideoViewModel,
    onJumpToTimestamp: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val video by viewModel.observeVideoByUri(videoUri)
        .collectAsStateWithLifecycle(initialValue = null)
    val shots by remember(videoUri) { viewModel.getShotsForVideo(videoUri) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val notes by remember(videoUri) { viewModel.getNotesForVideo(videoUri) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var annotationConfig by remember { mutableStateOf(AnnotationConfig()) }
    val annotationCommands = remember { MutableSharedFlow<AnnotationCommand>(extraBufferCapacity = 8) }

    var showNotesSheet by remember { mutableStateOf(false) }
    var shotPendingDelete by remember { mutableStateOf<VideoShotEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.uiEvents.collect { event ->
                when (event) {
                    is LibraryUiEvent.Message -> {
                        snackbarHostState.showSnackbar(event.text, duration = SnackbarDuration.Short)
                    }
                    is LibraryUiEvent.ShotDeleted -> {
                        val res = snackbarHostState.showSnackbar(
                            message = "Shot deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            viewModel.restoreShot(event.shot)
                        } else {
                            viewModel.commitDeleteShot(event.shot.id)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    val pagerState = rememberPagerState(pageCount = { shots.size })
    val activeShot = shots.getOrNull(pagerState.currentPage)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = video?.title ?: "Video Shots",
                            style = MaterialTheme.typography.titleMedium,
                            color = CinemaTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (shots.isNotEmpty()) {
                            Text(
                                text = "Shot ${pagerState.currentPage + 1} of ${shots.size}",
                                style = MonoTabularSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("shots_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = CinemaTextPrimary
                        )
                    }
                },
                actions = {
                    if (activeShot != null) {
                        IconButton(
                            onClick = { showNotesSheet = true },
                            modifier = Modifier.testTag("shots_notes_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.StickyNote2,
                                contentDescription = "Lecture notes",
                                tint = if (notes.isNotEmpty()) MaterialTheme.colorScheme.primary else CinemaTextPrimary
                            )
                        }
                        IconButton(
                            onClick = {
                                annotationConfig = annotationConfig.copy(isEnabled = !annotationConfig.isEnabled)
                            },
                            modifier = Modifier.testTag("shots_draw_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Draw,
                                contentDescription = if (annotationConfig.isEnabled) "Done drawing" else "Annotate shot",
                                tint = if (annotationConfig.isEnabled) MaterialTheme.colorScheme.primary else CinemaTextPrimary
                            )
                        }
                        IconButton(
                            onClick = { shotPendingDelete = activeShot },
                            modifier = Modifier.testTag("shots_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete shot",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CinemaSurface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (shots.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No shots captured yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = CinemaTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap Shot while watching a lecture to save high-yield slides and annotate them here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !annotationConfig.isEnabled,
                    key = { index -> shots[index].id },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val shot = shots[page]
                    AnnotatableShotCanvas(
                        shot = shot,
                        config = annotationConfig,
                        annotationCommands = annotationCommands,
                        isActivePage = page == pagerState.currentPage,
                        onStrokesChanged = { json ->
                            viewModel.updateShotStrokes(shot.id, json)
                        }
                    )
                }

                // Bottom action bar: Jump-to-timestamp pill + AnnotationToolbar when drawing
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (annotationConfig.isEnabled) {
                        AnnotationToolbar(
                            config = annotationConfig,
                            onConfigChange = { annotationConfig = it },
                            onCommand = { annotationCommands.tryEmit(it) }
                        )
                    }

                    activeShot?.let { current ->
                        Button(
                            onClick = { onJumpToTimestamp(current.timestamp) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("shot_jump_to_timestamp")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Jump to ${formatDuration(current.timestamp)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    shotPendingDelete?.let { shot ->
        AlertDialog(
            onDismissRequest = { shotPendingDelete = null },
            title = { Text("Delete this shot?") },
            text = { Text("The captured frame and its saved annotations will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.requestDeleteShot(shot)
                        shotPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { shotPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNotesSheet) {
        ShotLinkedNotesSheet(
            notes = notes,
            referenceTimestampMs = activeShot?.timestamp ?: 0L,
            onJump = { ts ->
                showNotesSheet = false
                onJumpToTimestamp(ts)
            },
            onDismiss = { showNotesSheet = false }
        )
    }
}

@Composable
private fun AnnotatableShotCanvas(
    shot: VideoShotEntity,
    config: AnnotationConfig,
    annotationCommands: SharedFlow<AnnotationCommand>,
    isActivePage: Boolean,
    onStrokesChanged: (String) -> Unit
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var imageAspectRatio by remember(shot.id) { mutableFloatStateOf(16f / 9f) }
    val strokes = remember(shot.id) { mutableStateListOf<StrokeData>() }
    val redoStack = remember(shot.id) { mutableStateListOf<StrokeData>() }
    var activeStroke by remember(shot.id) { mutableStateOf<StrokeData?>(null) }

    val latestConfig by rememberUpdatedState(config)
    val latestIsActive by rememberUpdatedState(isActivePage)
    val latestAspectRatio by rememberUpdatedState(imageAspectRatio)

    // Load persisted vector strokes from Room entity using shared StrokeJson
    LaunchedEffect(shot.id) {
        strokes.clear()
        redoStack.clear()
        if (shot.strokesJson.isNotBlank() && shot.strokesJson != "[]") {
            runCatching {
                strokes.addAll(StrokeJson.decodeFromString<List<StrokeData>>(shot.strokesJson))
            }
        }
    }

    fun persist() {
        runCatching {
            onStrokesChanged(StrokeJson.encodeToString(strokes.toList()))
        }
    }

    LaunchedEffect(annotationCommands, shot.id) {
        annotationCommands.collect { command ->
            if (!latestIsActive) return@collect
            when (command) {
                AnnotationCommand.Undo -> {
                    if (strokes.isNotEmpty()) {
                        redoStack.add(strokes.removeAt(strokes.lastIndex))
                        persist()
                    }
                }
                AnnotationCommand.Redo -> {
                    if (redoStack.isNotEmpty()) {
                        strokes.add(redoStack.removeAt(redoStack.lastIndex))
                        persist()
                    }
                }
                AnnotationCommand.Clear -> {
                    if (strokes.isNotEmpty()) {
                        strokes.clear()
                        redoStack.clear()
                        persist()
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = File(shot.imagePath),
            contentDescription = "Video frame captured at ${formatDuration(shot.timestamp)}",
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val intrinsic = state.painter.intrinsicSize
                if (intrinsic.width.isFinite() && intrinsic.height.isFinite() &&
                    intrinsic.width > 0f && intrinsic.height > 0f
                ) {
                    imageAspectRatio = intrinsic.width / intrinsic.height
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(config.isEnabled, shot.id) {
                    if (!config.isEnabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val fitRect = computeFitRect(canvasSize, latestAspectRatio)
                            if (fitRect.width <= 0f || fitRect.height <= 0f) return@detectDragGestures
                            val cfg = latestConfig
                            val nx = ((offset.x - fitRect.left) / fitRect.width).coerceIn(0f, 1f)
                            val ny = ((offset.y - fitRect.top) / fitRect.height).coerceIn(0f, 1f)
                            if (cfg.tool == AnnotationTool.ERASER) {
                                if (eraseShotStrokesNear(strokes, nx, ny)) {
                                    redoStack.clear()
                                    persist()
                                }
                            } else {
                                val drawColor = if (cfg.tool == AnnotationTool.HIGHLIGHTER) {
                                    cfg.color.copy(alpha = 0.34f)
                                } else {
                                    cfg.color
                                }
                                activeStroke = StrokeData(
                                    colorValue = drawColor.value,
                                    width = cfg.strokeWidth,
                                    isEraser = false,
                                    isHighlighter = cfg.tool == AnnotationTool.HIGHLIGHTER,
                                    points = listOf(PointData(nx, ny))
                                )
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val fitRect = computeFitRect(canvasSize, latestAspectRatio)
                            if (fitRect.width <= 0f || fitRect.height <= 0f) return@detectDragGestures
                            val cfg = latestConfig
                            val nx = ((change.position.x - fitRect.left) / fitRect.width).coerceIn(0f, 1f)
                            val ny = ((change.position.y - fitRect.top) / fitRect.height).coerceIn(0f, 1f)
                            if (cfg.tool == AnnotationTool.ERASER) {
                                if (eraseShotStrokesNear(strokes, nx, ny)) {
                                    redoStack.clear()
                                    persist()
                                }
                            } else {
                                activeStroke = activeStroke?.let { cur ->
                                    cur.copy(points = cur.points + PointData(nx, ny))
                                }
                            }
                        },
                        onDragEnd = {
                            val done = activeStroke
                            if (done != null && done.points.isNotEmpty()) {
                                strokes.add(done)
                                redoStack.clear()
                                activeStroke = null
                                persist()
                            }
                        },
                        onDragCancel = { activeStroke = null }
                    )
                }
        ) {
            val fitRect = computeFitRect(
                IntSize(size.width.toInt(), size.height.toInt()),
                imageAspectRatio
            )
            if (fitRect.width <= 0f || fitRect.height <= 0f) return@Canvas

            val allStrokes = if (activeStroke != null) strokes + activeStroke!! else strokes
            allStrokes.forEach { stroke ->
                if (stroke.isEraser || stroke.points.isEmpty()) return@forEach
                val color = Color(stroke.colorValue)
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    drawCircle(
                        color = color,
                        radius = (stroke.width / 2f).coerceAtLeast(1.5f),
                        center = Offset(
                            fitRect.left + p.x * fitRect.width,
                            fitRect.top + p.y * fitRect.height
                        )
                    )
                } else {
                    val path = Path().apply {
                        val first = stroke.points.first()
                        moveTo(
                            fitRect.left + first.x * fitRect.width,
                            fitRect.top + first.y * fitRect.height
                        )
                        for (i in 1 until stroke.points.size) {
                            val pt = stroke.points[i]
                            lineTo(
                                fitRect.left + pt.x * fitRect.width,
                                fitRect.top + pt.y * fitRect.height
                            )
                        }
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = stroke.width,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

private fun computeFitRect(canvasSize: IntSize, imageAspectRatio: Float): Rect {
    val cw = canvasSize.width.toFloat()
    val ch = canvasSize.height.toFloat()
    if (cw <= 0f || ch <= 0f) return Rect.Zero
    val safeRatio = imageAspectRatio.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
    val canvasRatio = cw / ch
    return if (canvasRatio > safeRatio) {
        val fitH = ch
        val fitW = fitH * safeRatio
        val left = (cw - fitW) / 2f
        Rect(left, 0f, left + fitW, fitH)
    } else {
        val fitW = cw
        val fitH = fitW / safeRatio
        val top = (ch - fitH) / 2f
        Rect(0f, top, fitW, top + fitH)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShotLinkedNotesSheet(
    notes: List<VideoNoteEntity>,
    referenceTimestampMs: Long,
    onJump: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val closestNoteId = remember(notes, referenceTimestampMs) {
        notes.minByOrNull { abs(it.timestamp - referenceTimestampMs) }?.id
    }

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
            Text(
                text = "Lecture notes (${notes.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (notes.isEmpty()) {
                Text(
                    text = "No notes saved for this lecture yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        val isNearest = note.id == closestNoteId
                        Surface(
                            onClick = { onJump(note.timestamp) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isNearest) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = if (isNearest) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = formatDuration(note.timestamp),
                                        style = MonoTabularSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (isNearest) {
                                        Text(
                                            text = "Nearest to this shot",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = note.noteText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun eraseShotStrokesNear(
    strokes: MutableList<StrokeData>,
    normX: Float,
    normY: Float,
    threshold: Float = 0.032f
): Boolean {
    var removed = false
    val iterator = strokes.iterator()
    while (iterator.hasNext()) {
        val stroke = iterator.next()
        if (stroke.points.any { hypot((it.x - normX).toDouble(), (it.y - normY).toDouble()) <= threshold }) {
            iterator.remove()
            removed = true
        }
    }
    return removed
}
