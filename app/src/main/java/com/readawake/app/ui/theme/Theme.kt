package com.readawake.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = AmberPrimaryLight,
    onPrimary = AmberOnPrimaryLight,
    primaryContainer = AmberPrimaryContainerLight,
    onPrimaryContainer = AmberOnPrimaryContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = AmberOnSecondaryLight,
    secondaryContainer = AmberSecondaryContainerLight,
    onSecondaryContainer = AmberOnSecondaryContainerLight,
    background = AmberBackgroundLight,
    onBackground = AmberOnBackgroundLight,
    surface = AmberSurfaceLight,
    onSurface = AmberOnSurfaceLight,
    surfaceVariant = AmberSurfaceVariantLight,
    onSurfaceVariant = AmberOnSurfaceVariantLight,
    outline = AmberOutlineLight,
    outlineVariant = AmberOutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberPrimaryDark,
    onPrimary = AmberOnPrimaryDark,
    primaryContainer = AmberPrimaryContainerDark,
    onPrimaryContainer = AmberOnPrimaryContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = AmberOnSecondaryDark,
    secondaryContainer = AmberSecondaryContainerDark,
    onSecondaryContainer = AmberOnSecondaryContainerDark,
    background = AmberBackgroundDark,
    onBackground = AmberOnBackgroundDark,
    surface = AmberSurfaceDark,
    onSurface = AmberOnSurfaceDark,
    surfaceVariant = AmberSurfaceVariantDark,
    onSurfaceVariant = AmberOnSurfaceVariantDark,
    outline = AmberOutlineDark,
    outlineVariant = AmberOutlineVariantDark
)

@Immutable
data class ReadAwakeAccentColors(
    val activeContainer: Color,
    val onActiveContainer: Color,
    val activeBorder: Color,
    val activeHalo: Color
)

val LocalReadAwakeAccentColors = staticCompositionLocalOf {
    ReadAwakeAccentColors(
        activeContainer = AwakeGlowAmber,
        onActiveContainer = AwakeIconOnAmber,
        activeBorder = AwakeButtonBorderLight,
        activeHalo = AwakeHaloLight
    )
}

@Composable
fun ReadAwakeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val accentColors = if (darkTheme) {
        ReadAwakeAccentColors(
            activeContainer = AwakeGlowAmber,
            onActiveContainer = AwakeIconOnAmber,
            activeBorder = AwakeButtonBorderDark,
            activeHalo = AwakeHaloDark
        )
    } else {
        ReadAwakeAccentColors(
            activeContainer = AwakeGlowAmber,
            onActiveContainer = AwakeIconOnAmber,
            activeBorder = AwakeButtonBorderLight,
            activeHalo = AwakeHaloLight
        )
    }

    CompositionLocalProvider(LocalReadAwakeAccentColors provides accentColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ReadAwakeTypography,
            content = content
        )
    }
}
