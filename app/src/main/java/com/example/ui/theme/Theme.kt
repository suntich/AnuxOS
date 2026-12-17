package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AnuxSemanticColors(
    val running: Color,
    val runningContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val terminalBg: Color,
    val terminalBorder: Color,
    val terminalStdout: Color,
    val terminalStderr: Color,
    val terminalPrompt: Color
)

val DarkSemanticColors = AnuxSemanticColors(
    running = AnuxMint,
    runningContainer = AnuxTealDeep,
    warning = StatusAmber,
    warningContainer = StatusAmberContainer,
    danger = StatusCoral,
    dangerContainer = StatusCoralContainer,
    terminalBg = TerminalBg,
    terminalBorder = TerminalBorder,
    terminalStdout = Color(0xFFE2E8F0),
    terminalStderr = Color(0xFFFCA5A5),
    terminalPrompt = AnuxMint
)

val LightSemanticColors = AnuxSemanticColors(
    running = Color(0xFF059669),
    runningContainer = Color(0xFFD1FAE5),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFE11D48),
    dangerContainer = Color(0xFFFFE4E6),
    terminalBg = Color(0xFF0B1016),
    terminalBorder = Color(0xFF1E293B),
    terminalStdout = Color(0xFFE2E8F0),
    terminalStderr = Color(0xFFFCA5A5),
    terminalPrompt = AnuxMint
)

val LocalAnuxColors = staticCompositionLocalOf { DarkSemanticColors }

private val AnuxDarkColorScheme = darkColorScheme(
    primary = AnuxMint,
    onPrimary = Color(0xFF002019),
    primaryContainer = AnuxTealDeep,
    onPrimaryContainer = AnuxMint,
    secondary = AnuxCyan,
    onSecondary = Color(0xFF001E2E),
    secondaryContainer = AnuxCyanDeep,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = StatusAmber,
    onTertiary = Color(0xFF2B1800),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF233040),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = StatusCoral,
    onError = Color(0xFF3A0712),
    errorContainer = StatusCoralContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val AnuxLightColorScheme = lightColorScheme(
    primary = Color(0xFF007A5E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2F7E6),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF001E30),
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A)
)

val AnuxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AnuxOSTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AnuxDarkColorScheme else AnuxLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    androidx.compose.runtime.CompositionLocalProvider(
        LocalAnuxColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AnuxTypography,
            shapes = AnuxShapes,
            content = content
        )
    }
}
