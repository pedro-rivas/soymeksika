package com.soymeksika.app.ui.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.Display
import com.soymeksika.app.ui.theme.LocalSoyColors
import com.soymeksika.game.GameRules
import com.soymeksika.game.Phase

/** Play field background, a shade between ground and surface. */
internal val FieldColor = Color(0xFF1A1524)

private const val FIELD_ASPECT = (GameRules.FIELD_W / GameRules.FIELD_H).toFloat()
private const val DANGER_MS = 10_000.0
private const val POP_MS = 600L

/** Button label size relative to the button diameter, as in the design (22 px on 150 px). */
private const val LABEL_RATIO = 0.147f

// ------------------------------------------------------------------ 3a: starting / countdown

/**
 * 3a. [count] null means we are still waiting for the server; 3, 2, 1, then 0 for "¡Ya!".
 * [header] is null until the server has handed out the round.
 */
@Composable
internal fun ReadyScreen(header: RoundHeader?, practice: Boolean, count: Int?, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                roundHeaderText(practice, header?.eventName),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSoft,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .background(colors.surface, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            if (header != null) {
                Text(stringResource(R.string.game_best, header.personalBest), style = MaterialTheme.typography.labelMedium, color = colors.muted)
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
        ) {
            Text(
                stringResource(R.string.game_get_ready),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp),
                color = colors.textSoft,
                modifier = Modifier.semantics { heading() },
            )
            CountdownRing(count)
            Text(
                stringResource(R.string.game_ready_hint),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = colors.textSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 290.dp),
            )
        }
        Text(
            stringResource(R.string.game_server_note),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = colors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(14.dp))
                .padding(14.dp),
        )
    }
}

@Composable
internal fun roundHeaderText(practice: Boolean, eventName: String?): String = when {
    practice -> stringResource(R.string.game_header_practice)
    eventName != null -> stringResource(R.string.game_header_ranked, eventName)
    else -> stringResource(R.string.game_header_ranked_generic)
}

@Composable
private fun CountdownRing(count: Int?) {
    val colors = LocalSoyColors.current
    // The pink arc is the time left in the countdown: full at 3, empty at "¡Ya!".
    val progress by animateFloatAsState(if (count == null) 1f else count / 3f, tween(350), label = "countdown")
    Box(
        Modifier
            .size(232.dp)
            .drawWithCache {
                val width = 6.dp.toPx()
                val track = Stroke(width)
                val arc = Stroke(width, cap = StrokeCap.Round)
                val inset = width / 2 + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                onDrawBehind {
                    drawCircle(colors.surfaceHigh, radius = arcSize.width / 2, style = track)
                    drawArc(colors.rosa, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = arc)
                }
            }
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        when (count) {
            null -> CircularProgressIndicator(color = colors.gold)
            0 -> Text(
                stringResource(R.string.game_go),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp, lineHeight = 72.sp),
                color = colors.gold,
            )
            else -> Text(
                "$count",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 120.sp, lineHeight = 120.sp),
                color = colors.text,
            )
        }
    }
}

// ------------------------------------------------------------------ 3b / 3c: playing

/**
 * 3b/3c. Only the HUD leaves and the field's draw pass read the per-frame [RoundClock.elapsedMs];
 * this function itself does not recompose while the round runs.
 */
@Composable
internal fun PlayScreen(
    clock: RoundClock,
    best: Int,
    onTap: (uptimeMs: Long, x: Double, y: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Hud(clock, best)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            PlayField(clock, onTap, Modifier.aspectRatio(FIELD_ASPECT))
        }
    }
}

@Composable
private fun Hud(clock: RoundClock, best: Int) {
    val colors = LocalSoyColors.current
    val label = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.game_time_label), style = label, color = colors.muted)
                TimeLeft(clock)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.game_points_label), style = label, color = colors.muted)
                Text("${clock.score}", style = HudNumber, color = colors.text)
            }
        }
        TimeBar(clock)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LevelText(clock)
            BestOrRecord(clock, best)
        }
    }
}

private val HudNumber = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 44.sp)

/** Recomposes once per second, not once per frame. */
@Composable
private fun TimeLeft(clock: RoundClock) {
    val colors = LocalSoyColors.current
    val seconds by remember(clock) { derivedStateOf { clock.secondsLeft } }
    Text(
        stringResource(R.string.game_time, seconds / 60, seconds % 60),
        style = HudNumber,
        color = if (seconds <= 10) colors.danger else colors.gold,
    )
}

/** Progress bar drawn straight from the frame time, in the draw phase only. */
@Composable
private fun TimeBar(clock: RoundClock) {
    val colors = LocalSoyColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .drawBehind {
                val left = GameRules.ROUND_MS - clock.elapsedMs
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(colors.surfaceHigh, cornerRadius = radius)
                val fraction = (left / GameRules.ROUND_MS).toFloat().coerceIn(0f, 1f)
                if (fraction > 0f) {
                    drawRoundRect(
                        if (left <= DANGER_MS) colors.danger else colors.gold,
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = radius,
                    )
                }
            },
    )
}

@Composable
private fun LevelText(clock: RoundClock) {
    val phase by remember(clock) { derivedStateOf { GameRules.phaseAt(clock.elapsedMs.toDouble()) } }
    val text = when (phase) {
        Phase.STILL -> R.string.game_level_1
        Phase.JUMP_ON_TAP -> R.string.game_level_2
        Phase.SLOW_AUTO -> R.string.game_level_3
        Phase.FAST_AUTO -> R.string.game_level_4
    }
    Text(stringResource(text), style = MaterialTheme.typography.labelMedium, color = LocalSoyColors.current.textSoft)
}

@Composable
private fun BestOrRecord(clock: RoundClock, best: Int) {
    val colors = LocalSoyColors.current
    val record by remember(clock, best) { derivedStateOf { clock.score > best } }
    if (record) {
        Text(stringResource(R.string.game_new_record), style = MaterialTheme.typography.labelMedium, color = colors.green)
    } else {
        Text(stringResource(R.string.game_best, best), style = MaterialTheme.typography.labelMedium, color = colors.textSoft)
    }
}

/**
 * The logical field (1000 x 1400) scaled to this node's size. Everything per frame happens in
 * the draw pass: text is measured once per size and scaled, the trail path is rewound and reused.
 */
@Composable
private fun PlayField(clock: RoundClock, onTap: (Long, Double, Double) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val measurer = rememberTextMeasurer()
    val label = stringResource(R.string.game_button_label)
    val plusOne = stringResource(R.string.game_plus_one)
    val description = stringResource(R.string.cd_play_field)
    val currentOnTap by rememberUpdatedState(onTap)

    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .semantics { contentDescription = description }
            .pointerInput(clock) {
                awaitPointerEventScope {
                    while (true) {
                        val changes = awaitPointerEvent().changes
                        for (i in changes.indices) {
                            val change = changes[i]
                            if (!change.changedToDown()) continue
                            change.consume()
                            val ppu = size.width / GameRules.FIELD_W
                            currentOnTap(change.uptimeMillis, change.position.x / ppu, change.position.y / ppu)
                        }
                    }
                }
            }
            .drawWithCache {
                val ppu = (size.width / GameRules.FIELD_W).toFloat()
                val corner = CornerRadius(24.dp.toPx())
                val borderWidth = 1.5.dp.toPx()
                val border = Stroke(borderWidth)
                val dashed = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx())))
                val trailPath = Path()
                val fullRadius = (GameRules.SIZE_START / 2).toFloat() * ppu
                val labelText = measurer.measure(
                    label,
                    TextStyle(
                        color = Color.White,
                        fontFamily = Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = (fullRadius * 2 * LABEL_RATIO).toSp(),
                    ),
                )
                val popText = measurer.measure(
                    plusOne,
                    TextStyle(color = colors.green, fontWeight = FontWeight.Bold, fontSize = 18.sp),
                )
                val popRise = 28.dp.toPx()
                val popGap = 6.dp.toPx()
                val glow = colors.rosa.copy(alpha = 0.2f)

                onDrawBehind {
                    val now = clock.elapsedMs // per-frame state, read in draw only
                    val t = now.toDouble()

                    drawRoundRect(FieldColor, cornerRadius = corner)
                    drawRoundRect(
                        if (GameRules.ROUND_MS - t <= DANGER_MS) colors.danger else colors.surfaceHigh,
                        topLeft = Offset(borderWidth / 2, borderWidth / 2),
                        size = Size(size.width - borderWidth, size.height - borderWidth),
                        cornerRadius = corner,
                        style = border,
                    )

                    val pos = clock.sim.position
                    val cx = pos.x.toFloat() * ppu
                    val cy = pos.y.toFloat() * ppu
                    val radius = (GameRules.sizeAt(t) / 2).toFloat() * ppu

                    // Late round (3c): faint dashed trail through the last positions.
                    val trailSize = clock.trailSize
                    if (trailSize > 0 && GameRules.phaseAt(t) >= Phase.SLOW_AUTO) {
                        val trail = clock.trail
                        trailPath.rewind()
                        val first = (trailSize - 1) * 2
                        trailPath.moveTo(trail[first].toFloat() * ppu, trail[first + 1].toFloat() * ppu)
                        var i = first - 2
                        while (i >= 0) {
                            trailPath.lineTo(trail[i].toFloat() * ppu, trail[i + 1].toFloat() * ppu)
                            i -= 2
                        }
                        trailPath.lineTo(cx, cy)
                        drawPath(trailPath, colors.locked, style = dashed)
                        i = 0
                        while (i < trailSize * 2) {
                            drawCircle(colors.locked, radius, Offset(trail[i].toFloat() * ppu, trail[i + 1].toFloat() * ppu), style = dashed)
                            i += 2
                        }
                    }

                    val center = Offset(cx, cy)
                    drawCircle(glow, radius * 1.1f, center)
                    drawCircle(colors.rosa, radius, center)
                    scale(radius / fullRadius, center) {
                        drawText(
                            labelText,
                            topLeft = Offset(cx - labelText.size.width / 2f, cy - labelText.size.height / 2f),
                        )
                    }

                    val age = (now - clock.lastHitMs).coerceAtLeast(0L)
                    if (age < POP_MS) {
                        val p = age / POP_MS.toFloat()
                        drawText(
                            popText,
                            topLeft = Offset(
                                clock.lastHitX.toFloat() * ppu + popGap,
                                clock.lastHitY.toFloat() * ppu - popText.size.height - popGap - popRise * p,
                            ),
                            alpha = 1f - p,
                        )
                    }
                }
            },
    )
}

// ------------------------------------------------------------------ 4: submitting, errors, exit

@Composable
internal fun SubmittingScreen(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator(color = colors.gold)
        Text(stringResource(R.string.game_submitting), style = MaterialTheme.typography.titleMedium, color = colors.textSoft)
    }
}

@Composable
internal fun StartFailedScreen(onRetry: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(onBack = onExit, close = true)
        ErrorBox(stringResource(R.string.game_start_error), onRetry = onRetry, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun ExitDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalSoyColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(stringResource(R.string.exit_title), color = colors.text) },
        text = { Text(stringResource(R.string.exit_body), color = colors.muted) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.exit_confirm), color = colors.rosaLight) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.exit_dismiss), color = colors.gold) }
        },
    )
}

// ------------------------------------------------------------------ previews

private val previewHeader = RoundHeader("reto-navideno", "Reto Navideño", practice = false, personalBest = 87)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ReadyPreview() {
    SoyPreview { ReadyScreen(previewHeader, practice = false, count = 2) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun StartingPracticePreview() {
    SoyPreview { ReadyScreen(header = null, practice = true, count = null) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PlayingPreview() {
    val clock = RoundClock("preview").apply {
        elapsedMs = 22_000
        score = 34
    }
    SoyPreview { PlayScreen(clock, best = 87, onTap = { _, _, _ -> }) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PlayingLatePreview() {
    val clock = RoundClock("preview").apply {
        advanceTo(52_000)
        score = 112
        lastHitMs = 51_800
        lastHitX = 520.0
        lastHitY = 640.0
    }
    SoyPreview { PlayScreen(clock, best = 87, onTap = { _, _, _ -> }) }
}

@Preview(widthDp = 390, heightDp = 300)
@Composable
private fun SubmittingPreview() {
    SoyPreview { SubmittingScreen() }
}
