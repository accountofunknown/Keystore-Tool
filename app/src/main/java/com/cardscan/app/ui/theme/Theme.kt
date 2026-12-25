package com.cardscan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalCardScanSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object CardScanThemeTokens {
    val semantic: CardScanSemanticColors
        @Composable
        get() = LocalCardScanSemanticColors.current
}

@Composable
fun CardScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) CardScanDarkColorScheme else CardScanLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalCardScanSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CardScanTypography,
            shapes = CardScanShapes,
            content = content,
        )
    }
}
