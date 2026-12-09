package com.soymeksika.app.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private class Piece(
    val vx: Float,
    val vy: Float,
    val spin: Float,
    val flip: Float,
    val sway: Float,
    val w: Float,
    val h: Float,
    val color: Int,
    val delay: Float,
)

/**
 * A confetti burst over the whole screen: [pieces] paper bits shoot up from just above the score,
 * then tumble down with gravity and drag and fade out. Drawn in one Canvas (no recomposition per
 * frame) and it never takes touches, so the buttons underneath work during the burst.
 */
@Composable
internal fun ConfettiBurst(pieces: Int, modifier: Modifier = Modifier, startDelayMs: Long = 0) {
    if (pieces <= 0) return
    val colors = LocalSoyColors.current
    val palette = remember(colors) { listOf(colors.gold, colors.green, colors.rosaLight, colors.rosa, colors.text) }
    val parts = remember(pieces) {
        val r = Random(pieces)
        List(pieces) {
            Piece(
                vx = (r.nextFloat() - 0.5f) * 1.6f,
                vy = -(0.7f + r.nextFloat() * 0.9f),
                spin = (r.nextFloat() - 0.5f) * 720f,
                flip = 4f + r.nextFloat() * 8f,
                sway = r.nextFloat() * 6.28f,
                w = 6f + r.nextFloat() * 6f,
                h = 3f + r.nextFloat() * 3f,
                color = it % palette.size,
                delay = r.nextFloat() * 0.12f,
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(startDelayMs)
        progress.animateTo(1f, tween(CONFETTI_MS, easing = LinearEasing))
    }
    Canvas(modifier.fillMaxSize()) {
        val p = progress.value
        if (p <= 0f || p >= 1f) return@Canvas
        val seconds = p * CONFETTI_MS / 1000f
        val ox = size.width / 2f
        val oy = size.height * 0.28f
        val unit = 1.dp.toPx()
        for (piece in parts) {
            val t = seconds - piece.delay
            if (t <= 0f) continue
            // Fast burst slowed by air drag, then gravity takes over.
            val drag = (1f - exp(-DRAG * t)) / DRAG
            val x = ox + piece.vx * size.width * drag + sin(piece.sway + t * 5f) * 8f * unit
            val y = oy + piece.vy * size.height * drag + 0.5f * GRAVITY * size.height * t * t
            if (y > size.height + 20 * unit) continue
            val alpha = if (p < 0.75f) 1f else (1f - p) / 0.25f
            val w = piece.w * unit
            val h = piece.h * unit
            val center = Offset(x, y)
            rotate(piece.spin * t, center) {
                // Paper flipping over: the piece gets thin and wide again.
                scale(abs(cos(piece.flip * t)).coerceAtLeast(0.15f), 1f, center) {
                    drawRect(
                        palette[piece.color].copy(alpha = alpha),
                        topLeft = Offset(x - w / 2, y - h / 2),
                        size = Size(w, h),
                    )
                }
            }
        }
    }
}

/** Pieces for the end of a round: none for 0 points, a bigger burst for a new personal best. */
internal fun confettiPieces(score: Int, newRecord: Boolean): Int = when {
    score <= 0 -> 0
    newRecord -> 150
    else -> 70
}

private const val CONFETTI_MS = 2_600
private const val DRAG = 1.8f
private const val GRAVITY = 0.9f
