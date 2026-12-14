package com.fitnesssupernova.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fitnesssupernova.data.AppColors
import com.fitnesssupernova.engine.Level

/** Resolved colours the whole UI uses; built from the user's configurable [AppColors]. */
data class Palette(val raw: AppColors) {
    val background = Color(raw.background)
    val surface = Color.White.copy(alpha = 0.06f).compositeOver(background)
    val surfaceHigh = Color.White.copy(alpha = 0.11f).compositeOver(background)
    val outline = Color.White.copy(alpha = 0.12f)
    val text = Color(0xFFF1F3F8)
    val textDim = Color(0xFF9AA3B2)
    val accent = Color(raw.purple)
    val accent2 = Color(raw.blue)
    val graph1 = Color(raw.graph1)
    val graph2 = Color(raw.graph2)
    val danger = Color(raw.red)
    val warn = Color(raw.yellow)
    val ok = Color(raw.green)

    fun level(l: Level): Color = Color(levelArgb(l))
    fun levelArgb(l: Level): Long = when (l) {
        Level.GREY -> raw.grey
        Level.RED -> raw.red
        Level.YELLOW -> raw.yellow
        Level.GREEN -> raw.green
        Level.BLUE -> raw.blue
        Level.PURPLE -> raw.purple
    }
}

val LocalPalette = staticCompositionLocalOf { Palette(AppColors()) }

@Composable
fun SupernovaTheme(colors: AppColors, content: @Composable () -> Unit) {
    val p = Palette(colors)
    val scheme = darkColorScheme(
        primary = p.accent,
        onPrimary = Color.White,
        secondary = p.accent2,
        onSecondary = Color.White,
        background = p.background,
        onBackground = p.text,
        surface = p.surface,
        onSurface = p.text,
        surfaceVariant = p.surfaceHigh,
        onSurfaceVariant = p.textDim,
        surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceHigh,
        surfaceContainerHighest = p.surfaceHigh,
        error = p.danger,
        outline = p.outline,
    )
    val type = Typography(
        headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
        titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp),
        bodyMedium = TextStyle(fontSize = 14.sp),
        bodySmall = TextStyle(fontSize = 12.sp),
        labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
