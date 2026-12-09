package com.soymeksika.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette from the design canvas (dark only). */
@Immutable
data class SoyColors(
    val ground: Color = Color(0xFF14101C),
    val surface: Color = Color(0xFF221B2E),
    val surfaceHigh: Color = Color(0xFF2E2540),
    val rosa: Color = Color(0xFFD6006F),
    val rosaLight: Color = Color(0xFFFF8CC6),
    val gold: Color = Color(0xFFFFC83D),
    val onGold: Color = Color(0xFF1A1206),
    val green: Color = Color(0xFF3DDC97),
    val text: Color = Color(0xFFF5F1FA),
    val muted: Color = Color(0xFFA99DB8),
)

val LocalSoyColors = staticCompositionLocalOf { SoyColors() }

private val soyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 64.sp, lineHeight = 64.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 38.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp),
)

@Composable
fun SoyMeksikaTheme(content: @Composable () -> Unit) {
    val colors = SoyColors()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = colors.rosa,
            onPrimary = Color.White,
            secondary = colors.gold,
            onSecondary = colors.onGold,
            background = colors.ground,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            onSurfaceVariant = colors.muted,
        ),
        typography = soyTypography,
    ) {
        CompositionLocalProvider(LocalSoyColors provides colors, content = content)
    }
}
