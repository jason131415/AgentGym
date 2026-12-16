package com.jason.agentgym.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Frozen P5-03B v1.0 role colors. No dynamic or default Material palette. */
object AgentGymColors {
    val BrandBlue = Color(0xFF1B6BEA)
    val LightPrimary = Color(0xFF1B6BEA)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFD8E7FF)
    val LightOnPrimaryContainer = Color(0xFF123C77)
    val LightSecondary = Color(0xFF5F6B78)
    val LightOnSecondary = Color(0xFFFFFFFF)
    val LightSecondaryContainer = Color(0xFFEEF3F8)
    val LightOnSecondaryContainer = Color(0xFF17202A)
    val LightTertiary = Color(0xFF123C77)
    val LightBackground = Color(0xFFF7F9FC)
    val LightOnBackground = Color(0xFF17202A)
    val LightSurface = Color(0xFFFFFFFF)
    val LightOnSurface = Color(0xFF17202A)
    val LightSurfaceVariant = Color(0xFFEEF3F8)
    val LightOnSurfaceVariant = Color(0xFF5F6B78)
    val LightOutline = Color(0xFF738292)
    val DarkPrimary = Color(0xFFAAC7FF)
    val DarkOnPrimary = Color(0xFF002E69)
    val DarkPrimaryContainer = Color(0xFF244875)
    val DarkOnPrimaryContainer = Color(0xFFD8E7FF)
    val DarkSecondary = Color(0xFFAEB8C4)
    val DarkOnSecondary = Color(0xFF222B36)
    val DarkSecondaryContainer = Color(0xFF222B36)
    val DarkOnSecondaryContainer = Color(0xFFE4E9F0)
    val DarkTertiary = Color(0xFFD8E7FF)
    val DarkBackground = Color(0xFF0F141B)
    val DarkOnBackground = Color(0xFFE4E9F0)
    val DarkSurface = Color(0xFF171D26)
    val DarkOnSurface = Color(0xFFE4E9F0)
    val DarkSurfaceVariant = Color(0xFF222B36)
    val DarkOnSurfaceVariant = Color(0xFFAEB8C4)
    val DarkOutline = Color(0xFF8293A6)
}

@Immutable
data class SemanticPalette(
    val surfaceSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val card: Color,
    val elevated: Color,
    val surfaceHighest: Color,
    val primaryPressed: Color,
    val actionText: Color,
    val borderSubtle: Color,
    val borderControl: Color,
    val focus: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
    val progressTrack: Color,
    val progressFill: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val annotationBackground: Color,
    val annotationAccent: Color,
    val mastery0: Color,
    val masteryFoundation: Color,
    val masteryDeveloping: Color,
    val masteryConsolidating: Color,
    val masteryHigh: Color,
    // AG-UI-01: home screen accent (design C indigo) and soft page gradient.
    val homeAccent: Color,
    val homeAccentSoft: Color,
    val homeBgTop: Color,
    val homeBgBottom: Color,
)

val LightSemanticPalette = SemanticPalette(
    surfaceSubtle = Color(0xFFEEF3F8),
    textPrimary = Color(0xFF17202A),
    textSecondary = Color(0xFF5F6B78),
    card = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    surfaceHighest = Color(0xFFE6EDF5),
    primaryPressed = Color(0xFF185FD0),
    actionText = Color(0xFF123C77),
    borderSubtle = Color(0xFFC9D3DE),
    borderControl = Color(0xFF738292),
    focus = Color(0xFF1B6BEA),
    disabledContainer = Color(0xFFEEF3F8),
    disabledContent = Color(0xFF5F6B78),
    progressTrack = Color(0xFFC9D3DE),
    progressFill = Color(0xFF1B6BEA),
    success = Color(0xFF0F704C),
    successContainer = Color(0xFFE1F5EA),
    warning = Color(0xFF8A5600),
    warningContainer = Color(0xFFFFF1D7),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFE4E1),
    info = Color(0xFF123C77),
    infoContainer = Color(0xFFD8E7FF),
    annotationBackground = Color(0xFFFFF1D7),
    annotationAccent = Color(0xFF8A5600),
    mastery0 = Color(0xFF5F6B78),
    masteryFoundation = Color(0xFF4C5FBA),
    masteryDeveloping = Color(0xFF8A5600),
    masteryConsolidating = Color(0xFF0A6A66),
    masteryHigh = Color(0xFF0F704C),
    homeAccent = Color(0xFF4F5FE8),
    homeAccentSoft = Color(0xFFEAEDFD),
    homeBgTop = Color(0xFFF5F7FF),
    homeBgBottom = Color(0xFFF2F9F3),
)
val DarkSemanticPalette = SemanticPalette(
    surfaceSubtle = Color(0xFF222B36),
    textPrimary = Color(0xFFE4E9F0),
    textSecondary = Color(0xFFAEB8C4),
    card = Color(0xFF171D26),
    elevated = Color(0xFF222B36),
    surfaceHighest = Color(0xFF2B3645),
    primaryPressed = Color(0xFFBED4FF),
    actionText = Color(0xFFAAC7FF),
    borderSubtle = Color(0xFF44505E),
    borderControl = Color(0xFF8293A6),
    focus = Color(0xFFAAC7FF),
    disabledContainer = Color(0xFF222B36),
    disabledContent = Color(0xFFAEB8C4),
    progressTrack = Color(0xFF44505E),
    progressFill = Color(0xFFAAC7FF),
    success = Color(0xFF6ED6A5),
    successContainer = Color(0xFF173D31),
    warning = Color(0xFFFFBF69),
    warningContainer = Color(0xFF4B3519),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF4F2728),
    info = Color(0xFFD8E7FF),
    infoContainer = Color(0xFF244875),
    annotationBackground = Color(0xFF3A301F),
    annotationAccent = Color(0xFFFFBF69),
    mastery0 = Color(0xFF9AA6B2),
    masteryFoundation = Color(0xFFAFC0FF),
    masteryDeveloping = Color(0xFFFFBF69),
    masteryConsolidating = Color(0xFF6FD3CD),
    masteryHigh = Color(0xFF6ED6A5),
    homeAccent = Color(0xFF9BA6FF),
    homeAccentSoft = Color(0xFF2A3153),
    homeBgTop = Color(0xFF10151F),
    homeBgBottom = Color(0xFF0E141C),
)
val LocalSemanticPalette = staticCompositionLocalOf { LightSemanticPalette }
object AgentGymThemeTokens {
    const val DialogScrimAlpha: Float = 0.32f
    val colors: SemanticPalette @Composable get() = LocalSemanticPalette.current
}
