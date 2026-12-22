// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class KeystoreToolSemanticColors(
    val successContainer: Color,
    val onSuccessContainer: Color,
    val successAccent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val cardSurface: Color,
    val inputSurface: Color,
    val activeSegmentSurface: Color,
)

private val LightSemanticColors = KeystoreToolSemanticColors(
    successContainer = Color(0xFFD8F0DF),
    onSuccessContainer = Color(0xFF134B27),
    successAccent = Color(0xFF1B7F37),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    cardSurface = Color(0xFFFFFFFF),
    inputSurface = Color(0xFFF1F4F1),
    activeSegmentSurface = Color(0xFFFFFFFF),
)

private val DarkSemanticColors = KeystoreToolSemanticColors(
    successContainer = Color(0xFF153423),
    onSuccessContainer = Color(0xFF9DE6B8),
    successAccent = Color(0xFF3FB950),
    warningContainer = Color(0xFF451A03),
    onWarningContainer = Color(0xFFFDE68A),
    cardSurface = Color(0xFF181C1B),
    inputSurface = Color(0xFF222725),
    activeSegmentSurface = Color(0xFF272B29),
)

val LocalKeystoreToolColors = staticCompositionLocalOf { LightSemanticColors }

private val KeystoreToolLightScheme = lightColorScheme(
    primary = Color(0xFF005142),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0D6B58),
    onPrimaryContainer = Color(0xFF98E8D0),
    secondary = Color(0xFF3F6653),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBEEAD1),
    onSecondaryContainer = Color(0xFF183B2B),
    tertiary = Color(0xFF733428),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF904B3D),
    onTertiaryContainer = Color(0xFFFFCEC4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF7FAF7),
    onBackground = Color(0xFF181C1B),
    surface = Color(0xFFF7FAF7),
    onSurface = Color(0xFF181C1B),
    surfaceVariant = Color(0xFFDAE5DF),
    onSurfaceVariant = Color(0xFF3F4945),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4F1),
    surfaceContainer = Color(0xFFEBEFEB),
    surfaceContainerHigh = Color(0xFFE6E9E6),
    surfaceContainerHighest = Color(0xFFE0E3E0),
    outline = Color(0xFF6F7975),
    outlineVariant = Color(0xFFBEC9C4),
    inverseSurface = Color(0xFF2D312F),
    inverseOnSurface = Color(0xFFEEF2EE),
)

private val KeystoreToolDarkScheme = darkColorScheme(
    primary = Color(0xFF86D6BE),
    onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF0D6B58),
    onPrimaryContainer = Color(0xFF98E8D0),
    secondary = Color(0xFFA5D0B9),
    onSecondary = Color(0xFF0E3727),
    secondaryContainer = Color(0xFF29513F),
    onSecondaryContainer = Color(0xFFD2F5E1),
    tertiary = Color(0xFFFFB4A5),
    onTertiary = Color(0xFF561E14),
    tertiaryContainer = Color(0xFF904B3D),
    onTertiaryContainer = Color(0xFFFFCEC4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101413),
    onBackground = Color(0xFFE0E3E0),
    surface = Color(0xFF101413),
    onSurface = Color(0xFFE0E3E0),
    surfaceVariant = Color(0xFF3F4945),
    onSurfaceVariant = Color(0xFFBEC9C4),
    surfaceContainerLowest = Color(0xFF0B0F0E),
    surfaceContainerLow = Color(0xFF181C1B),
    surfaceContainer = Color(0xFF1C201F),
    surfaceContainerHigh = Color(0xFF272B29),
    surfaceContainerHighest = Color(0xFF313634),
    outline = Color(0xFF88938E),
    outlineVariant = Color(0xFF3F4945),
    inverseSurface = Color(0xFFE0E3E0),
    inverseOnSurface = Color(0xFF2D312F),
)

private val KeystoreToolTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
)

@Composable
fun KeystoreToolTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) KeystoreToolDarkScheme else KeystoreToolLightScheme
    val semantics = if (darkTheme) DarkSemanticColors else LightSemanticColors
    CompositionLocalProvider(LocalKeystoreToolColors provides semantics) {
        MaterialTheme(
            colorScheme = scheme,
            typography = KeystoreToolTypography,
            content = content,
        )
    }
}
