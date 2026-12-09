package com.soymeksika.app.ui.game

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.R
import com.soymeksika.app.ui.theme.LocalSoyColors
import com.soymeksika.game.GameRules
import com.soymeksika.game.RoundSim
import com.soymeksika.game.Tap
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.ceil

internal enum class RoundPhase { COUNTDOWN, PLAYING, OVER, AD }

/**
 * One round state, kept in a ViewModel so a configuration change (dark mode, font size,
 * split screen) does not restart the round. Mutable on purpose: [RoundSim] is plain Kotlin, and [frameMs]
 * is the only Compose state the field reads, so the canvas redraws once per frame
 * without recomposing the screen.
 */
internal class RoundState : ViewModel() {
    var phase by mutableStateOf(RoundPhase.COUNTDOWN)
    var frameMs by mutableLongStateOf(0L)
    var score by mutableIntStateOf(0)
    var misses by mutableIntStateOf(0)
    var countdown by mutableIntStateOf(3)

    /** The Back dialog holds the countdown, so deciding to leave costs no play time. */
    var countdownPaused by mutableStateOf(false)

    // TODO(backend): the seed comes from POST /api/rounds/start, and taps go to /api/rounds/finish.
    var seed: String = UUID.randomUUID().toString()
    var sim = RoundSim(seed)
    val taps = mutableListOf<Tap>()
    var startedAt = 0L

    fun reset() {
        seed = UUID.randomUUID().toString()
        sim = RoundSim(seed)
        taps.clear()
        score = 0
        misses = 0
        frameMs = 0L
        countdown = 3
        countdownPaused = false
        phase = RoundPhase.COUNTDOWN
    }

    fun onTap(uptimeMs: Long, x: Double, y: Double) {
        if (phase != RoundPhase.PLAYING) return
        // A touch can carry a timestamp slightly older than the last frame the simulation
        // reached. Score it at the frame time, i.e. against the button the player saw, and
        // record that time so the server's replay evaluates exactly the same thing.
        val t = maxOf((uptimeMs - startedAt).toDouble(), sim.time)
        if (t < 0 || t > GameRules.ROUND_MS) return
        taps += Tap(t, x, y)
        sim.tap(t, x, y)
        score = sim.score
        misses = sim.misses
    }
}

@Composable
fun GameScreen(onExit: () -> Unit, modifier: Modifier = Modifier) {
    val round = viewModel<RoundState>()
    var confirmExit by remember { mutableStateOf(false) }
    val exit = {
        confirmExit = false
        round.reset()
        onExit()
    }

    // Back mid-round asks first; on the results screen it simply goes home.
    BackHandler {
        when (round.phase) {
            RoundPhase.COUNTDOWN -> {
                round.countdownPaused = true
                confirmExit = true
            }
            RoundPhase.PLAYING -> confirmExit = true
            RoundPhase.OVER, RoundPhase.AD -> exit()
        }
    }
    if (confirmExit) {
        ExitDialog(
            onConfirm = exit,
            onDismiss = {
                confirmExit = false
                round.countdownPaused = false
            },
        )
    }

    LaunchedEffect(round.phase) {
        when (round.phase) {
            RoundPhase.COUNTDOWN -> {
                while (round.countdown > 0) {
                    delay(1_000)
                    while (round.countdownPaused) delay(50)
                    round.countdown--
                }
                delay(500) // "¡Ya!"
                while (round.countdownPaused) delay(50)
                round.startedAt = SystemClock.uptimeMillis()
                round.phase = RoundPhase.PLAYING
            }
            RoundPhase.PLAYING -> {
                while (true) {
                    withFrameMillis { }
                    val t = SystemClock.uptimeMillis() - round.startedAt
                    round.sim.advance(t.toDouble())
                    round.frameMs = t
                    if (t >= GameRules.ROUND_MS) {
                        round.phase = RoundPhase.OVER
                        break
                    }
                }
            }
            RoundPhase.AD -> {
                // TODO(ads): show an AdMob rewarded ad; the server grants the new round via SSV.
                delay(2_000)
                round.reset()
            }
            RoundPhase.OVER -> Unit
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (round.phase != RoundPhase.AD) Hud(score = round.score, frameMs = { round.frameMs })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (round.phase) {
                RoundPhase.COUNTDOWN -> Countdown(round.countdown)
                RoundPhase.PLAYING -> PlayField(round)
                RoundPhase.OVER -> TimeUp(
                    score = round.score,
                    misses = round.misses,
                    onWatchAd = { round.phase = RoundPhase.AD },
                    onExit = exit,
                )
                RoundPhase.AD -> AdPlaceholder()
            }
        }
    }
}

@Composable
private fun Hud(score: Int, frameMs: () -> Long) {
    val colors = LocalSoyColors.current
    val elapsed = frameMs()
    val remaining = ((GameRules.ROUND_MS - elapsed) / 1000).coerceAtLeast(0.0)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$score", style = MaterialTheme.typography.displayLarge, color = colors.text)
                Text(
                    stringResource(R.string.game_points),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.muted,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            Text(
                stringResource(R.string.game_seconds, ceil(remaining).toInt()),
                style = MaterialTheme.typography.headlineLarge,
                color = if (remaining <= 10) colors.rosaLight else colors.gold,
            )
        }
        LinearProgressIndicator(
            progress = { (remaining / (GameRules.ROUND_MS / 1000)).toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = colors.gold,
            trackColor = colors.surface,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun PlayField(round: RoundState) {
    val colors = LocalSoyColors.current
    val label = stringResource(R.string.game_tap)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().padding(top = 12.dp)) {
        // Fit the logical field (1000 x 1400) into the available space, centred.
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val scale = minOf(w / GameRules.FIELD_W, h / GameRules.FIELD_H).toFloat()
        val origin = Offset(
            (w - GameRules.FIELD_W.toFloat() * scale) / 2f,
            (h - GameRules.FIELD_H.toFloat() * scale) / 2f,
        )

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(scale, origin) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                if (!change.changedToDown()) continue
                                change.consume()
                                val p = (change.position - origin) / scale
                                round.onTap(change.uptimeMillis, p.x.toDouble(), p.y.toDouble())
                            }
                        }
                    }
                },
        ) {
            val t = round.frameMs.toDouble()
            val pos = round.sim.position
            val center = origin + Offset(pos.x.toFloat(), pos.y.toFloat()) * scale
            val radius = (GameRules.sizeAt(t) / 2).toFloat() * scale

            drawCircle(colors.rosa.copy(alpha = 0.25f), radius = radius * 1.18f, center = center)
            drawCircle(colors.rosa, radius = radius, center = center)

            val text = measurer.measure(
                label,
                TextStyle(color = Color.White, fontSize = (radius / 4.2f / density.fontScale / density.density).sp, fontWeight = FontWeight.ExtraBold),
            )
            drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
        }
    }
}

@Composable
private fun Countdown(value: Int) {
    val colors = LocalSoyColors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = if (value > 0) "$value" else "¡Ya!",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 120.sp, lineHeight = 120.sp),
            color = colors.gold,
        )
    }
}

@Composable
private fun TimeUp(score: Int, misses: Int, onWatchAd: () -> Unit, onExit: () -> Unit) {
    val colors = LocalSoyColors.current
    Column(
        Modifier.fillMaxSize().padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.timeup_title), style = MaterialTheme.typography.headlineLarge, color = colors.text)
        Text(pluralStringResource(R.plurals.timeup_score, score, score), style = MaterialTheme.typography.displayLarge, color = colors.gold)
        Text(pluralStringResource(R.plurals.timeup_misses, misses, misses), style = MaterialTheme.typography.bodyLarge, color = colors.muted)
        Button(
            onClick = onWatchAd,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.gold, contentColor = colors.onGold),
        ) {
            Text(stringResource(R.string.timeup_watch_ad), style = MaterialTheme.typography.labelLarge)
        }
        TextButton(onClick = onExit) {
            Text(stringResource(R.string.timeup_home), color = colors.rosaLight)
        }
    }
}

@Composable
private fun ExitDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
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

@Composable
private fun AdPlaceholder() {
    val colors = LocalSoyColors.current
    Column(
        Modifier.fillMaxSize().background(colors.surface, RoundedCornerShape(20.dp)),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = colors.gold, modifier = Modifier.size(40.dp))
        Text(stringResource(R.string.ad_placeholder), color = colors.muted)
    }
}
