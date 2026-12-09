package com.soymeksika.app.ui.events

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * Whole seconds left until [target] (rounded up), refreshed on each second boundary and
 * stopping at zero. Only the composable that reads the returned state recomposes, so keep
 * the read inside the small piece of UI that shows the countdown.
 */
@Composable
internal fun rememberSecondsUntil(target: Instant): State<Long> =
    produceState(initialValue = secondsUntil(target), target) {
        while (true) {
            val millisLeft = target.toEpochMilli() - System.currentTimeMillis()
            value = secondsUntil(millisLeft)
            if (millisLeft <= 0) break
            // Wake up right when the shown second changes instead of drifting by a fixed 1000 ms.
            val toNextSecond = Math.floorMod(millisLeft, 1_000L)
            delay(if (toNextSecond == 0L) 1_000L else toNextSecond)
        }
    }

internal fun secondsUntil(target: Instant): Long = secondsUntil(target.toEpochMilli() - System.currentTimeMillis())

private fun secondsUntil(millisLeft: Long): Long = if (millisLeft <= 0) 0 else (millisLeft + 999) / 1_000

/** A duration in seconds split for display. */
internal data class TimeParts(val days: Long, val hours: Long, val minutes: Long, val seconds: Long) {
    companion object {
        fun of(totalSeconds: Long) = TimeParts(
            days = totalSeconds / 86_400,
            hours = totalSeconds % 86_400 / 3_600,
            minutes = totalSeconds % 3_600 / 60,
            seconds = totalSeconds % 60,
        )
    }
}

internal fun Long.twoDigits(): String = toString().padStart(2, '0')
