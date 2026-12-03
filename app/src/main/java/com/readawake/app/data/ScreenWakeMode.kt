package com.readawake.app.data

import androidx.annotation.StringRes
import com.readawake.app.R

/**
 * WakeLock screen brightness behavior while ReadAwake is active.
 */
enum class ScreenWakeMode(
    @param:StringRes val labelRes: Int,
    @param:StringRes val descriptionRes: Int
) {
    KEEP_BRIGHT(
        labelRes = R.string.screen_mode_bright,
        descriptionRes = R.string.screen_mode_bright_desc
    ),
    ALLOW_DIM(
        labelRes = R.string.screen_mode_dim,
        descriptionRes = R.string.screen_mode_dim_desc
    );

    companion object {
        val DEFAULT: ScreenWakeMode = KEEP_BRIGHT

        fun fromStorageKey(key: String?): ScreenWakeMode {
            if (key.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == key } ?: DEFAULT
        }
    }
}
