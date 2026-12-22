package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val PdfCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Cropped high-DPI bitmap tile representing the visible portion of a single zoomed PDF page.
 */
data class PdfPageTile(
    val pageIndex: Int,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
    val bitmap: Bitmap
)

/**
 * Two-tier PDF rendering engine:
 *  - Tier 1: Byte-bounded LRU cache of fast screen-width base page bitmaps (+ adjacent prefetch).
 *  - Tier 2: On-demand visible-rect high-DPI cropped tiles rendered with PdfRenderer Matrix clipping.
 */
class PdfRendererState(
    context: Context,
    private val uriString: String
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var isClosed = false

    var pageCount by mutableIntStateOf(0)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var isReady by mutableStateOf(false)
        private set
    var defaultAspectRatio by mutableStateOf(0.707f) // A4 default until page 0 is read
        private set

    // Exact width/height ratio per page; populated progressively without blocking first paint.
    val pageAspectRatios = mutableStateMapOf<Int, Float>()

    // Base cache version counter incremented on bitmap completion to trigger lightweight redraws.
    var cacheRevision by mutableIntStateOf(0)
        private set

    // Byte-bounded LRU cache capped at 40 MB or 1/6 of max heap to prevent OOM on 500-page textbooks.
    private val maxCacheKb: Int = minOf(
        40 * 1024,
        ((Runtime.getRuntime().maxMemory() / 1024L) / 6L).toInt().coerceAtLeast(8 * 1024)
    )

    private val baseBitmapCache = object : LruCache<Int, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    suspend fun open() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (isClosed || renderer != null) return@withLock
            try {
                val uri = Uri.parse(uriString)
                val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
                if (pfd == null) {
                    loadError = "Unable to open PDF file. Permission may have expired."
                    return@withLock
                }
                val pdfRenderer = PdfRenderer(pfd)
                fileDescriptor = pfd
                renderer = pdfRenderer
                pageCount = pdfRenderer.pageCount

                if (pdfRenderer.pageCount > 0) {
                    runCatching {
                        pdfRenderer.openPage(0).use { first ->
                            if (first.height > 0) {
                                val ratio = (first.width.toFloat() / first.height.toFloat()).coerceIn(0.35f, 2.5f)
                                defaultAspectRatio = ratio
                                pageAspectRatios[0] = ratio
                            }
                        }
                    }
                }
                loadError = null
                isReady = true
            } catch (e: Exception) {
                loadError = e.localizedMessage ?: "Failed to open PDF document."
            }
        }
    }

    /**
     * Reads aspect ratios for pages near [centerPage] in small batches so mixed portrait/landscape
     * slide decks never jump while avoiding blocking open() on 600-page books.
     */
    suspend fun ensurePageMetricsNear(centerPage: Int, radius: Int = 12) = withContext(Dispatchers.IO) {
        if (isClosed || pageCount == 0) return@withContext
        val start = (centerPage - radius).coerceAtLeast(0)
        val end = (centerPage + radius).coerceAtMost(pageCount - 1)
        val missing = (start..end).filter { it !in pageAspectRatios }
        if (missing.isEmpty()) return@withContext

        val measured = HashMap<Int, Float>(missing.size)
        mutex.withLock {
            if (isClosed) return@withLock
            val currentRenderer = renderer ?: return@withLock
            for (idx in missing) {
                if (idx !in 0 until currentRenderer.pageCount) continue
                runCatching {
                    currentRenderer.openPage(idx).use { page ->
                        if (page.height > 0) {
                            measured[idx] = (page.width.toFloat() / page.height.toFloat()).coerceIn(0.35f, 2.5f)
                        }
                    }
                }
            }
        }
        if (measured.isNotEmpty()) {
            withContext(Dispatchers.Main) {
                pageAspectRatios.putAll(measured)
            }
        }
    }

    fun aspectRatioFor(pageIndex: Int): Float = pageAspectRatios[pageIndex] ?: defaultAspectRatio

    fun peekBaseBitmap(pageIndex: Int): Bitmap? {
        val cached = baseBitmapCache.get(pageIndex)
        return if (cached != null && !cached.isRecycled) cached else null
    }

    suspend fun getPageBitmap(pageIndex: Int, preferredWidthPx: Int = 1200): Bitmap? {
        peekBaseBitmap(pageIndex)?.let { return it }
        return withContext(Dispatchers.IO) {
            val rendered: Pair<Bitmap, Float>? = mutex.withLock {
                if (isClosed) return@withLock null
                peekBaseBitmap(pageIndex)?.let { return@withLock Pair(it, aspectRatioFor(pageIndex)) }
                val currentRenderer = renderer ?: return@withLock null
                if (pageIndex !in 0 until currentRenderer.pageCount) return@withLock null

                runCatching {
                    currentRenderer.openPage(pageIndex).use { page ->
                        val ratio = if (page.height > 0) {
                            (page.width.toFloat() / page.height.toFloat()).coerceIn(0.35f, 2.5f)
                        } else defaultAspectRatio
                        val targetWidth = preferredWidthPx.coerceIn(720, 1440)
                        val targetHeight = (targetWidth / ratio).toInt().coerceAtLeast(1)

                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        baseBitmapCache.put(pageIndex, bmp)
                        Pair(bmp, ratio)
                    }
                }.getOrNull()
            }
            if (rendered != null) {
                withContext(Dispatchers.Main) {
                    if (pageAspectRatios[pageIndex] == null) {
                        pageAspectRatios[pageIndex] = rendered.second
                    }
                    cacheRevision++
                }
                rendered.first
            } else {
                null
            }
        }
    }

    /**
     * Renders a crisp native-DPI cropped tile for only the visible normalized rectangle
     * [normLeft..normRight, normTop..normBottom] of [pageIndex].
     */
    suspend fun renderHighDpiTile(
        pageIndex: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        outputWidthPx: Int,
        outputHeightPx: Int
    ): PdfPageTile? = withContext(Dispatchers.IO) {
        val nl = normLeft.coerceIn(0f, 1f)
        val nt = normTop.coerceIn(0f, 1f)
        val nr = normRight.coerceIn(nl, 1f)
        val nb = normBottom.coerceIn(nt, 1f)
        val spanX = nr - nl
        val spanY = nb - nt
        if (spanX < 0.02f || spanY < 0.02f) return@withContext null

        val maxTileSide = 1600
        var w = outputWidthPx.coerceAtLeast(64)
        var h = outputHeightPx.coerceAtLeast(64)
        if (w > maxTileSide || h > maxTileSide) {
            val downscale = minOf(maxTileSide.toFloat() / w, maxTileSide.toFloat() / h)
            w = (w * downscale).toInt().coerceAtLeast(64)
            h = (h * downscale).toInt().coerceAtLeast(64)
        }

        mutex.withLock {
            if (isClosed) return@withLock null
            val currentRenderer = renderer ?: return@withLock null
            if (pageIndex !in 0 until currentRenderer.pageCount) return@withLock null

            runCatching {
                currentRenderer.openPage(pageIndex).use { page ->
                    val pw = page.width.toFloat().coerceAtLeast(1f)
                    val ph = page.height.toFloat().coerceAtLeast(1f)
                    val sx = w.toFloat() / (spanX * pw)
                    val sy = h.toFloat() / (spanY * ph)
                    val matrix = Matrix().apply {
                        postTranslate(-nl * pw, -nt * ph)
                        postScale(sx, sy)
                    }
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    PdfPageTile(
                        pageIndex = pageIndex,
                        normLeft = nl,
                        normTop = nt,
                        normRight = nr,
                        normBottom = nb,
                        bitmap = bmp
                    )
                }
            }.getOrNull()
        }
    }

    suspend fun capturePageCopy(pageIndex: Int): Bitmap? {
        val original = getPageBitmap(pageIndex) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                if (!original.isRecycled) original.copy(Bitmap.Config.ARGB_8888, false) else null
            }.getOrNull()
        }
    }

    fun closeAsync() {
        PdfCleanupScope.launch { close() }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (isClosed) return@withLock
            isClosed = true
            baseBitmapCache.evictAll()
            runCatching { renderer?.close() }
            runCatching { fileDescriptor?.close() }
            renderer = null
            fileDescriptor = null
        }
    }
}
