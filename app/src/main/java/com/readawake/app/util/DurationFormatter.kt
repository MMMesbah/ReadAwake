package com.readawake.app.util

/**
 * Formats a remaining duration in milliseconds into a concise countdown string
 * (for example, "14:59" or "1:00:00").
 */
fun formatRemainingCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "0:00"
    val totalSeconds = (remainingMs + 999L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
