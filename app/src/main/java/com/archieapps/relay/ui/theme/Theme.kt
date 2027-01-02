package com.archieapps.relay.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalFlesColors = staticCompositionLocalOf { LightFlesColors }

object FlesTheme {
    val colors: FlesColors
        @Composable get() = LocalFlesColors.current

    object radius {
        val sm = 8.dp
        val md = 10.dp
        val lg = 12.dp
        val xl = 16.dp
        val x2l = 20.dp
        val x3l = 24.dp
        val x4l = 28.dp
        val full = 9999.dp
        val small = 12.dp
        val medium = 20.dp
        val large = 28.dp
    }

    object space {
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val xl = 24.dp
        val xxl = 32.dp
        val screen = 16.dp
    }

    object icon {
        val inline = 16.dp
        val regular = 20.dp
        val action = 24.dp
        val hero = 32.dp
        val leading = 44.dp
        val touch = 48.dp
    }
}

@Composable
fun FlesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val appColors = if (darkTheme) DarkFlesColors else LightFlesColors
    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = appColors.primary,
            onPrimary = appColors.card,
            primaryContainer = appColors.tones.blue.background,
            onPrimaryContainer = appColors.tones.blue.foreground,
            secondary = appColors.mutedForeground,
            onSecondary = appColors.card,
            secondaryContainer = appColors.secondary,
            onSecondaryContainer = appColors.secondaryForeground,
            tertiary = appColors.primary,
            onTertiary = appColors.card,
            tertiaryContainer = appColors.tones.blue.background,
            onTertiaryContainer = appColors.tones.blue.foreground,
            background = appColors.background,
            onBackground = appColors.foreground,
            surface = appColors.card,
            onSurface = appColors.cardForeground,
            surfaceVariant = appColors.muted,
            onSurfaceVariant = appColors.mutedForeground,
            surfaceTint = appColors.card,
            surfaceBright = appColors.card,
            surfaceDim = appColors.background,
            surfaceContainerLowest = appColors.card,
            surfaceContainerLow = appColors.card,
            surfaceContainer = appColors.popover,
            surfaceContainerHigh = appColors.card,
            surfaceContainerHighest = appColors.muted,
            outline = appColors.mutedForeground,
            outlineVariant = appColors.border,
            error = appColors.destructive,
            onError = appColors.card,
            errorContainer = appColors.tones.red.background,
            onErrorContainer = appColors.tones.red.foreground
        )
    } else {
        lightColorScheme(
            primary = appColors.primary,
            onPrimary = appColors.card,
            primaryContainer = appColors.tones.blue.background,
            onPrimaryContainer = appColors.tones.blue.foreground,
            secondary = appColors.mutedForeground,
            onSecondary = appColors.card,
            secondaryContainer = appColors.secondary,
            onSecondaryContainer = appColors.secondaryForeground,
            tertiary = appColors.primary,
            onTertiary = appColors.card,
            tertiaryContainer = appColors.tones.blue.background,
            onTertiaryContainer = appColors.tones.blue.foreground,
            background = appColors.background,
            onBackground = appColors.foreground,
            surface = appColors.card,
            onSurface = appColors.cardForeground,
            surfaceVariant = appColors.muted,
            onSurfaceVariant = appColors.mutedForeground,
            surfaceTint = appColors.card,
            surfaceBright = appColors.card,
            surfaceDim = appColors.background,
            surfaceContainerLowest = appColors.card,
            surfaceContainerLow = appColors.card,
            surfaceContainer = appColors.popover,
            surfaceContainerHigh = appColors.card,
            surfaceContainerHighest = appColors.muted,
            outline = appColors.mutedForeground,
            outlineVariant = appColors.border,
            error = appColors.destructive,
            onError = appColors.card,
            errorContainer = appColors.tones.red.background,
            onErrorContainer = appColors.tones.red.foreground
        )
    }

    CompositionLocalProvider(LocalFlesColors provides appColors) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = Typography,
            content = content
        )
    }
}
