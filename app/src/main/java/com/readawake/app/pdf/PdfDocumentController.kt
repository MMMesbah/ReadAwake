package com.readawake.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface PdfOpenResult {
    data class Success(
        val title: String,
        val pageCount: Int,
        val defaultAspectRatio: Float
    ) : PdfOpenResult

    data object PasswordProtected : PdfOpenResult
    data object CorruptedOrUnsupported : PdfOpenResult
    data object FileNotAccessible : PdfOpenResult
}

/**
 * Thread-safe wrapper around Android's native [PdfRenderer] with seekable temp-file
 * fallback for streaming URIs and a memory-bounded [LruCache] for rendered page bitmaps.
 */
class PdfDocumentController(context: Context) {

    private val appContext = context.applicationContext
    private val renderMutex = Mutex()

    private val bitmapCache: LruCache<Int, Bitmap> = createBitmapCache()
    private val aspectRatioCache = mutableMapOf<Int, Float>()

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var tempCopyFile: File? = null

    @Volatile
    private var isClosed = false

    @Volatile
    var pageCount: Int = 0
        private set

    suspend fun open(uri: Uri): PdfOpenResult = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            closeLocked()
            isClosed = false
            cleanupStaleTempFiles()

            val displayTitle = queryDisplayName(uri)
            val initialPfd = try {
                appContext.contentResolver.openFileDescriptor(uri, "r")
            } catch (_: SecurityException) {
                return@withContext PdfOpenResult.FileNotAccessible
            } catch (_: IOException) {
                return@withContext PdfOpenResult.FileNotAccessible
            } catch (_: IllegalArgumentException) {
                return@withContext PdfOpenResult.FileNotAccessible
            } ?: return@withContext PdfOpenResult.FileNotAccessible

            var activePfd: ParcelFileDescriptor = initialPfd
            var activeTempFile: File? = null

            val openedRenderer = try {
                PdfRenderer(activePfd)
            } catch (_: SecurityException) {
                activePfd.closeQuietly()
                return@withContext PdfOpenResult.PasswordProtected
            } catch (e: Exception) {
                activePfd.closeQuietly()
                if (e is IllegalArgumentException || e is IOException) {
                    val copied = copyUriToTempFile(uri)
                        ?: return@withContext PdfOpenResult.CorruptedOrUnsupported
                    activeTempFile = copied
                    val seekablePfd = try {
                        ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                    } catch (_: IOException) {
                        copied.delete()
                        return@withContext PdfOpenResult.FileNotAccessible
                    }
                    activePfd = seekablePfd
                    try {
                        PdfRenderer(seekablePfd)
                    } catch (_: SecurityException) {
                        seekablePfd.closeQuietly()
                        copied.delete()
                        return@withContext PdfOpenResult.PasswordProtected
                    } catch (_: Exception) {
                        seekablePfd.closeQuietly()
                        copied.delete()
                        return@withContext PdfOpenResult.CorruptedOrUnsupported
                    }
                } else {
                    return@withContext PdfOpenResult.CorruptedOrUnsupported
                }
            }

            val count = openedRenderer.pageCount
            if (count <= 0) {
                openedRenderer.closeQuietly()
                activePfd.closeQuietly()
                activeTempFile?.delete()
                return@withContext PdfOpenResult.CorruptedOrUnsupported
            }

            val firstAspectRatio = try {
                openedRenderer.openPage(0).use { page ->
                    computeAspectRatio(page.width, page.height).also { ratio ->
                        aspectRatioCache[0] = ratio
                    }
                }
            } catch (_: Exception) {
                DEFAULT_PAGE_ASPECT_RATIO
            }

            fileDescriptor = activePfd
            renderer = openedRenderer
            tempCopyFile = activeTempFile
            pageCount = count

            PdfOpenResult.Success(
                title = displayTitle,
                pageCount = count,
                defaultAspectRatio = firstAspectRatio
            )
        }
    }

    fun getCachedBitmap(pageIndex: Int): Bitmap? = bitmapCache.get(pageIndex)

    fun getCachedAspectRatio(pageIndex: Int): Float? = aspectRatioCache[pageIndex]

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int
    ): Pair<Bitmap, Float>? = withContext(Dispatchers.IO) {
        val cached = bitmapCache.get(pageIndex)
        val cachedRatio = aspectRatioCache[pageIndex]
        if (cached != null && cachedRatio != null) {
            return@withContext cached to cachedRatio
        }

        renderMutex.withLock {
            if (isClosed) return@withContext null
            val activeRenderer = renderer ?: return@withContext null
            if (pageIndex !in 0 until activeRenderer.pageCount) return@withContext null

            val lockedCached = bitmapCache.get(pageIndex)
            val lockedRatio = aspectRatioCache[pageIndex]
            if (lockedCached != null && lockedRatio != null) {
                return@withContext lockedCached to lockedRatio
            }

            try {
                activeRenderer.openPage(pageIndex).use { page ->
                    val pageWidth = page.width.coerceAtLeast(1)
                    val pageHeight = page.height.coerceAtLeast(1)
                    val ratio = computeAspectRatio(pageWidth, pageHeight)
                    aspectRatioCache[pageIndex] = ratio

                    var renderWidth = targetWidthPx.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
                    var renderHeight = (renderWidth * ratio).roundToInt().coerceAtLeast(1)
                    if (renderHeight > MAX_RENDER_HEIGHT_PX) {
                        renderHeight = MAX_RENDER_HEIGHT_PX
                        renderWidth = (renderHeight / ratio).roundToInt().coerceAtLeast(1)
                    }

                    val bitmap = Bitmap.createBitmap(
                        renderWidth,
                        renderHeight,
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    bitmapCache.put(pageIndex, bitmap)
                    bitmap to ratio
                }
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalStateException) {
                null
            } catch (_: OutOfMemoryError) {
                bitmapCache.evictAll()
                null
            }
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            closeLocked()
        }
    }

    fun closeAsync() {
        isClosed = true
        cleanupScope.launch {
            renderMutex.withLock {
                closeLocked()
            }
        }
    }

    private fun closeLocked() {
        isClosed = true
        pageCount = 0
        aspectRatioCache.clear()
        bitmapCache.evictAll()
        renderer?.closeQuietly()
        renderer = null
        fileDescriptor?.closeQuietly()
        fileDescriptor = null
        tempCopyFile?.delete()
        tempCopyFile = null
    }

    private fun copyUriToTempFile(uri: Uri): File? {
        return try {
            val cacheFolder = File(appContext.cacheDir, PDF_CACHE_DIR_NAME).apply { mkdirs() }
            val tempFile = File.createTempFile("readawake_", ".pdf", cacheFolder)
            val copied = appContext.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || tempFile.length() <= 0L) {
                tempFile.delete()
                null
            } else {
                tempFile
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanupStaleTempFiles() {
        val cacheFolder = File(appContext.cacheDir, PDF_CACHE_DIR_NAME)
        if (!cacheFolder.exists()) return
        cacheFolder.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("readawake_")) {
                file.delete()
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        } catch (_: Exception) {
            // Fall back to URI segment if provider rejects projection query.
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Document.pdf"
    }

    private fun computeAspectRatio(width: Int, height: Int): Float =
        (height.toFloat() / width.toFloat().coerceAtLeast(1f)).coerceIn(0.35f, 3.5f)

    private fun PdfRenderer.closeQuietly() {
        try {
            close()
        } catch (_: Exception) {
            // Ignore already-closed renderer.
        }
    }

    private fun ParcelFileDescriptor.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
            // Ignore close failures on cleanup.
        }
    }

    private fun createBitmapCache(): LruCache<Int, Bitmap> {
        val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val cacheBudgetKb = (maxHeapKb / 8).coerceIn(MIN_CACHE_KB, MAX_CACHE_KB)
        return object : LruCache<Int, Bitmap>(cacheBudgetKb) {
            override fun sizeOf(key: Int, value: Bitmap): Int =
                (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private companion object {
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        const val PDF_CACHE_DIR_NAME = "pdf_cache"
        const val DEFAULT_PAGE_ASPECT_RATIO = 1.414f
        const val MIN_RENDER_WIDTH_PX = 720
        const val MAX_RENDER_WIDTH_PX = 1440
        const val MAX_RENDER_HEIGHT_PX = 2400
        const val MIN_CACHE_KB = 8 * 1024
        const val MAX_CACHE_KB = 64 * 1024
    }
}
