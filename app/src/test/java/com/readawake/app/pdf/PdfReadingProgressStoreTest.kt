package com.readawake.app.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfReadingProgressStoreTest {

    @Test
    fun `clampPageIndex enforces valid bounds`() {
        assertEquals(0, PdfPageUtils.clampPageIndex(-3, 10))
        assertEquals(0, PdfPageUtils.clampPageIndex(0, 10))
        assertEquals(4, PdfPageUtils.clampPageIndex(4, 10))
        assertEquals(9, PdfPageUtils.clampPageIndex(10, 10))
        assertEquals(9, PdfPageUtils.clampPageIndex(99, 10))
        assertEquals(0, PdfPageUtils.clampPageIndex(5, 0))
    }

    @Test
    fun `parseJumpToPage converts 1-based input and rejects invalid pages`() {
        assertEquals(0, PdfPageUtils.parseJumpToPage("1", 12))
        assertEquals(11, PdfPageUtils.parseJumpToPage("12", 12))
        assertEquals(3, PdfPageUtils.parseJumpToPage("  4  ", 12))

        assertNull(PdfPageUtils.parseJumpToPage("0", 12))
        assertNull(PdfPageUtils.parseJumpToPage("-1", 12))
        assertNull(PdfPageUtils.parseJumpToPage("13", 12))
        assertNull(PdfPageUtils.parseJumpToPage("", 12))
        assertNull(PdfPageUtils.parseJumpToPage("abc", 12))
        assertNull(PdfPageUtils.parseJumpToPage("1", 0))
    }

    @Test
    fun `persists independent last pages per document URI and clamps if shortened`() {
        val backend = InMemoryPdfPreferencesBackend()
        val store = PdfReadingProgressStore(backend)
        val uriA = "content://com.android.providers.downloads/document/101"
        val uriB = "content://com.android.providers.downloads/document/202"

        assertNotEquals(PdfPageUtils.documentKey(uriA), PdfPageUtils.documentKey(uriB))
        assertEquals(0, store.getLastPage(uriA, 20))

        store.saveLastPage(uriA, 14, 20)
        store.saveLastPage(uriB, 3, 10)

        val reopenedStore = PdfReadingProgressStore(backend)
        assertEquals(14, reopenedStore.getLastPage(uriA, 20))
        assertEquals(3, reopenedStore.getLastPage(uriB, 10))

        // If document A was replaced with a shorter 8-page version, clamp safely
        assertEquals(7, reopenedStore.getLastPage(uriA, 8))
    }

    @Test
    fun `persists night reading mode preference`() {
        val backend = InMemoryPdfPreferencesBackend()
        val store = PdfReadingProgressStore(backend)

        assertFalse(store.isNightReadingModeEnabled())
        store.setNightReadingModeEnabled(true)

        val reopened = PdfReadingProgressStore(backend)
        assertTrue(reopened.isNightReadingModeEnabled())
    }

    @Test
    fun `computes Compose width-to-height ratio and preserves portrait dimensions`() {
        // Portrait A4 (595 x 842) -> width / height ~ 0.707f
        val portraitRatio = PdfPageUtils.computeWidthToHeightRatio(595, 842)
        assertTrue(portraitRatio in 0.70f..0.71f)

        val (renderWidth, renderHeight) = PdfPageUtils.computeRenderDimensions(
            pageWidth = 595,
            pageHeight = 842,
            targetWidthPx = 1080
        )
        assertEquals(1080, renderWidth)
        assertTrue("Expected portrait renderHeight > renderWidth", renderHeight > renderWidth)
        assertTrue(renderHeight in 1525..1535)

        // Landscape slide (1920 x 1080) -> width / height ~ 1.778f
        val landscapeRatio = PdfPageUtils.computeWidthToHeightRatio(1920, 1080)
        assertTrue(landscapeRatio in 1.77f..1.78f)
    }

    private class InMemoryPdfPreferencesBackend : PdfPreferencesBackend {
        private val ints = mutableMapOf<String, Int>()
        private val booleans = mutableMapOf<String, Boolean>()

        override fun getInt(key: String, defaultValue: Int): Int =
            ints[key] ?: defaultValue

        override fun putInt(key: String, value: Int) {
            ints[key] = value
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            booleans[key] = value
        }
    }
}
