package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.ui.theme.LocalSoyColors

/**
 * The big medal of the "insignia desbloqueada" screen, drawn from the design's 220 x 250 SVG:
 * two ribbons, the medal disc, a dashed ring, a dark center and two lines of text.
 * Everything that allocates (paths, stroke, text layouts) lives in drawWithCache.
 */
@Composable
internal fun MedalArt(
    upper: String,
    lower: String,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val textStyle = MaterialTheme.typography.displayMedium.copy(lineHeight = TextUnit.Unspecified, textAlign = TextAlign.Center)
    Spacer(
        modifier
            .size(220.dp, 250.dp)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Image
            }
            .drawWithCache {
                // One design unit of the SVG viewBox, in px.
                val u = size.width / 220f
                val unitToSp = u / (density * fontScale)
                val leftRibbon = Path().apply {
                    moveTo(70 * u, 150 * u)
                    lineTo(50 * u, 245 * u)
                    lineTo(85 * u, 225 * u)
                    lineTo(100 * u, 250 * u)
                    lineTo(115 * u, 165 * u)
                    close()
                }
                val rightRibbon = Path().apply {
                    moveTo(150 * u, 150 * u)
                    lineTo(170 * u, 245 * u)
                    lineTo(135 * u, 225 * u)
                    lineTo(120 * u, 250 * u)
                    lineTo(105 * u, 165 * u)
                    close()
                }
                val center = Offset(110 * u, 100 * u)
                val dashedRing = Stroke(width = 3 * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 6 * u)))
                // Short words ("TOP") use the design's 40 size; longer ones shrink to stay inside the disc.
                val upperUnits = if (upper.length <= 3) 40f else 24f
                val upperLayout = measurer.measure(
                    upper,
                    textStyle.copy(fontSize = (upperUnits * unitToSp).sp, color = color),
                    maxLines = 1,
                    softWrap = false,
                )
                val lowerLayout = measurer.measure(
                    lower,
                    textStyle.copy(fontSize = (40f * unitToSp).sp, color = Color.White),
                    maxLines = 1,
                    softWrap = false,
                )
                // SVG text y is the baseline: 96 for the upper line, 136 for the lower one.
                val upperTopLeft = Offset(center.x - upperLayout.size.width / 2f, 96 * u - upperLayout.firstBaseline)
                val lowerTopLeft = Offset(center.x - lowerLayout.size.width / 2f, 136 * u - lowerLayout.firstBaseline)
                onDrawBehind {
                    drawPath(leftRibbon, colors.rosaDeep)
                    drawPath(rightRibbon, colors.rosa)
                    drawCircle(color, radius = 92 * u, center = center)
                    drawCircle(colors.onGold.copy(alpha = 0.25f), radius = 76 * u, center = center, style = dashedRing)
                    drawCircle(colors.onGold, radius = 64 * u, center = center)
                    drawText(upperLayout, topLeft = upperTopLeft)
                    drawText(lowerLayout, topLeft = lowerTopLeft)
                }
            },
    )
}

/** Confetti dots and dashes behind the top of the screen (design: 390 x 420 SVG placed 40 px down). */
internal fun Modifier.confetti(gold: Color, green: Color, rosa: Color, white: Color): Modifier = drawBehind {
    val u = size.width / 390f
    val top = 40 * u
    fun at(x: Float, y: Float) = Offset(x * u, top + y * u)
    drawCircle(gold, 5 * u, at(60f, 60f))
    drawCircle(green, 4 * u, at(330f, 90f))
    drawCircle(rosa, 5 * u, at(340f, 290f))
    drawCircle(white, 3 * u, at(40f, 200f))
    val dash = Size(10 * u, 4 * u)
    val radius = CornerRadius(2 * u)
    fun dashAt(x: Float, y: Float, degrees: Float, c: Color) {
        rotate(degrees, pivot = at(x + 5, y + 2)) { drawRoundRect(c, at(x, y), dash, radius) }
    }
    dashAt(300f, 40f, 30f, rosa)
    dashAt(80f, 300f, -20f, gold)
    dashAt(200f, 20f, 60f, green)
}
