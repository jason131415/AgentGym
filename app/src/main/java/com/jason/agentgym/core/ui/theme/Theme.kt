package com.jason.agentgym.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.jason.agentgym.core.datastore.ThemeMode

/** One deterministic P5-03B theme, retaining the existing theme preference. */
@Composable
fun AgentGymTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (darkTheme) DarkSemanticPalette else LightSemanticPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = AgentGymColors.DarkPrimary,
            onPrimary = AgentGymColors.DarkOnPrimary,
            primaryContainer = AgentGymColors.DarkPrimaryContainer,
            onPrimaryContainer = AgentGymColors.DarkOnPrimaryContainer,
            secondary = AgentGymColors.DarkSecondary,
            onSecondary = AgentGymColors.DarkOnSecondary,
            secondaryContainer = AgentGymColors.DarkSecondaryContainer,
            onSecondaryContainer = AgentGymColors.DarkOnSecondaryContainer,
            tertiary = palette.info,
            onTertiary = palette.infoContainer,
            tertiaryContainer = palette.infoContainer,
            onTertiaryContainer = palette.info,
            background = AgentGymColors.DarkBackground,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            surfaceDim = palette.surfaceSubtle,
            surfaceBright = palette.elevated,
            surfaceContainerLowest = AgentGymColors.DarkBackground,
            surfaceContainerLow = palette.card,
            surfaceContainer = palette.card,
            surfaceContainerHigh = palette.elevated,
            // M3 FilledCard uses this slot. Keep unmigrated ordinary cards on
            // the frozen card surface; true emphasis remains palette.surfaceHighest.
            surfaceContainerHighest = palette.card,
            surfaceTint = Color.Transparent,
            error = palette.error,
            onError = palette.errorContainer,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.error,
            outline = palette.borderControl,
            outlineVariant = palette.borderSubtle,
            inverseSurface = AgentGymColors.LightSurfaceVariant,
            inverseOnSurface = AgentGymColors.LightOnSurface,
            inversePrimary = LightSemanticPalette.actionText,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = AgentGymColors.LightPrimary,
            onPrimary = AgentGymColors.LightOnPrimary,
            primaryContainer = AgentGymColors.LightPrimaryContainer,
            onPrimaryContainer = AgentGymColors.LightOnPrimaryContainer,
            secondary = AgentGymColors.LightSecondary,
            onSecondary = AgentGymColors.LightOnSecondary,
            secondaryContainer = AgentGymColors.LightSecondaryContainer,
            onSecondaryContainer = AgentGymColors.LightOnSecondaryContainer,
            tertiary = palette.info,
            onTertiary = palette.infoContainer,
            tertiaryContainer = palette.infoContainer,
            onTertiaryContainer = palette.info,
            background = AgentGymColors.LightBackground,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            surfaceDim = palette.surfaceSubtle,
            surfaceBright = palette.elevated,
            surfaceContainerLowest = AgentGymColors.LightBackground,
            surfaceContainerLow = palette.card,
            surfaceContainer = palette.card,
            surfaceContainerHigh = palette.elevated,
            surfaceContainerHighest = palette.card,
            surfaceTint = Color.Transparent,
            error = palette.error,
            onError = palette.errorContainer,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.error,
            outline = palette.borderControl,
            outlineVariant = palette.borderSubtle,
            inverseSurface = AgentGymColors.DarkSurface,
            inverseOnSurface = AgentGymColors.DarkOnSurface,
            inversePrimary = AgentGymColors.DarkPrimary,
            scrim = Color.Black,
        )
    }
    CompositionLocalProvider(
        LocalSemanticPalette provides palette,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = palette.focus, backgroundColor = colorScheme.primaryContainer,
        ),
    ) {
        MaterialTheme(colorScheme = colorScheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
