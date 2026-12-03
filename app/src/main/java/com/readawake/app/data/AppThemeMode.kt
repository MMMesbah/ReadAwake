package com.readawake.app.data

import androidx.annotation.StringRes
import com.readawake.app.R

/**
 * User-selectable app theme preference.
 */
enum class AppThemeMode(
    @param:StringRes val labelRes: Int
) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark);

    companion object {
        val DEFAULT: AppThemeMode = SYSTEM

        fun fromStorageKey(key: String?): AppThemeMode {
            if (key.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == key } ?: DEFAULT
        }
    }
}
