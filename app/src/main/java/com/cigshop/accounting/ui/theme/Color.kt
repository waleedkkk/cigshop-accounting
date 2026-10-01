package com.cigshop.accounting.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ══════════════════════════════════════
// Theme 1: Navy-Orange (كحلي - برتقالي)
// ══════════════════════════════════════

private val Navy = Color(0xFF000613)
private val DeepNavy = Color(0xFF001F3F)
private val LightNavy = Color(0xFFAAC7FF)
private val PaleNavy = Color(0xFFD6E3FF)
private val DarkOrange = Color(0xFFA04100)
private val BrightOrange = Color(0xFFFF7A2E)
private val LightOrange = Color(0xFFFFB68C)
private val PaleOrange = Color(0xFFFFDBC9)

private val Surface = Color(0xFFFAF9FC)
private val SurfaceContainerLow = Color(0xFFF4F3F6)
private val SurfaceContainerHigh = Color(0xFFE3E2E5)
private val SurfaceWhite = Color(0xFFFFFFFF)
private val ErrorRed = Color(0xFFBA1A1A)
private val ErrorContainerLight = Color(0xFFFFDAD6)
private val OnErrorContainerDark = Color(0xFF410002)
private val DarkSurface = Color(0xFF111318)
private val DarkSurfaceContainer = Color(0xFF1D1F24)
private val DarkSurfaceContainerHigh = Color(0xFF282A2F)

val NavyOrangeLightColors = lightColorScheme(
    primary = Navy, onPrimary = Color.White,
    primaryContainer = DeepNavy, onPrimaryContainer = PaleNavy,
    secondary = DarkOrange, onSecondary = Color.White,
    secondaryContainer = BrightOrange, onSecondaryContainer = Color(0xFF3A1500),
    surface = Surface, onSurface = Navy,
    surfaceVariant = SurfaceContainerLow, onSurfaceVariant = Color(0xFF44474E),
    surfaceContainerLow = SurfaceContainerLow, surfaceContainer = SurfaceContainerLow,
    surfaceContainerHigh = SurfaceContainerHigh, surfaceContainerLowest = SurfaceWhite,
    background = Surface, onBackground = Navy,
    error = ErrorRed, onError = Color.White,
    errorContainer = ErrorContainerLight, onErrorContainer = OnErrorContainerDark,
    outline = Color(0xFF74777F), outlineVariant = Color(0xFFC4C6D0),
)

val NavyOrangeDarkColors = darkColorScheme(
    primary = LightNavy, onPrimary = Color(0xFF002F65),
    primaryContainer = DeepNavy, onPrimaryContainer = PaleNavy,
    secondary = LightOrange, onSecondary = Color(0xFF562000),
    secondaryContainer = Color(0xFF7A3100), onSecondaryContainer = PaleOrange,
    surface = DarkSurface, onSurface = SurfaceContainerHigh,
    surfaceVariant = DarkSurfaceContainer, onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLow = Color(0xFF161820), surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh, surfaceContainerLowest = Color(0xFF0C0E13),
    background = DarkSurface, onBackground = SurfaceContainerHigh,
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = ErrorContainerLight,
    outline = Color(0xFF8E9099), outlineVariant = Color(0xFF44474E),
)

// ══════════════════════════════════════
// Theme 2: Blue-White (أزرق - أبيض)
// ══════════════════════════════════════

val BlueWhiteLightColors = lightColorScheme(
    primary = Color(0xFF1976D2), onPrimary = Color.White,
    primaryContainer = Color(0xFFBBDEFB), onPrimaryContainer = Color(0xFF0D47A1),
    secondary = Color(0xFF42A5F5), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F2FD), onSecondaryContainer = Color(0xFF0D47A1),
    surface = Color.White, onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE8EFF8), onSurfaceVariant = Color(0xFF43474E),
    surfaceContainerLow = Color(0xFFF5F8FC), surfaceContainer = Color(0xFFEDF2F9),
    surfaceContainerHigh = Color(0xFFE3EAF3), surfaceContainerLowest = Color.White,
    background = Color(0xFFFAFCFF), onBackground = Color(0xFF1A1C1E),
    error = ErrorRed, onError = Color.White,
    errorContainer = ErrorContainerLight, onErrorContainer = OnErrorContainerDark,
    outline = Color(0xFF73777F), outlineVariant = Color(0xFFC3C7CF),
)

val BlueWhiteDarkColors = darkColorScheme(
    primary = Color(0xFF90CAF9), onPrimary = Color(0xFF0D3C6E),
    primaryContainer = Color(0xFF1565C0), onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF64B5F6), onSecondary = Color(0xFF0A2A4A),
    secondaryContainer = Color(0xFF1E3A5F), onSecondaryContainer = Color(0xFFBBDEFB),
    surface = Color(0xFF0F1318), onSurface = Color(0xFFE3E6EA),
    surfaceVariant = Color(0xFF1A1F28), onSurfaceVariant = Color(0xFFC3C7CF),
    surfaceContainerLow = Color(0xFF141820), surfaceContainer = Color(0xFF1A1F28),
    surfaceContainerHigh = Color(0xFF232830), surfaceContainerLowest = Color(0xFF0A0D12),
    background = Color(0xFF0F1318), onBackground = Color(0xFFE3E6EA),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = ErrorContainerLight,
    outline = Color(0xFF8D9199), outlineVariant = Color(0xFF43474E),
)

// ══════════════════════════════════════
// Theme 3: Green-Gold (أخضر - ذهبي)
// ══════════════════════════════════════

val GreenGoldLightColors = lightColorScheme(
    primary = Color(0xFF2E7D32), onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9), onPrimaryContainer = Color(0xFF1B5E20),
    secondary = Color(0xFFD4A017), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF3D0), onSecondaryContainer = Color(0xFF5D4200),
    surface = Color(0xFFFCFAF5), onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFF0EBE0), onSurfaceVariant = Color(0xFF494538),
    surfaceContainerLow = Color(0xFFF7F4EC), surfaceContainer = Color(0xFFF2EEE4),
    surfaceContainerHigh = Color(0xFFE8E4DA), surfaceContainerLowest = Color(0xFFFFFDF8),
    background = Color(0xFFFCFAF5), onBackground = Color(0xFF1A1C19),
    error = ErrorRed, onError = Color.White,
    errorContainer = ErrorContainerLight, onErrorContainer = OnErrorContainerDark,
    outline = Color(0xFF7A7668), outlineVariant = Color(0xFFCCC7B8),
)

val GreenGoldDarkColors = darkColorScheme(
    primary = Color(0xFF81C784), onPrimary = Color(0xFF0A3D0C),
    primaryContainer = Color(0xFF2E7D32), onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFFFFD54F), onSecondary = Color(0xFF3E2800),
    secondaryContainer = Color(0xFF6B4F00), onSecondaryContainer = Color(0xFFFFECB3),
    surface = Color(0xFF131410), onSurface = Color(0xFFE2E1D9),
    surfaceVariant = Color(0xFF1F201A), onSurfaceVariant = Color(0xFFC8C6BA),
    surfaceContainerLow = Color(0xFF181914), surfaceContainer = Color(0xFF1F201A),
    surfaceContainerHigh = Color(0xFF2A2B24), surfaceContainerLowest = Color(0xFF0D0E0A),
    background = Color(0xFF131410), onBackground = Color(0xFFE2E1D9),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = ErrorContainerLight,
    outline = Color(0xFF8E8C80), outlineVariant = Color(0xFF494538),
)

// ══════════════════════════════════════
// Theme 4: Red-Gray (أحمر - رمادي)
// ══════════════════════════════════════

val RedGrayLightColors = lightColorScheme(
    primary = Color(0xFFD32F2F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFCDD2), onPrimaryContainer = Color(0xFFB71C1C),
    secondary = Color(0xFF757575), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0E0), onSecondaryContainer = Color(0xFF424242),
    surface = Color(0xFFFAF9F9), onSurface = Color(0xFF1C1B1B),
    surfaceVariant = Color(0xFFF0ECEC), onSurfaceVariant = Color(0xFF4A4646),
    surfaceContainerLow = Color(0xFFF5F2F2), surfaceContainer = Color(0xFFEEEBEB),
    surfaceContainerHigh = Color(0xFFE5E2E2), surfaceContainerLowest = Color.White,
    background = Color(0xFFFAF9F9), onBackground = Color(0xFF1C1B1B),
    error = ErrorRed, onError = Color.White,
    errorContainer = ErrorContainerLight, onErrorContainer = OnErrorContainerDark,
    outline = Color(0xFF857E7E), outlineVariant = Color(0xFFD1CBCB),
)

val RedGrayDarkColors = darkColorScheme(
    primary = Color(0xFFEF9A9A), onPrimary = Color(0xFF690005),
    primaryContainer = Color(0xFFC62828), onPrimaryContainer = Color(0xFFFFCDD2),
    secondary = Color(0xFFBDBDBD), onSecondary = Color(0xFF303030),
    secondaryContainer = Color(0xFF424242), onSecondaryContainer = Color(0xFFE0E0E0),
    surface = Color(0xFF141313), onSurface = Color(0xFFE6E1E1),
    surfaceVariant = Color(0xFF201E1E), onSurfaceVariant = Color(0xFFCDC6C6),
    surfaceContainerLow = Color(0xFF1A1818), surfaceContainer = Color(0xFF201E1E),
    surfaceContainerHigh = Color(0xFF2B2828), surfaceContainerLowest = Color(0xFF0E0D0D),
    background = Color(0xFF141313), onBackground = Color(0xFFE6E1E1),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = ErrorContainerLight,
    outline = Color(0xFF9A9393), outlineVariant = Color(0xFF4A4646),
)

// ══════════════════════════════════════
// Color Scheme Enum
// ══════════════════════════════════════

enum class AppColorScheme(val label: String) {
    NAVY_ORANGE("كحلي - برتقالي"),
    BLUE_WHITE("أزرق - أبيض"),
    GREEN_GOLD("أخضر - ذهبي"),
    RED_GRAY("أحمر - رمادي");

    fun lightColors() = when (this) {
        NAVY_ORANGE -> NavyOrangeLightColors
        BLUE_WHITE -> BlueWhiteLightColors
        GREEN_GOLD -> GreenGoldLightColors
        RED_GRAY -> RedGrayLightColors
    }

    fun darkColors() = when (this) {
        NAVY_ORANGE -> NavyOrangeDarkColors
        BLUE_WHITE -> BlueWhiteDarkColors
        GREEN_GOLD -> GreenGoldDarkColors
        RED_GRAY -> RedGrayDarkColors
    }
}
