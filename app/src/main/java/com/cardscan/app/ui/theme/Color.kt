package com.cardscan.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// CardScan Light Palette (from cardscan_design_system.md)
val CardScanLightColorScheme = lightColorScheme(
    primary = Color(0xFF972B19),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB8432E),
    onPrimaryContainer = Color(0xFFFFE6E1),
    secondary = Color(0xFF1960A3),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF7DB6FF),
    onSecondaryContainer = Color(0xFF00477F),
    tertiary = Color(0xFF005B6B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF007589),
    onTertiaryContainer = Color(0xFFCAF3FF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFFCF9F7),
    onBackground = Color(0xFF1B1C1B),
    surface = Color(0xFFFCF9F7),
    onSurface = Color(0xFF1B1C1B),
    surfaceVariant = Color(0xFFFCDBD5),
    onSurfaceVariant = Color(0xFF58413D),
    surfaceDim = Color(0xFFDCD9D8),
    surfaceBright = Color(0xFFFCF9F7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F3F1),
    surfaceContainer = Color(0xFFF0EDEB),
    surfaceContainerHigh = Color(0xFFEAE8E6),
    surfaceContainerHighest = Color(0xFFE5E2E0),
    outline = Color(0xFF8B716C),
    outlineVariant = Color(0xFFDFBFB9),
    inverseSurface = Color(0xFF30302F),
    inverseOnSurface = Color(0xFFF3F0EE),
    inversePrimary = Color(0xFFFFB4A5),
)

// CardScan Dark Palette (from cardscan_design_system.md)
val CardScanDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB4A5),
    onPrimary = Color(0xFF650900),
    primaryContainer = Color(0xFFB8432E),
    onPrimaryContainer = Color(0xFFFFE6E1),
    secondary = Color(0xFFA2C9FF),
    onSecondary = Color(0xFF00315C),
    secondaryContainer = Color(0xFF015699),
    onSecondaryContainer = Color(0xFFA8CCFF),
    tertiary = Color(0xFF7ED3E9),
    onTertiary = Color(0xFF003640),
    tertiaryContainer = Color(0xFF007589),
    onTertiaryContainer = Color(0xFFCAF3FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF131313),
    onBackground = Color(0xFFE5E2E0),
    surface = Color(0xFF131313),
    onSurface = Color(0xFFE5E2E0),
    surfaceVariant = Color(0xFF58413D),
    onSurfaceVariant = Color(0xFFDFBFB9),
    surfaceDim = Color(0xFF131313),
    surfaceBright = Color(0xFF393938),
    surfaceContainerLowest = Color(0xFF0E0E0D),
    surfaceContainerLow = Color(0xFF1B1C1B),
    surfaceContainer = Color(0xFF20201F),
    surfaceContainerHigh = Color(0xFF2A2A29),
    surfaceContainerHighest = Color(0xFF353534),
    outline = Color(0xFFA68A85),
    outlineVariant = Color(0xFF58413D),
    inverseSurface = Color(0xFFE5E2E0),
    inverseOnSurface = Color(0xFF30302F),
    inversePrimary = Color(0xFFA83824),
)

@Immutable
data class CardScanSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val scannerViewport: Color,
)

val LightSemanticColors = CardScanSemanticColors(
    success = Color(0xFF166534),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFFB45309),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    scannerViewport = Color(0xFF242423),
)

val DarkSemanticColors = CardScanSemanticColors(
    success = Color(0xFF22C55E),
    onSuccess = Color(0xFF052E16),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFF59E0B),
    onWarning = Color(0xFF451A03),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
    scannerViewport = Color(0xFF141413),
)
