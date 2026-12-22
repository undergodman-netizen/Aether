package com.example.ui.components

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.data.PdfAnnotationDao
import com.example.data.PdfAnnotationEntity
import com.example.model.PdfReadingFilter
import com.example.model.StrokeData
import com.example.model.StrokeJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

private val AnnotationPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Manages per-page PDF ink strokes in memory with Room persistence and Undo/Redo history.
 */
class PdfAnnotationStore(
    private val pdfUri: String,
    private val annotationDao: PdfAnnotationDao,
    private val scope: CoroutineScope
) {
    val strokesByPage = mutableStateMapOf<Int, SnapshotStateList<StrokeData>>()
    private val redoByPage = mutableMapOf<Int, ArrayDeque<List<StrokeData>>>()
    private val undoByPage = mutableMapOf<Int, ArrayDeque<List<StrokeData>>>()
    private val loadedPages = mutableSetOf<Int>()
    private val persistMutex = Mutex()
    private val latestPendingJson = ConcurrentHashMap<Int, String>()

    fun ensurePageLoaded(pageIndex: Int) {
        if (pageIndex < 0 || !loadedPages.add(pageIndex)) return
        scope.launch(Dispatchers.IO) {
            val saved = runCatching { annotationDao.getAnnotations(pdfUri, pageIndex) }.getOrNull()
            val decoded = if (saved != null && saved.annotationsJson.isNotBlank()) {
                runCatching {
                    StrokeJson.decodeFromString<List<StrokeData>>(saved.annotationsJson)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (decoded.isEmpty()) return@launch

            withContext(Dispatchers.Main) {
                val list = strokesByPage.getOrPut(pageIndex) { mutableStateListOf() }
                if (list.isEmpty()) {
                    list.addAll(decoded)
                } else {
                    // User began drawing before DB load finished: preserve saved strokes underneath.
                    val newlyDrawn = list.toList()
                    list.clear()
                    list.addAll(decoded)
                    list.addAll(newlyDrawn)
                    undoByPage[pageIndex]?.let { stack ->
                        val updated = ArrayDeque<List<StrokeData>>(stack.size)
                        stack.forEach { snap -> updated.addLast(decoded + snap) }
                        stack.clear()
                        stack.addAll(updated)
                    }
                    persistPage(pageIndex, list.toList())
                }
            }
        }
    }

    fun getStrokes(pageIndex: Int): List<StrokeData> = strokesByPage[pageIndex].orEmpty()

    fun commitStroke(pageIndex: Int, stroke: StrokeData) {
        if (stroke.points.isEmpty()) return
        val list = strokesByPage.getOrPut(pageIndex) { mutableStateListOf() }
        pushUndoSnapshot(pageIndex, list.toList())
        list.add(stroke)
        redoByPage[pageIndex]?.clear()
        persistPage(pageIndex, list.toList())
    }

    /**
     * Erases strokes near (normX, normY) on [pageIndex].
     * Snapshots undo history once per erase gesture via [recordUndoBeforeErase].
     */
    fun eraseNear(
        pageIndex: Int,
        normX: Float,
        normY: Float,
        recordUndoBeforeErase: Boolean,
        threshold: Float = 0.026f
    ): Boolean {
        val list = strokesByPage[pageIndex] ?: return false
        if (list.isEmpty()) return false

        val hitIndices = ArrayList<Int>()
        for (i in list.indices) {
            val stroke = list[i]
            val effectiveThreshold = threshold + (stroke.width / 1200f)
            val hit = stroke.points.any { pt ->
                hypot((pt.x - normX).toDouble(), (pt.y - normY).toDouble()) <= effectiveThreshold
            }
            if (hit) hitIndices.add(i)
        }
        if (hitIndices.isEmpty()) return false

        if (recordUndoBeforeErase) {
            pushUndoSnapshot(pageIndex, list.toList())
            redoByPage[pageIndex]?.clear()
        }
        for (i in hitIndices.asReversed()) {
            list.removeAt(i)
        }
        persistPage(pageIndex, list.toList())
        return true
    }

    fun undo(pageIndex: Int): Boolean {
        val undoStack = undoByPage[pageIndex] ?: return false
        if (undoStack.isEmpty()) return false

        val list = strokesByPage.getOrPut(pageIndex) { mutableStateListOf() }
        val redoStack = redoByPage.getOrPut(pageIndex) { ArrayDeque() }
        redoStack.addLast(list.toList())

        val previous = undoStack.removeLast()
        list.clear()
        list.addAll(previous)
        persistPage(pageIndex, previous)
        return true
    }

    fun redo(pageIndex: Int): Boolean {
        val redoStack = redoByPage[pageIndex] ?: return false
        if (redoStack.isEmpty()) return false

        val list = strokesByPage.getOrPut(pageIndex) { mutableStateListOf() }
        pushUndoSnapshot(pageIndex, list.toList())

        val restored = redoStack.removeLast()
        list.clear()
        list.addAll(restored)
        persistPage(pageIndex, restored)
        return true
    }

    fun clearPage(pageIndex: Int) {
        val list = strokesByPage[pageIndex] ?: return
        if (list.isEmpty()) return
        pushUndoSnapshot(pageIndex, list.toList())
        redoByPage[pageIndex]?.clear()
        list.clear()
        persistPage(pageIndex, emptyList())
    }

    private fun pushUndoSnapshot(pageIndex: Int, snapshot: List<StrokeData>) {
        val stack = undoByPage.getOrPut(pageIndex) { ArrayDeque() }
        stack.addLast(snapshot)
        while (stack.size > 40) {
            stack.removeFirst()
        }
    }

    private fun persistPage(pageIndex: Int, snapshot: List<StrokeData>) {
        val json = runCatching { StrokeJson.encodeToString(snapshot) }.getOrNull() ?: return
        latestPendingJson[pageIndex] = json
        AnnotationPersistScope.launch {
            persistMutex.withLock {
                val latest = latestPendingJson.remove(pageIndex) ?: return@withLock
                runCatching {
                    annotationDao.insertAnnotation(
                        PdfAnnotationEntity(
                            pdfUri = pdfUri,
                            pageNumber = pageIndex,
                            annotationsJson = latest
                        )
                    )
                }
            }
        }
    }
}

/**
 * Renders smooth quadratic Bézier strokes on a page rect, using true BlendMode.Multiply
 * for highlighters on light/sepia pages so black textbook text stays razor-sharp.
 */
fun DrawScope.drawSmoothPageStrokes(
    strokes: List<StrokeData>,
    activeStroke: StrokeData?,
    pageLeft: Float,
    pageTop: Float,
    pageWidth: Float,
    pageHeight: Float,
    isNightFilter: Boolean
) {
    if (strokes.isEmpty() && activeStroke == null) return
    if (pageWidth <= 0f || pageHeight <= 0f) return

    // Scale stroke widths proportionally to the rendered page width so ink weight is consistent across zoom & screens.
    val widthFactor = (pageWidth / 360f).coerceAtLeast(0.5f)
    val allStrokes = if (activeStroke != null) strokes + activeStroke else strokes

    withTransform({
        clipRect(
            left = pageLeft,
            top = pageTop,
            right = pageLeft + pageWidth,
            bottom = pageTop + pageHeight
        )
    }) {
        // Pass 1: Highlighter strokes (Multiply blend on light/sepia keeps black text sharp; clean translucent on Night)
        val highlighters = allStrokes.filter { !it.isEraser && it.isHighlighter && it.points.isNotEmpty() }
        if (highlighters.isNotEmpty()) {
            val blend = if (isNightFilter) BlendMode.SrcOver else BlendMode.Multiply
            val layerBounds = Rect(pageLeft, pageTop, pageLeft + pageWidth, pageTop + pageHeight)
            val layerPaint = Paint()
            drawContext.canvas.saveLayer(layerBounds, layerPaint)
            highlighters.forEach { stroke ->
                val baseColor = Color(stroke.colorValue)
                val highlightColor = if (isNightFilter) {
                    baseColor.copy(alpha = 0.34f)
                } else {
                    baseColor.copy(alpha = 0.42f)
                }
                drawSingleSmoothStroke(
                    stroke = stroke,
                    color = highlightColor,
                    strokeWidthPx = stroke.width * widthFactor,
                    pageLeft = pageLeft,
                    pageTop = pageTop,
                    pageWidth = pageWidth,
                    pageHeight = pageHeight,
                    blendMode = blend,
                    cap = StrokeCap.Butt
                )
            }
            drawContext.canvas.restore()
        }

        // Pass 2: Pen strokes (crisp opaque smooth quadratic Bézier curves)
        allStrokes.forEach { stroke ->
            if (stroke.isEraser || stroke.isHighlighter || stroke.points.isEmpty()) return@forEach
            drawSingleSmoothStroke(
                stroke = stroke,
                color = Color(stroke.colorValue),
                strokeWidthPx = stroke.width * widthFactor,
                pageLeft = pageLeft,
                pageTop = pageTop,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                blendMode = BlendMode.SrcOver,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawSingleSmoothStroke(
    stroke: StrokeData,
    color: Color,
    strokeWidthPx: Float,
    pageLeft: Float,
    pageTop: Float,
    pageWidth: Float,
    pageHeight: Float,
    blendMode: BlendMode,
    cap: StrokeCap
) {
    val pts = stroke.points
    if (pts.size == 1) {
        val p = pts[0]
        drawCircle(
            color = color,
            radius = (strokeWidthPx / 2f).coerceAtLeast(1.5f),
            center = Offset(pageLeft + p.x * pageWidth, pageTop + p.y * pageHeight),
            blendMode = blendMode
        )
        return
    }

    val path = Path().apply {
        val p0 = pts[0]
        var prevX = pageLeft + p0.x * pageWidth
        var prevY = pageTop + p0.y * pageHeight
        moveTo(prevX, prevY)

        if (pts.size == 2) {
            val p1 = pts[1]
            lineTo(pageLeft + p1.x * pageWidth, pageTop + p1.y * pageHeight)
        } else {
            for (i in 1 until pts.size) {
                val curX = pageLeft + pts[i].x * pageWidth
                val curY = pageTop + pts[i].y * pageHeight
                val midX = (prevX + curX) * 0.5f
                val midY = (prevY + curY) * 0.5f
                quadraticTo(prevX, prevY, midX, midY)
                prevX = curX
                prevY = curY
            }
            lineTo(prevX, prevY)
        }
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx.coerceAtLeast(1.5f),
            cap = cap,
            join = StrokeJoin.Round
        ),
        blendMode = blendMode
    )
}

/**
 * Low-glare color matrix applied strictly to PDF page bitmaps (leaving user ink untouched).
 */
fun pdfReadingColorFilter(filter: PdfReadingFilter): ColorFilter? = when (filter) {
    PdfReadingFilter.ORIGINAL -> null
    PdfReadingFilter.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0f, 0f, 0f, 6f,
                0f, 0.91f, 0f, 0f, 2f,
                0f, 0f, 0.78f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    PdfReadingFilter.NIGHT -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.84f, 0f, 0f, 0f, 232f,
                0f, -0.82f, 0f, 0f, 236f,
                0f, 0f, -0.78f, 0f, 240f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}
