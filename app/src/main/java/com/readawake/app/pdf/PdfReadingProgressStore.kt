package com.readawake.app.pdf

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * Pure helper functions for PDF page indexing, bounds validation, and jump-to-page parsing.
 */
object PdfPageUtils {

    fun clampPageIndex(pageIndex: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return pageIndex.coerceIn(0, pageCount - 1)
    }

    /**
     * Parses a 1-based user input string (e.g. "5") into a 0-based page index,
     * returning `null` if blank, non-numeric, or outside `1..pageCount`.
     */
    fun parseJumpToPage(input: String, pageCount: Int): Int? {
        if (pageCount <= 0) return null
        val oneBased = input.trim().toIntOrNull() ?: return null
        if (oneBased !in 1..pageCount) return null
        return oneBased - 1
    }

    fun documentKey(documentUri: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(documentUri.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    /**
     * Computes `width / height` aspect ratio matching Compose's `Modifier.aspectRatio`.
     */
    fun computeWidthToHeightRatio(pageWidth: Int, pageHeight: Int): Float =
        (pageWidth.toFloat() / pageHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.28f, 3.0f)

    /**
     * Computes bounded bitmap render dimensions preserving the page's natural orientation.
     */
    fun computeRenderDimensions(
        pageWidth: Int,
        pageHeight: Int,
        targetWidthPx: Int,
        minWidthPx: Int = 720,
        maxWidthPx: Int = 1440,
        maxHeightPx: Int = 2400
    ): Pair<Int, Int> {
        val widthToHeight = computeWidthToHeightRatio(pageWidth, pageHeight)
        var renderWidth = targetWidthPx.coerceIn(minWidthPx, maxWidthPx)
        var renderHeight = kotlin.math.round(renderWidth / widthToHeight).toInt().coerceAtLeast(1)
        if (renderHeight > maxHeightPx) {
            renderHeight = maxHeightPx
            renderWidth = kotlin.math.round(renderHeight * widthToHeight).toInt().coerceAtLeast(1)
        }
        return renderWidth to renderHeight
    }
}

interface PdfPreferencesBackend {
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

/**
 * Persists last-read page indices per document URI and reader preferences (night reading mode).
 */
class PdfReadingProgressStore internal constructor(
    private val backend: PdfPreferencesBackend
) {

    constructor(context: Context) : this(
        SharedPreferencesPdfBackend(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    fun getLastPage(documentUri: String, pageCount: Int): Int {
        val key = pageKey(documentUri)
        val saved = backend.getInt(key, 0)
        return PdfPageUtils.clampPageIndex(saved, pageCount)
    }

    fun saveLastPage(documentUri: String, pageIndex: Int, pageCount: Int) {
        val clamped = PdfPageUtils.clampPageIndex(pageIndex, pageCount)
        backend.putInt(pageKey(documentUri), clamped)
    }

    fun isNightReadingModeEnabled(): Boolean =
        backend.getBoolean(KEY_NIGHT_READING_MODE, false)

    fun setNightReadingModeEnabled(enabled: Boolean) {
        backend.putBoolean(KEY_NIGHT_READING_MODE, enabled)
    }

    private fun pageKey(documentUri: String): String =
        "$KEY_PAGE_PREFIX${PdfPageUtils.documentKey(documentUri)}"

    private companion object {
        const val PREFS_NAME = "read_awake_pdf_prefs"
        const val KEY_PAGE_PREFIX = "last_page_"
        const val KEY_NIGHT_READING_MODE = "night_reading_mode"
    }
}

private class SharedPreferencesPdfBackend(
    private val prefs: SharedPreferences
) : PdfPreferencesBackend {

    override fun getInt(key: String, defaultValue: Int): Int =
        prefs.getInt(key, defaultValue)

    override fun putInt(key: String, value: Int) {
        prefs.edit { putInt(key, value) }
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
    }
}
