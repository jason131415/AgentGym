package com.jason.agentgym.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** P5-03B frozen roles; screens never invent font sizes or line heights. */
object AppTextStyles {
    val display = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
    val screenTitle = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    val pageTitle = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val sectionTitle = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val taskTitle = sectionTitle
    val cardTitle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val question = TextStyle(fontSize = 18.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 26.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val bodyCompact = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val metadata = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val supporting = bodyCompact
    val button = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val badge = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val metric = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val code = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, fontFamily = FontFamily.Monospace)
}

val AppTypography = Typography(
    displayLarge = AppTextStyles.display, displayMedium = AppTextStyles.display, displaySmall = AppTextStyles.display,
    headlineLarge = AppTextStyles.display, headlineMedium = AppTextStyles.screenTitle, headlineSmall = AppTextStyles.pageTitle,
    titleLarge = AppTextStyles.pageTitle, titleMedium = AppTextStyles.cardTitle, titleSmall = AppTextStyles.cardTitle,
    bodyLarge = AppTextStyles.body, bodyMedium = AppTextStyles.bodyCompact, bodySmall = AppTextStyles.caption,
    labelLarge = AppTextStyles.button, labelMedium = AppTextStyles.badge, labelSmall = AppTextStyles.badge,
)
