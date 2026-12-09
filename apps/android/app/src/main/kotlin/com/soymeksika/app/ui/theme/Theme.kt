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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R

/** Palette from the design canvas. The app is dark only. */
@Immutable
data class SoyColors(
    val ground: Color = Color(0xFF14101C),
    val surface: Color = Color(0xFF221B2E),
    /** Bottom bar and other app chrome. */
    val chrome: Color = Color(0xFF1A1524),
    val surfaceHigh: Color = Color(0xFF2E2540),
    val locked: Color = Color(0xFF3A2F4D),
    val rosa: Color = Color(0xFFD6006F),
    val rosaDeep: Color = Color(0xFFB0005B),
    val rosaLight: Color = Color(0xFFFF8CC6),
    val gold: Color = Color(0xFFFFC83D),
    val silver: Color = Color(0xFFD5D9E3),
    val bronze: Color = Color(0xFFE9A36B),
    val onGold: Color = Color(0xFF1A1206),
    val green: Color = Color(0xFF3DDC97),
    val danger: Color = Color(0xFFFF6B6B),
    val text: Color = Color(0xFFF5F1FA),
    val textSoft: Color = Color(0xFFC9BFD6),
    val muted: Color = Color(0xFFA99DB8),
)

val LocalSoyColors = staticCompositionLocalOf { SoyColors() }

/**
 * Inter for everything. The design uses Bricolage Grotesque for headings; until that font
 * is bundled, headings use Inter Bold (see [SoyType.display]).
 */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Heading family. Swap for Bricolage Grotesque when the font file is added to res/font. */
val Display = Inter

private val soyTypography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 64.sp, lineHeight = 66.sp),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp),
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp * 12,
    ),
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
            tertiary = colors.green,
            background = colors.ground,
            onBackground = colors.text,
            surface = colors.ground,
            onSurface = colors.text,
            surfaceVariant = colors.surface,
            onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surfaceHigh,
            outline = colors.locked,
            error = colors.danger,
        ),
        typography = soyTypography,
    ) {
        CompositionLocalProvider(LocalSoyColors provides colors, content = content)
    }
}
