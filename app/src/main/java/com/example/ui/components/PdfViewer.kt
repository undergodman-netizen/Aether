package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.AppDatabase
import com.example.model.AnnotationCommand
import com.example.model.AnnotationConfig
import com.example.model.AnnotationTool
import com.example.model.PdfReadingFilter
import com.example.model.PointData
import com.example.model.StrokeData
import com.example.ui.theme.MonoTabularSmall
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class PageLayoutBox(
    val index: Int,
    val top: Float,
    val height: Float
) {
    val bottom: Float get() = top + height
}

private data class DocumentLayout(
    val pageLeft: Float,
    val pageWidth: Float,
    val pages: List<PageLayoutBox>,
    val totalHeight: Float
)

@Stable
class PdfViewportController {
    internal var jumpAction: ((pageIndex: Int, offsetFraction: Float) -> Unit)? = null
    internal var resetZoomAction: (() -> Unit)? = null

    fun jumpToPage(pageIndex: Int, offsetFraction: Float = 0f) {
        jumpAction?.invoke(pageIndex, offsetFraction)
    }

    fun resetZoom() {
        resetZoomAction?.invoke()
    }
}

@Composable
fun rememberPdfViewportController(): PdfViewportController = remember { PdfViewportController() }

/**
 * Unified 2D Continuous PDF Viewport:
 *  - Smooth focal-point pinch-zoom (1.0x..4.5x), 2D pan, inertial fling, double-tap smart zoom
 *  - Two-tier rendering: instant Base LRU cache (+ prefetch) + cropped High-DPI viewport tiles
 *  - Stylus-first zero-toggle inking (Stylus draws, Finger scrolls/zooms, Eraser tip/button erases)
 *  - Compose-level palm mitigation: stylus-wins stroke rollback, 280ms post-stylus touch guard,
 *    multi-touch promotion rollback, and PointerEventType.Exit stroke discard
 *  - Exact reading line preservation across orientation/split-screen resizes and restarts
 */
@Composable
fun PdfViewer(
    uriString: String,
    annotationConfig: AnnotationConfig,
    annotationCommands: SharedFlow<AnnotationCommand> = remember { MutableSharedFlow() },
    readingFilter: PdfReadingFilter = PdfReadingFilter.ORIGINAL,
    controller: PdfViewportController = rememberPdfViewportController(),
    initialPageIndex: Int = 0,
    initialScrollOffsetFraction: Float = 0f,
    isMetadataLoaded: Boolean = true,
    onPageChanged: (currentPageZeroBased: Int, totalPages: Int, offsetFraction: Float) -> Unit = { _, _, _ -> },
    onRendererReady: (PdfRendererState) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val rendererState = remember(uriString) { PdfRendererState(context, uriString) }
    val annotationStore = remember(uriString) {
        PdfAnnotationStore(
            pdfUri = uriString,
            annotationDao = AppDatabase.getDatabase(context).pdfAnnotationDao(),
            scope = scope
        )
    }

    // Viewport geometry and 2D camera state
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(uriString) { mutableFloatStateOf(1f) }
    var offsetX by remember(uriString) { mutableFloatStateOf(0f) }
    var offsetY by remember(uriString) { mutableFloatStateOf(0f) }

    // Stable logical anchor so rotating or dragging split-screen keeps your exact reading line
    var anchorPageIndex by remember(uriString) { mutableIntStateOf(initialPageIndex.coerceAtLeast(0)) }
    var anchorOffsetFraction by remember(uriString) { mutableFloatStateOf(initialScrollOffsetFraction.coerceIn(0f, 1f)) }
    var didApplyInitialScroll by remember(uriString) { mutableStateOf(false) }
    var lastViewportWidthPx by remember(uriString) { mutableIntStateOf(0) }

    // Active in-flight ink stroke
    var activeStrokePage by remember(uriString) { mutableIntStateOf(-1) }
    var activeStroke by remember(uriString) { mutableStateOf<StrokeData?>(null) }

    // High-DPI viewport tiles keyed by pageIndex
    val highDpiTiles = remember(uriString) { mutableStateMapOf<Int, PdfPageTile>() }
    var cameraSettledVersion by remember(uriString) { mutableIntStateOf(0) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }

    val latestConfig by rememberUpdatedState(annotationConfig)
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)

    val sideMarginPx = with(density) { 8.dp.toPx() }
    val pageGapPx = with(density) { 10.dp.toPx() }
    val topBottomPadPx = with(density) { 12.dp.toPx() }

    // Keep screen awake cleanly while viewing PDF
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    LaunchedEffect(rendererState) {
        rendererState.open()
        if (rendererState.isReady) {
            onRendererReady(rendererState)
        }
    }

    DisposableEffect(rendererState) {
        onDispose {
            highDpiTiles.clear()
            rendererState.closeAsync()
        }
    }

    // Build virtual continuous document layout from current viewport width and known aspect ratios
    val layout: DocumentLayout = remember(
        viewportSize.width,
        rendererState.pageCount,
        rendererState.defaultAspectRatio,
        rendererState.pageAspectRatios.size
    ) {
        val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
        val pw = (vw - sideMarginPx * 2f).coerceAtLeast(1f)
        val list = ArrayList<PageLayoutBox>(rendererState.pageCount)
        var y = topBottomPadPx
        for (i in 0 until rendererState.pageCount) {
            val ratio = rendererState.aspectRatioFor(i).coerceIn(0.35f, 2.5f)
            val ph = (pw / ratio).coerceAtLeast(1f)
            list.add(PageLayoutBox(index = i, top = y, height = ph))
            y += ph + pageGapPx
        }
        val totalH = if (list.isEmpty()) 0f else (y - pageGapPx + topBottomPadPx)
        DocumentLayout(pageLeft = sideMarginPx, pageWidth = pw, pages = list, totalHeight = totalH)
    }

    fun clampOffsets(targetScale: Float, rawX: Float, rawY: Float, docLayout: DocumentLayout): Pair<Float, Float> {
        val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
        val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
        val scaledW = vw * targetScale
        val scaledH = docLayout.totalHeight * targetScale

        val clampedX = if (scaledW <= vw) {
            (vw - scaledW) / 2f
        } else {
            rawX.coerceIn(vw - scaledW, 0f)
        }
        val clampedY = if (scaledH <= vh) {
            0f
        } else {
            rawY.coerceIn(vh - scaledH, 0f)
        }
        return clampedX to clampedY
    }

    fun updateLogicalAnchorFromCamera(docLayout: DocumentLayout, curScale: Float, curOffsetY: Float) {
        if (docLayout.pages.isEmpty() || curScale <= 0f) return
        val docCenterY = (-curOffsetY + viewportSize.height * 0.2f) / curScale
        val page = docLayout.pages.firstOrNull { docCenterY <= it.bottom } ?: docLayout.pages.last()
        val frac = ((docCenterY - page.top) / page.height).coerceIn(0f, 1f)
        anchorPageIndex = page.index
        anchorOffsetFraction = frac
    }

    fun scrollToPageLogical(pageIndex: Int, offsetFraction: Float, docLayout: DocumentLayout, targetScale: Float = scale) {
        if (docLayout.pages.isEmpty()) return
        val safeIdx = pageIndex.coerceIn(0, docLayout.pages.lastIndex)
        val page = docLayout.pages[safeIdx]
        val targetDocY = page.top + page.height * offsetFraction.coerceIn(0f, 1f)
        val rawY = -targetDocY * targetScale + viewportSize.height * 0.08f
        val (cx, cy) = clampOffsets(targetScale, offsetX, rawY, docLayout)
        scale = targetScale
        offsetX = cx
        offsetY = cy
        anchorPageIndex = safeIdx
        anchorOffsetFraction = offsetFraction.coerceIn(0f, 1f)
        cameraSettledVersion++
    }

    // Bind external controller actions
    DisposableEffect(controller, layout, scale) {
        controller.jumpAction = { pageIdx, frac ->
            flingJob?.cancel()
            zoomAnimJob?.cancel()
            highDpiTiles.clear()
            scrollToPageLogical(pageIdx, frac, layout, targetScale = scale)
        }
        controller.resetZoomAction = {
            flingJob?.cancel()
            zoomAnimJob?.cancel()
            highDpiTiles.clear()
            scrollToPageLogical(anchorPageIndex, anchorOffsetFraction, layout, targetScale = 1f)
        }
        onDispose {
            controller.jumpAction = null
            controller.resetZoomAction = null
        }
    }

    // Initial scroll restoration + exact reading position preservation on width/orientation/split changes
    LaunchedEffect(rendererState.isReady, isMetadataLoaded, layout.pages.size, viewportSize.width) {
        if (!rendererState.isReady || !isMetadataLoaded || layout.pages.isEmpty() || viewportSize.width <= 0) {
            return@LaunchedEffect
        }
        if (!didApplyInitialScroll) {
            val startPage = initialPageIndex.coerceIn(0, layout.pages.lastIndex)
            val startFrac = initialScrollOffsetFraction.coerceIn(0f, 1f)
            scrollToPageLogical(startPage, startFrac, layout, targetScale = 1f)
            didApplyInitialScroll = true
            lastViewportWidthPx = viewportSize.width
        } else if (lastViewportWidthPx != viewportSize.width) {
            highDpiTiles.clear()
            scrollToPageLogical(anchorPageIndex, anchorOffsetFraction, layout, targetScale = scale)
            lastViewportWidthPx = viewportSize.width
        }
    }

    // Determine visible page window cleanly
    val visiblePageRange: IntRange = remember(layout, viewportSize.height, offsetY, scale) {
        if (layout.pages.isEmpty() || viewportSize.height <= 0) {
            IntRange.EMPTY
        } else {
            val docTop = -offsetY / scale
            val docBottom = (viewportSize.height - offsetY) / scale
            var first = -1
            var last = -1
            for (p in layout.pages) {
                if (p.bottom >= docTop && p.top <= docBottom) {
                    if (first == -1) first = p.index
                    last = p.index
                } else if (first != -1) {
                    break
                }
            }
            if (first == -1) 0..0 else first..last
        }
    }

    // Trigger Tier-1 base bitmap loading + ±1 page prefetch + Room annotation load
    LaunchedEffect(visiblePageRange, rendererState.isReady, viewportSize.width) {
        if (!rendererState.isReady || visiblePageRange.isEmpty() || viewportSize.width <= 0) return@LaunchedEffect
        val targetBaseWidth = (viewportSize.width * 1.25f).toInt().coerceIn(720, 1440)
        val center = (visiblePageRange.first + visiblePageRange.last) / 2
        rendererState.ensurePageMetricsNear(center)

        val prefetchStart = (visiblePageRange.first - 1).coerceAtLeast(0)
        val prefetchEnd = (visiblePageRange.last + 1).coerceAtMost(rendererState.pageCount - 1)
        for (idx in visiblePageRange) {
            annotationStore.ensurePageLoaded(idx)
            rendererState.getPageBitmap(idx, targetBaseWidth)
        }
        for (idx in prefetchStart..prefetchEnd) {
            if (idx !in visiblePageRange) {
                annotationStore.ensurePageLoaded(idx)
                rendererState.getPageBitmap(idx, targetBaseWidth)
            }
        }
    }

    // Trigger Tier-2 crisp High-DPI viewport tiling 120ms after zoom/pan settles when scale > 1.35x
    LaunchedEffect(cameraSettledVersion, scale, visiblePageRange, rendererState.isReady) {
        if (!rendererState.isReady || scale <= 1.35f || visiblePageRange.isEmpty() || viewportSize.width <= 0) {
            highDpiTiles.clear()
            return@LaunchedEffect
        }
        delay(120L)
        val vw = viewportSize.width.toFloat()
        val vh = viewportSize.height.toFloat()
        val newTiles = HashMap<Int, PdfPageTile>()

        for (idx in visiblePageRange) {
            val page = layout.pages.getOrNull(idx) ?: continue
            val screenLeft = layout.pageLeft * scale + offsetX
            val screenTop = page.top * scale + offsetY
            val screenWidth = layout.pageWidth * scale
            val screenHeight = page.height * scale

            val visLeft = maxOf(0f, screenLeft)
            val visTop = maxOf(0f, screenTop)
            val visRight = minOf(vw, screenLeft + screenWidth)
            val visBottom = minOf(vh, screenTop + screenHeight)
            if (visRight - visLeft < 16f || visBottom - visTop < 16f) continue

            val nl = ((visLeft - screenLeft) / screenWidth).coerceIn(0f, 1f)
            val nt = ((visTop - screenTop) / screenHeight).coerceIn(0f, 1f)
            val nr = ((visRight - screenLeft) / screenWidth).coerceIn(nl, 1f)
            val nb = ((visBottom - screenTop) / screenHeight).coerceIn(nt, 1f)

            val tileW = (visRight - visLeft).roundToInt()
            val tileH = (visBottom - visTop).roundToInt()
            val tile = rendererState.renderHighDpiTile(idx, nl, nt, nr, nb, tileW, tileH)
            if (tile != null) {
                newTiles[idx] = tile
            }
        }
        highDpiTiles.clear()
        highDpiTiles.putAll(newTiles)
    }

    // Notify caller of reading progress (debounced slightly to keep Room writes smooth)
    LaunchedEffect(didApplyInitialScroll, anchorPageIndex, anchorOffsetFraction, rendererState.pageCount) {
        if (didApplyInitialScroll && rendererState.pageCount > 0) {
            delay(250L)
            latestOnPageChanged(
                anchorPageIndex.coerceIn(0, rendererState.pageCount - 1),
                rendererState.pageCount,
                anchorOffsetFraction
            )
        }
    }

    // Undo / Redo / Clear commands from AnnotationToolbar
    LaunchedEffect(annotationCommands, uriString) {
        annotationCommands.collect { cmd ->
            when (cmd) {
                AnnotationCommand.Undo -> annotationStore.undo(anchorPageIndex)
                AnnotationCommand.Redo -> annotationStore.redo(anchorPageIndex)
                AnnotationCommand.Clear -> annotationStore.clearPage(anchorPageIndex)
            }
        }
    }

    val latestLayout by rememberUpdatedState(layout)
    val pageColorFilter = remember(readingFilter) { pdfReadingColorFilter(readingFilter) }
    val isNightFilter = readingFilter == PdfReadingFilter.NIGHT

    val canvasBackground = when (readingFilter) {
        PdfReadingFilter.NIGHT -> Color(0xFF0A0F14)
        PdfReadingFilter.SEPIA -> Color(0xFFE7DEC8)
        PdfReadingFilter.ORIGINAL -> MaterialTheme.colorScheme.background
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .onSizeChanged { viewportSize = it },
        contentAlignment = Alignment.Center
    ) {
        when {
            rendererState.loadError != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = "Could not open PDF",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rendererState.loadError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            !rendererState.isReady -> {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            rendererState.pageCount == 0 -> {
                Text(
                    text = "This PDF has no pages.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                val revision = rendererState.cacheRevision

                // Unified 2D Canvas + Stylus-First Input Router + Hardware Palm Rejection
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(uriString) {
                            var lastTapTimeMs = 0L
                            var lastTapPos = Offset.Zero
                            var lastStylusActiveMs = 0L

                            awaitEachGesture {
                                val firstEvent = awaitPointerEvent()
                                val firstChange = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                val nowMs = System.currentTimeMillis()
                                val cfg = latestConfig
                                val curLayout = latestLayout

                                val isStylus = firstChange.type == PointerType.Stylus ||
                                    firstChange.type == PointerType.Eraser
                                val isStylusEraser = firstChange.type == PointerType.Eraser ||
                                    (isStylus && firstEvent.buttons.isSecondaryPressed)

                                // Reject stray palm touches immediately after stylus contact
                                if (!isStylus && (nowMs - lastStylusActiveMs) < 280L) {
                                    firstEvent.changes.forEach { it.consume() }
                                    return@awaitEachGesture
                                }

                                // Route 1: Stylus ALWAYS draws/erases; Finger draws only when fingerDrawEnabled AND single finger
                                val shouldDraw = isStylus ||
                                    (cfg.fingerDrawEnabled && firstEvent.changes.count { it.pressed } == 1)

                                if (shouldDraw) {
                                    flingJob?.cancel()
                                    zoomAnimJob?.cancel()

                                    val startScreen = firstChange.position
                                    val hit = screenToPagePoint(startScreen, curLayout, scale, offsetX, offsetY)

                                    var drawingPageIdx = hit?.first ?: -1
                                    var drawingActive = drawingPageIdx >= 0
                                    var isErasing = isStylusEraser || cfg.tool == AnnotationTool.ERASER
                                    var recordedEraseUndo = false
                                    var switchedToMultiTouchNav = false
                                    val inkPointerId = firstChange.id

                                    if (drawingActive && hit != null) {
                                        if (isStylus) lastStylusActiveMs = nowMs
                                        if (isErasing) {
                                            if (annotationStore.eraseNear(drawingPageIdx, hit.second.x, hit.second.y, recordUndoBeforeErase = true)) {
                                                recordedEraseUndo = true
                                            }
                                        } else {
                                            val isHighlighter = cfg.tool == AnnotationTool.HIGHLIGHTER
                                            val strokeWidth = if (isHighlighter) {
                                                maxOf(cfg.strokeWidth, 14f)
                                            } else {
                                                cfg.strokeWidth
                                            }
                                            activeStrokePage = drawingPageIdx
                                            activeStroke = StrokeData(
                                                colorValue = cfg.color.value,
                                                width = strokeWidth,
                                                isEraser = false,
                                                isHighlighter = isHighlighter,
                                                points = listOf(hit.second)
                                            )
                                        }
                                        firstChange.consume()
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Exit) {
                                            activeStroke = null
                                            activeStrokePage = -1
                                            return@awaitEachGesture
                                        }
                                        val pressedChanges = event.changes.filter { it.pressed }

                                        // Palm rejection: if a stylus enters while finger was drawing, cancel finger stroke immediately
                                        if (!isStylus && pressedChanges.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser }) {
                                            activeStroke = null
                                            activeStrokePage = -1
                                            lastStylusActiveMs = System.currentTimeMillis()
                                            return@awaitEachGesture
                                        }

                                        // If user places a second finger while Finger-Draw is on, smoothly promote to pinch/pan!
                                        if (!isStylus && pressedChanges.size >= 2) {
                                            activeStroke = null
                                            activeStrokePage = -1
                                            switchedToMultiTouchNav = true
                                            break
                                        }

                                        val tracked = event.changes.firstOrNull { it.id == inkPointerId }
                                        if (tracked == null || !tracked.pressed) {
                                            if (isStylus) lastStylusActiveMs = System.currentTimeMillis()
                                            break
                                        }

                                        if (drawingActive && drawingPageIdx >= 0) {
                                            if (isStylus) lastStylusActiveMs = System.currentTimeMillis()
                                            val page = curLayout.pages.getOrNull(drawingPageIdx)
                                            if (page != null) {
                                                val samples = collectHistoricalAndCurrent(tracked)
                                                if (isErasing) {
                                                    for (samplePos in samples) {
                                                        val pt = screenToSpecificPagePoint(
                                                            samplePos, curLayout.pageLeft, curLayout.pageWidth,
                                                            page, scale, offsetX, offsetY
                                                        )
                                                        if (annotationStore.eraseNear(
                                                                drawingPageIdx,
                                                                pt.x,
                                                                pt.y,
                                                                recordUndoBeforeErase = !recordedEraseUndo
                                                            )
                                                        ) {
                                                            recordedEraseUndo = true
                                                        }
                                                    }
                                                } else {
                                                    val newPoints = samples.map { samplePos ->
                                                        screenToSpecificPagePoint(
                                                            samplePos, curLayout.pageLeft, curLayout.pageWidth,
                                                            page, scale, offsetX, offsetY
                                                        )
                                                    }
                                                    activeStroke = activeStroke?.let { cur ->
                                                        val filtered = ArrayList<PointData>(newPoints.size)
                                                        var prev = cur.points.last()
                                                        for (np in newPoints) {
                                                            if (hypot((np.x - prev.x).toDouble(), (np.y - prev.y).toDouble()) >= 0.0018) {
                                                                filtered.add(np)
                                                                prev = np
                                                            }
                                                        }
                                                        if (filtered.isEmpty()) cur else cur.copy(points = cur.points + filtered)
                                                    }
                                                }
                                            }
                                            tracked.consume()
                                        }
                                    }

                                    if (!switchedToMultiTouchNav) {
                                        val finished = activeStroke
                                        val targetPage = activeStrokePage
                                        activeStroke = null
                                        activeStrokePage = -1
                                        if (finished != null && targetPage >= 0) {
                                            annotationStore.commitStroke(targetPage, finished)
                                        }
                                        return@awaitEachGesture
                                    }
                                }

                                // Route 2: Unified 2D Navigation (1-finger pan/scroll/fling/double-tap + 2-finger focal pinch-zoom)
                                flingJob?.cancel()
                                zoomAnimJob?.cancel()

                                val velocityTracker = VelocityTracker()
                                val downPos = firstChange.position
                                val downTime = System.currentTimeMillis()
                                var totalDragDist = 0f
                                var didPinch = false
                                var prevCentroid = firstChange.position
                                var prevSpan = 0f
                                var prevPressedCount = 1

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    // If a stylus touches mid-scroll, yield immediately to stylus on next gesture
                                    if (pressed.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser }) {
                                        lastStylusActiveMs = System.currentTimeMillis()
                                        break
                                    }

                                    val centroid = calculateCentroid(pressed)
                                    val span = if (pressed.size >= 2) calculateSpan(pressed, centroid) else 0f

                                    if (pressed.size != prevPressedCount) {
                                        // Finger count changed — reset baseline cleanly so viewport never jumps!
                                        prevCentroid = centroid
                                        prevSpan = span
                                        prevPressedCount = pressed.size
                                        pressed.forEach { it.consume() }
                                        continue
                                    }

                                    val panDelta = centroid - prevCentroid
                                    totalDragDist += hypot(panDelta.x.toDouble(), panDelta.y.toDouble()).toFloat()

                                    val zoomDelta = if (pressed.size >= 2 && prevSpan > 12f && span > 12f) {
                                        didPinch = true
                                        (span / prevSpan).coerceIn(0.85f, 1.18f)
                                    } else {
                                        1f
                                    }

                                    if (abs(zoomDelta - 1f) > 0.001f || totalDragDist > 2f) {
                                        if (highDpiTiles.isNotEmpty()) highDpiTiles.clear()
                                        val oldScale = scale
                                        val newScale = (oldScale * zoomDelta).coerceIn(1f, 4.5f)
                                        val scaleRatio = newScale / oldScale

                                        // Anchor pinch zoom cleanly around centroid
                                        val rawX = centroid.x - (centroid.x - offsetX) * scaleRatio + panDelta.x
                                        val rawY = centroid.y - (centroid.y - offsetY) * scaleRatio + panDelta.y
                                        val (cx, cy) = clampOffsets(newScale, rawX, rawY, latestLayout)
                                        scale = newScale
                                        offsetX = cx
                                        offsetY = cy
                                        updateLogicalAnchorFromCamera(latestLayout, newScale, cy)
                                    }

                                    if (pressed.size == 1 && !didPinch) {
                                        velocityTracker.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                                    }

                                    prevCentroid = centroid
                                    prevSpan = span
                                    pressed.forEach { it.consume() }
                                }

                                val upTime = System.currentTimeMillis()
                                val isTap = !didPinch && totalDragDist < 16f && (upTime - downTime) < 260L

                                if (isTap) {
                                    val sinceLastTap = upTime - lastTapTimeMs
                                    val distFromLast = hypot(
                                        (downPos.x - lastTapPos.x).toDouble(),
                                        (downPos.y - lastTapPos.y).toDouble()
                                    )
                                    if (sinceLastTap in 40L..320L && distFromLast < 90.0) {
                                        // Double-tap smart zoom (1.0x <-> 2.25x centered on tap point)
                                        lastTapTimeMs = 0L
                                        val startScale = scale
                                        val targetScale = if (startScale > 1.25f) 1f else 2.25f
                                        val startX = offsetX
                                        val startY = offsetY
                                        val ratio = targetScale / startScale
                                        val rawTargetX = downPos.x - (downPos.x - startX) * ratio
                                        val rawTargetY = downPos.y - (downPos.y - startY) * ratio
                                        val (endX, endY) = clampOffsets(targetScale, rawTargetX, rawTargetY, latestLayout)

                                        highDpiTiles.clear()
                                        zoomAnimJob = scope.launch {
                                            val anim = Animatable(0f)
                                            anim.animateTo(1f, animationSpec = tween(220)) {
                                                val t = value
                                                scale = startScale + (targetScale - startScale) * t
                                                offsetX = startX + (endX - startX) * t
                                                offsetY = startY + (endY - startY) * t
                                                updateLogicalAnchorFromCamera(latestLayout, scale, offsetY)
                                            }
                                            cameraSettledVersion++
                                        }
                                    } else {
                                        lastTapTimeMs = upTime
                                        lastTapPos = downPos
                                    }
                                } else if (!didPinch) {
                                    // Smooth inertial fling
                                    val velocity = velocityTracker.calculateVelocity()
                                    val vx = if (scale > 1.01f) velocity.x else 0f
                                    val vy = velocity.y
                                    if (abs(vx) > 120f || abs(vy) > 120f) {
                                        flingJob = scope.launch {
                                            val decay = exponentialDecay<Float>(frictionMultiplier = 1.6f)
                                            val animX = Animatable(offsetX)
                                            val animY = Animatable(offsetY)
                                            val jobX = launch {
                                                if (abs(vx) > 120f) {
                                                    animX.animateDecay(vx, decay) {
                                                        val (cx, _) = clampOffsets(scale, value, offsetY, latestLayout)
                                                        offsetX = cx
                                                    }
                                                }
                                            }
                                            val jobY = launch {
                                                if (abs(vy) > 120f) {
                                                    animY.animateDecay(vy, decay) {
                                                        val (_, cy) = clampOffsets(scale, offsetX, value, latestLayout)
                                                        offsetY = cy
                                                        updateLogicalAnchorFromCamera(latestLayout, scale, cy)
                                                    }
                                                }
                                            }
                                            jobX.join()
                                            jobY.join()
                                            cameraSettledVersion++
                                        }
                                    } else {
                                        cameraSettledVersion++
                                    }
                                } else {
                                    cameraSettledVersion++
                                }
                            }
                        }
                ) {
                    // Read cacheRevision so Canvas redraws as soon as newly rendered base bitmaps arrive
                    @Suppress("UNUSED_VARIABLE")
                    val rev = revision

                    val paperFallback = when (readingFilter) {
                        PdfReadingFilter.NIGHT -> Color(0xFF141D26)
                        PdfReadingFilter.SEPIA -> Color(0xFFF5ECD8)
                        PdfReadingFilter.ORIGINAL -> Color.White
                    }

                    for (idx in visiblePageRange) {
                        val page = layout.pages.getOrNull(idx) ?: continue
                        val dstLeft = layout.pageLeft * scale + offsetX
                        val dstTop = page.top * scale + offsetY
                        val dstWidth = layout.pageWidth * scale
                        val dstHeight = page.height * scale

                        // Crisp page card background
                        drawRect(
                            color = paperFallback,
                            topLeft = Offset(dstLeft, dstTop),
                            size = Size(dstWidth, dstHeight)
                        )

                        // Tier 1: Fast base bitmap (filtered for Sepia/Night)
                        val baseBmp = rendererState.peekBaseBitmap(idx)
                        if (baseBmp != null && !baseBmp.isRecycled) {
                            drawImage(
                                image = baseBmp.asImageBitmap(),
                                dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                                dstSize = IntSize(dstWidth.roundToInt().coerceAtLeast(1), dstHeight.roundToInt().coerceAtLeast(1)),
                                colorFilter = pageColorFilter
                            )
                        }

                        // Tier 2: Crisp cropped High-DPI viewport tile overlaid cleanly when zoomed in
                        val tile = highDpiTiles[idx]
                        if (tile != null && !tile.bitmap.isRecycled) {
                            val tileLeft = dstLeft + tile.normLeft * dstWidth
                            val tileTop = dstTop + tile.normTop * dstHeight
                            val tileW = (tile.normRight - tile.normLeft) * dstWidth
                            val tileH = (tile.normBottom - tile.normTop) * dstHeight
                            drawImage(
                                image = tile.bitmap.asImageBitmap(),
                                dstOffset = IntOffset(tileLeft.roundToInt(), tileTop.roundToInt()),
                                dstSize = IntSize(tileW.roundToInt().coerceAtLeast(1), tileH.roundToInt().coerceAtLeast(1)),
                                colorFilter = pageColorFilter
                            )
                        }

                        // Vector ink overlay (NEVER color-inverted so your pen/highlighter colors stay accurate!)
                        val savedStrokes = annotationStore.strokesByPage[idx].orEmpty()
                        val inFlight = if (activeStrokePage == idx) activeStroke else null
                        drawSmoothPageStrokes(
                            strokes = savedStrokes,
                            activeStroke = inFlight,
                            pageLeft = dstLeft,
                            pageTop = dstTop,
                            pageWidth = dstWidth,
                            pageHeight = dstHeight,
                            isNightFilter = isNightFilter
                        )
                    }
                }

                // Minimal zoom reset pill (only visible when zoomed in)
                AnimatedVisibility(
                    visible = scale > 1.05f,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Surface(
                        onClick = { controller.resetZoom() },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "${(scale * 100).roundToInt()}%",
                            style = MonoTabularSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun collectHistoricalAndCurrent(change: PointerInputChange): List<Offset> {
    val hist = change.historical
    if (hist.isEmpty()) return listOf(change.position)
    val result = ArrayList<Offset>(hist.size + 1)
    for (item in hist) {
        result.add(item.position)
    }
    result.add(change.position)
    return result
}

private fun calculateCentroid(changes: List<PointerInputChange>): Offset {
    var sumX = 0f
    var sumY = 0f
    for (c in changes) {
        sumX += c.position.x
        sumY += c.position.y
    }
    val count = changes.size.coerceAtLeast(1)
    return Offset(sumX / count, sumY / count)
}

private fun calculateSpan(changes: List<PointerInputChange>, centroid: Offset): Float {
    var sum = 0f
    for (c in changes) {
        sum += hypot((c.position.x - centroid.x).toDouble(), (c.position.y - centroid.y).toDouble()).toFloat()
    }
    return (sum / changes.size.coerceAtLeast(1)) * 2f
}

private fun screenToPagePoint(
    screenPos: Offset,
    layout: DocumentLayout,
    scale: Float,
    offsetX: Float,
    offsetY: Float
): Pair<Int, PointData>? {
    if (layout.pages.isEmpty() || scale <= 0f) return null
    val docX = (screenPos.x - offsetX) / scale
    val docY = (screenPos.y - offsetY) / scale
    val page = layout.pages.firstOrNull { docY >= it.top && docY <= it.bottom } ?: return null
    val nx = ((docX - layout.pageLeft) / layout.pageWidth).coerceIn(0f, 1f)
    val ny = ((docY - page.top) / page.height).coerceIn(0f, 1f)
    return page.index to PointData(nx, ny)
}

private fun screenToSpecificPagePoint(
    screenPos: Offset,
    pageLeft: Float,
    pageWidth: Float,
    page: PageLayoutBox,
    scale: Float,
    offsetX: Float,
    offsetY: Float
): PointData {
    val docX = (screenPos.x - offsetX) / scale
    val docY = (screenPos.y - offsetY) / scale
    val nx = ((docX - pageLeft) / pageWidth).coerceIn(0f, 1f)
    val ny = ((docY - page.top) / page.height).coerceIn(0f, 1f)
    return PointData(nx, ny)
}
