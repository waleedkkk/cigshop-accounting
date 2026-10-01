package com.cigshop.accounting.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun AppTheme(
    themeMode: ThemeMode,
    colorScheme: AppColorScheme = AppColorScheme.NAVY_ORANGE,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDarkTheme) colorScheme.darkColors() else colorScheme.lightColors(),
        typography = AppTypography,
        content = content
    )
}
