package com.readawake.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun `formats remaining countdown cleanly`() {
        assertEquals("0:00", formatRemainingCountdown(-500L))
        assertEquals("0:00", formatRemainingCountdown(0L))
        assertEquals("0:01", formatRemainingCountdown(1_000L))
        assertEquals("0:02", formatRemainingCountdown(1_200L))
        assertEquals("0:59", formatRemainingCountdown(59_000L))
        assertEquals("15:00", formatRemainingCountdown(900_000L))
        assertEquals("30:00", formatRemainingCountdown(1_800_000L))
        assertEquals("1:00:00", formatRemainingCountdown(3_600_000L))
        assertEquals("1:01:01", formatRemainingCountdown(3_661_000L))
    }
}
