// SPDX-FileCopyrightText: 2026 Shashank Vishwanath Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class KeystoreToolSemanticColors(
    val successContainer: Color,
    val onSuccessContainer: Color,
    val successAccent: Color,
)

private val LightSemanticColors = KeystoreToolSemanticColors(
    successContainer = Color(0xFFD8F0DF),
    onSuccessContainer = Color(0xFF134B27),
    successAccent = Color(0xFF238636),
)

private val DarkSemanticColors = KeystoreToolSemanticColors(
    successContainer = Color(0xFF153423),
    onSuccessContainer = Color(0xFF9DE6B8),
    successAccent = Color(0xFF3FB950),
)

val LocalKeystoreToolColors = staticCompositionLocalOf { LightSemanticColors }

private val KeystoreToolLightScheme = lightColorScheme(
    primary = Color(0xFF006A60),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5EBE7),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3EEEC),
    onSecondaryContainer = Color(0xFF193531),
    tertiary = Color(0xFF3E6373),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F9F8),
    onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF6F9F8),
    onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDBE5E2),
    onSurfaceVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3F1),
    surfaceContainer = Color(0xFFE6EFED),
    surfaceContainerHigh = Color(0xFFDFEAE7),
    outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C6),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val KeystoreToolDarkScheme = darkColorScheme(
    primary = Color(0xFF4FD8C9),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005048),
    onPrimaryContainer = Color(0xFFB5F2EA),
    secondary = Color(0xFFB1CCC7),
    onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF222D2F),
    onSecondaryContainer = Color(0xFFD2E5E1),
    tertiary = Color(0xFFA6CCDF),
    onTertiary = Color(0xFF0A3544),
    background = Color(0xFF0F1415),
    onBackground = Color(0xFFE0E6E5),
    surface = Color(0xFF0F1415),
    onSurface = Color(0xFFE0E6E5),
    surfaceVariant = Color(0xFF2A3536),
    onSurfaceVariant = Color(0xFFBFC9C6),
    surfaceContainerLowest = Color(0xFF0B0F10),
    surfaceContainerLow = Color(0xFF161D1E),
    surfaceContainer = Color(0xFF192122),
    surfaceContainerHigh = Color(0xFF222D2F),
    outline = Color(0xFF899391),
    outlineVariant = Color(0xFF3F4947),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun KeystoreToolTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) KeystoreToolDarkScheme else KeystoreToolLightScheme
    val semantics = if (darkTheme) DarkSemanticColors else LightSemanticColors
    CompositionLocalProvider(LocalKeystoreToolColors provides semantics) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
