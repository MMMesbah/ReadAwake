package com.readawake.app.data

import androidx.annotation.StringRes
import com.readawake.app.R

/**
 * Supported screen-awake duration presets.
 * A `null` [durationMs] keeps the screen awake indefinitely until turned off manually.
 */
enum class AwakeMode(
    val durationMs: Long?,
    val displayLabel: String,
    @param:StringRes val labelRes: Int
) {
    MIN_15(
        durationMs = 900_000L,
        displayLabel = "15 min",
        labelRes = R.string.mode_15_min
    ),
    MIN_30(
        durationMs = 1_800_000L,
        displayLabel = "30 min",
        labelRes = R.string.mode_30_min
    ),
    MIN_60(
        durationMs = 3_600_000L,
        displayLabel = "1 hr",
        labelRes = R.string.mode_60_min
    ),
    INDEFINITE(
        durationMs = null,
        displayLabel = "Indefinite",
        labelRes = R.string.mode_indefinite
    );

    companion object {
        val DEFAULT: AwakeMode = INDEFINITE

        fun fromStorageKey(key: String?): AwakeMode {
            if (key.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == key } ?: DEFAULT
        }
    }
}
