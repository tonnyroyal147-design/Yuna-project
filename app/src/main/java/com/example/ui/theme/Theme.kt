package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class YunaExtraColors(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val lavenderPill: Color,
    val pinkPill: Color,
    val mintPill: Color,
    val bubbleUser: Color,
    val bubbleYuna: Color,
    val shadowTint: Color,
    val sparkleColor: Color
)

val LocalYunaColors = staticCompositionLocalOf {
    YunaExtraColors(
        bgTop = LightBgTop,
        bgMid = LightBgMid,
        bgBottom = LightBgBottom,
        lavenderPill = LavenderSoft,
        pinkPill = PinkSoft,
        mintPill = MintSoft,
        bubbleUser = LavenderPrimary,
        bubbleYuna = LightSurface,
        shadowTint = LavenderPrimary.copy(alpha = 0.14f),
        sparkleColor = Color.White
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LavenderPrimary,
    onPrimary = Color.White,
    primaryContainer = LavenderContainer,
    onPrimaryContainer = LavenderDeep,
    secondary = PinkSecondary,
    onSecondary = Color.White,
    secondaryContainer = PinkContainer,
    onSecondaryContainer = Color(0xFF6B2246),
    tertiary = MintTertiary,
    onTertiary = Color.White,
    tertiaryContainer = MintContainer,
    onTertiaryContainer = Color(0xFF144E3D),
    background = LightBgTop,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightInkMuted,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.55f),
    error = ErrorSoft,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF680927)
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkLavenderPrimary,
    onPrimary = Color(0xFF28184B),
    primaryContainer = DarkLavenderContainer,
    onPrimaryContainer = Color(0xFFEDE2FF),
    secondary = DarkPinkSecondary,
    onSecondary = Color(0xFF4C1432),
    secondaryContainer = DarkPinkContainer,
    onSecondaryContainer = Color(0xFFFFDCEE),
    tertiary = DarkMintTertiary,
    onTertiary = Color(0xFF0A392B),
    tertiaryContainer = DarkMintContainer,
    onTertiaryContainer = Color(0xFFCFF8E9),
    background = DarkBgTop,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.55f),
    error = ErrorSoftDark,
    onError = Color(0xFF560A22),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFD9E2)
)

private val YunaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun YunaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extras = if (darkTheme) {
        YunaExtraColors(
            bgTop = DarkBgTop,
            bgMid = DarkBgMid,
            bgBottom = DarkBgBottom,
            lavenderPill = DarkLavenderContainer,
            pinkPill = DarkPinkContainer,
            mintPill = DarkMintContainer,
            bubbleUser = Color(0xFF6B4BB5),
            bubbleYuna = DarkSurface,
            shadowTint = Color.Black.copy(alpha = 0.42f),
            sparkleColor = DarkLavenderPrimary.copy(alpha = 0.5f)
        )
    } else {
        YunaExtraColors(
            bgTop = LightBgTop,
            bgMid = LightBgMid,
            bgBottom = LightBgBottom,
            lavenderPill = LavenderSoft,
            pinkPill = PinkSoft,
            mintPill = MintSoft,
            bubbleUser = LavenderPrimary,
            bubbleYuna = LightSurface,
            shadowTint = LavenderPrimary.copy(alpha = 0.16f),
            sparkleColor = Color.White.copy(alpha = 0.85f)
        )
    }

    CompositionLocalProvider(LocalYunaColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YunaTypography,
            shapes = YunaShapes,
            content = content
        )
    }
}
