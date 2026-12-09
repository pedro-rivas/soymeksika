package com.soymeksika.app.ui.game

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soymeksika.app.appContainer
import com.soymeksika.app.audio.SoundFx
import com.soymeksika.app.data.GameFeel

/**
 * Sound and vibration for a round, following Perfil → Sonido y vibración.
 *
 * Haptics follow Android's guidance: short and crisp, through Compose's [HapticFeedback] (no
 * VIBRATE permission, respects the phone's touch-feedback setting) and throttled so they never
 * queue up behind fast tapping: hits at most every 75 ms, misses every 150 ms.
 */
@Stable
class GameFeedback internal constructor(
    private val sound: SoundFx,
    private val haptics: HapticFeedback,
    private val feel: () -> GameFeel,
) {
    private var lastHapticAt = 0L
    private var lastMissHapticAt = 0L

    fun onTap(result: TapResult, streak: Int) {
        val f = feel()
        when (result) {
            TapResult.HIT -> {
                if (f.soundEffects) sound.hit(streak)
                buzz(f, HapticFeedbackType.SegmentFrequentTick, minGapMs = HIT_GAP_MS)
            }
            TapResult.MILESTONE -> {
                if (f.soundEffects) sound.milestone()
                buzz(f, HapticFeedbackType.Confirm, minGapMs = 0)
            }
            TapResult.MISS -> {
                if (f.soundEffects) sound.miss()
                val now = SystemClock.uptimeMillis()
                if (now - lastMissHapticAt >= MISS_GAP_MS) {
                    lastMissHapticAt = now
                    buzz(f, HapticFeedbackType.Reject, minGapMs = 0)
                }
            }
            TapResult.IGNORED -> Unit
        }
    }

    /** 3-2-1 beeps, then the "go" tone. */
    fun onCountdown(go: Boolean) {
        if (feel().soundEffects) sound.countdown(go)
    }

    /** Called once per second of the round; the last 10 tick, and the music ducks. */
    fun onSecondsLeft(seconds: Int) {
        val f = feel()
        val final = seconds in 1..10
        sound.duckMusic(final)
        if (!final) return
        if (f.soundEffects) sound.tick()
        // Skipped when a hit just buzzed, so the two don't blur together.
        buzz(f, HapticFeedbackType.SegmentTick, minGapMs = 80)
    }

    fun onTurbo() = sound.setMusicFast(true)

    fun startMusic() {
        val f = feel()
        if (f.music) sound.startMusic(f.musicVolume)
    }

    fun stopMusic() = sound.stopMusic()

    fun onTimeUp() {
        val f = feel()
        sound.stopMusic()
        if (f.soundEffects) sound.whistle()
        buzz(f, HapticFeedbackType.LongPress, minGapMs = 0)
    }

    private fun buzz(f: GameFeel, type: HapticFeedbackType, minGapMs: Long) {
        if (!f.vibration) return
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticAt < minGapMs) return
        lastHapticAt = now
        haptics.performHapticFeedback(type)
    }

    private companion object {
        const val HIT_GAP_MS = 75L
        const val MISS_GAP_MS = 150L
    }
}

@Composable
internal fun rememberGameFeedback(): Pair<GameFeedback, GameFeel> {
    val container = LocalContext.current.appContainer
    val haptics = LocalHapticFeedback.current
    val feel by container.gameFeel.state.collectAsStateWithLifecycle()
    val currentFeel by rememberUpdatedState(feel)
    val feedback = remember(haptics) { GameFeedback(container.sound, haptics) { currentFeel } }
    return feedback to feel
}
