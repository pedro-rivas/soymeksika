package com.soymeksika.app.ui.game

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.analytics.Events
import com.soymeksika.app.analytics.NoopTracker
import com.soymeksika.app.analytics.Tracker
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.NoPlaysLeftException
import com.soymeksika.app.data.mock.DemoSettings
import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.game.GameRules
import com.soymeksika.game.RoundSim
import com.soymeksika.game.Tap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** What the round header shows: event or practice, and the best score to beat. */
data class RoundHeader(
    val eventId: String?,
    val eventName: String?,
    val practice: Boolean,
    val personalBest: Int,
)

/** The round screens, from asking the server for a turn to the result (3a–3f, 5b, 5c). */
sealed interface GameUiState {
    /** Waiting for POST /api/rounds/start. */
    data class Starting(val practice: Boolean) : GameUiState

    data object StartFailed : GameUiState

    /** No official round left: watch a rewarded ad to get one. */
    data object NeedsAd : GameUiState

    /** 3a. [count] goes 3, 2, 1, then 0 for "¡Ya!". */
    data class Ready(val header: RoundHeader, val count: Int) : GameUiState

    /** 3b/3c. Everything that changes per frame lives in [clock], not in this flow. */
    data class Playing(val header: RoundHeader, val clock: RoundClock) : GameUiState

    /** Time is up: "¡Tiempo!" first, then "Verificando partida…" while the server scores it. */
    data class Submitting(val score: Int) : GameUiState

    /** 3d, 5b or 5c. [retrying] is true while a pending upload is being sent again. */
    data class Result(
        val header: RoundHeader,
        val roundId: String,
        val outcome: RoundOutcome,
        val retrying: Boolean = false,
        /** What the phone counted, for the results screen (the server's score is in [outcome]). */
        val stats: RoundStats = RoundStats(),
    ) : GameUiState

    /** 3e. The real ad SDK draws the ad; the app only shows the reward countdown. */
    data class AdPlaying(val secondsLeft: Int, val totalSeconds: Int) : GameUiState

    /** 3f. [secondsLeft] counts down to the next attempt (NoFill). */
    data class AdUnavailable(val reason: AdResult, val secondsLeft: Long) : GameUiState
}

/**
 * One round in progress. Plain Kotlin [RoundSim] plus the two Compose states the screen reads:
 * [elapsedMs] changes every frame and is read only in draw or in tiny leaf composables;
 * [score] changes on hits. The rest (hit pop, trail) is read in the draw pass, which already
 * runs every frame while the round is on.
 */
enum class TapResult { HIT, MILESTONE, MISS, IGNORED }

/** The round as the phone counted it: shown as "aciertos − fallos" on the results screen. */
data class RoundStats(val hits: Int = 0, val misses: Int = 0, val bestStreak: Int = 0)

/**
 * A small ring of recent taps (time, position, hit or miss, streak) for the floating numbers and
 * ripples. Plain arrays, no allocation per tap; at most [CAPACITY] are ever on screen.
 */
internal class TapFeedback {
    val timeMs = LongArray(CAPACITY) { -1_000_000L }
    val x = DoubleArray(CAPACITY)
    val y = DoubleArray(CAPACITY)
    val hit = BooleanArray(CAPACITY)
    val streak = IntArray(CAPACITY)
    private var next = 0

    fun add(t: Long, x: Double, y: Double, hit: Boolean, streak: Int) {
        timeMs[next] = t
        this.x[next] = x
        this.y[next] = y
        this.hit[next] = hit
        this.streak[next] = streak
        next = (next + 1) % CAPACITY
    }

    companion object {
        const val CAPACITY = 8
    }
}

@Stable
class RoundClock internal constructor(seed: String) {
    internal val sim = RoundSim(seed)
    internal val taps = ArrayList<Tap>(512)
    internal var startedAt = 0L

    var elapsedMs by mutableLongStateOf(0L)
        internal set
    var score by mutableIntStateOf(0)
        internal set

    /** Hits in a row; a miss resets it. Shown as "Racha ×N" from 10. */
    var streak by mutableIntStateOf(0)
        internal set
    var bestStreak = 0
        internal set

    /** Round time (ms) of the last hit, for the button pop. */
    internal var lastHitMs = -1_000_000L

    /** Round time (ms) of the last miss: tints the score red and drives the optional shake. */
    var lastMissMs by mutableLongStateOf(-1_000_000L)
        internal set

    /** Recent hits and misses for the floating "+1"/"−1" and the ripples, drawn every frame. */
    internal val feedback = TapFeedback()

    /** The two previous button positions, newest first: x0, y0, x1, y1. */
    internal val trail = DoubleArray(4)
    internal var trailSize = 0
    private var lastPosition = sim.position

    val secondsLeft: Int
        get() = ceil((GameRules.ROUND_MS - elapsedMs) / 1000).toInt().coerceAtLeast(0)

    /** Advance the simulation to [uptimeMs]. Returns the round time in ms. */
    internal fun advanceTo(uptimeMs: Long): Long {
        val t = uptimeMs - startedAt
        sim.advance(t.toDouble())
        trackJump()
        elapsedMs = t.coerceIn(0L, GameRules.ROUND_MS.toLong())
        return t
    }

    /** Registers a touch and says what happened, so the screen can play the matching sound and buzz. */
    internal fun tap(uptimeMs: Long, x: Double, y: Double): TapResult {
        // A touch can carry a timestamp slightly older than the last frame the simulation
        // reached. Score it at the frame time, i.e. against the button the player saw, and
        // record that time so the server's replay evaluates exactly the same thing.
        val t = maxOf((uptimeMs - startedAt).toDouble(), sim.time)
        if (t < 0 || t > GameRules.ROUND_MS) return TapResult.IGNORED
        taps += Tap(t, x, y)
        val hit = sim.tap(t, x, y)
        score = sim.score
        val result = if (hit) {
            lastHitMs = t.toLong()
            streak += 1
            bestStreak = maxOf(bestStreak, streak)
            if (streak % 10 == 0) TapResult.MILESTONE else TapResult.HIT
        } else {
            lastMissMs = t.toLong()
            streak = 0
            TapResult.MISS
        }
        feedback.add(t.toLong(), x, y, hit, streak)
        trackJump()
        return result
    }

    private fun trackJump() {
        val now = sim.position
        if (now === lastPosition) return
        trail[2] = trail[0]
        trail[3] = trail[1]
        trail[0] = lastPosition.x
        trail[1] = lastPosition.y
        trailSize = minOf(2, trailSize + 1)
        lastPosition = now
    }
}

/**
 * The round state machine. Kept in a ViewModel (scoped to the nav entry) so a configuration
 * change never restarts a round.
 */
class GameViewModel(
    private val eventId: String?,
    private val game: GameRepository,
    private val tracker: Tracker = NoopTracker,
) : ViewModel() {

    private val practice = eventId == null

    private val _state = MutableStateFlow<GameUiState>(GameUiState.Starting(practice))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    /** "¿Salir de la partida?" is open. It also holds the countdown. */
    private val _exitDialog = MutableStateFlow(false)
    val exitDialog: StateFlow<Boolean> = _exitDialog.asStateFlow()

    private var ticket: RoundTicket? = null
    private var loggedRoundId: String? = null
    private var header = RoundHeader(eventId, null, practice, 0)
    private var clock: RoundClock? = null
    private var finishedTaps: List<Tap> = emptyList()
    private var finishedScore = 0
    private var finishedStats = RoundStats()
    private var endedAt = 0L

    private var roundJob: Job? = null
    private var submitJob: Job? = null
    private var adJob: Job? = null
    private var timerJob: Job? = null

    init {
        startRound()
    }

    /** Ask the server for a turn, count down, then play. Also used for "play again". */
    fun startRound() {
        cancelJobs()
        _exitDialog.value = false
        clock = null
        _state.value = GameUiState.Starting(practice)
        roundJob = viewModelScope.launch {
            val result = try {
                game.startRound(eventId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            val t = result.getOrElse { error ->
                _state.value = if (error is NoPlaysLeftException) GameUiState.NeedsAd else GameUiState.StartFailed
                return@launch
            }
            ticket = t
            header = RoundHeader(t.eventId, t.eventName, t.practice, t.personalBest)
            for (count in 3 downTo 1) {
                _state.value = GameUiState.Ready(header, count)
                holdUnlessPaused(1_000)
            }
            _state.value = GameUiState.Ready(header, 0)
            holdUnlessPaused(500)

            tracker.event(Events.ROUND_START, "practice" to t.practice)
            val c = RoundClock(t.seed).apply { startedAt = SystemClock.uptimeMillis() }
            clock = c
            _state.value = GameUiState.Playing(header, c)
            // Frames stop while the app is in the background; end the round on time anyway.
            delay(GameRules.ROUND_MS.toLong() + 250)
            endRound()
        }
    }

    /** Called once per frame by the play screen. Returns false once the round is over. */
    fun onFrame(uptimeMs: Long): Boolean {
        val c = clock ?: return false
        if (_state.value !is GameUiState.Playing) return false
        if (c.advanceTo(uptimeMs) >= GameRules.ROUND_MS) {
            endRound()
            return false
        }
        return true
    }

    /** A touch in logical field coordinates. Returns what happened, for sound and vibration. */
    fun onTap(uptimeMs: Long, x: Double, y: Double): TapResult {
        if (_state.value !is GameUiState.Playing) return TapResult.IGNORED
        return clock?.tap(uptimeMs, x, y) ?: TapResult.IGNORED
    }

    fun showExitDialog() {
        val s = _state.value
        if (s is GameUiState.Ready || s is GameUiState.Playing) _exitDialog.value = true
    }

    fun dismissExitDialog() {
        _exitDialog.value = false
    }

    /** "Reintentar ahora" on the offline screen (and the automatic retries). */
    fun retryUpload() {
        val s = _state.value as? GameUiState.Result ?: return
        if (s.outcome !is RoundOutcome.PendingUpload || s.retrying) return
        timerJob?.cancel()
        _state.value = s.copy(retrying = true)
        submit()
    }

    /** "Ver anuncio y jugar otra vez", and "Reintentar" when no ad was available. */
    fun watchAd() {
        timerJob?.cancel()
        adJob?.cancel()
        _state.value = GameUiState.AdPlaying(AD_SECONDS, AD_SECONDS)
        adJob = viewModelScope.launch {
            val ticker = launch {
                for (left in AD_SECONDS - 1 downTo 0) {
                    delay(1_000)
                    _state.update { if (it is GameUiState.AdPlaying) it.copy(secondsLeft = left) else it }
                }
            }
            val result = try {
                game.showRewardedAd()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AdResult.NoFill
            }
            ticker.cancel()
            onAdResult(result)
        }
    }

    /** The close button on the ad (or Back): no reward. */
    fun closeAd() {
        if (_state.value !is GameUiState.AdPlaying) return
        adJob?.cancel()
        onAdResult(AdResult.ClosedEarly)
    }

    private fun onAdResult(result: AdResult) {
        tracker.event(Events.AD_RESULT, "result" to (result::class.simpleName ?: "unknown"))
        when (result) {
            AdResult.Rewarded -> startRound()
            AdResult.NoFill -> adUnavailable(result, NO_FILL_RETRY_SECONDS)
            AdResult.ClosedEarly -> adUnavailable(result, 0)
        }
    }

    private fun adUnavailable(reason: AdResult, seconds: Long) {
        timerJob?.cancel()
        _state.value = GameUiState.AdUnavailable(reason, seconds)
        if (seconds <= 0) return
        timerJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1_000)
                left--
                _state.update { if (it is GameUiState.AdUnavailable) it.copy(secondsLeft = left) else it }
            }
        }
    }

    private fun endRound() {
        val c = clock ?: return
        if (_state.value !is GameUiState.Playing) return
        roundJob?.cancel()
        _exitDialog.value = false
        finishedTaps = c.taps.toList()
        finishedScore = c.score
        finishedStats = RoundStats(hits = c.sim.hits, misses = c.sim.misses, bestStreak = c.bestStreak)
        endedAt = SystemClock.elapsedRealtime()
        _state.value = GameUiState.Submitting(c.score)
        submit()
    }

    private fun submit() {
        val t = ticket ?: return
        submitJob?.cancel()
        submitJob = viewModelScope.launch {
            val outcome = try {
                game.finishRound(t, finishedTaps)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RoundOutcome.PendingUpload(finishedScore)
            }
            _state.value = GameUiState.Result(header, t.roundId, outcome, stats = finishedStats)
            // Upload retries must not count the same round twice.
            if (loggedRoundId != t.roundId) tracker.event(
                Events.ROUND_END,
                "practice" to t.practice,
                "score" to finishedScore,
                "outcome" to (outcome::class.simpleName ?: "unknown"),
            ).also { loggedRoundId = t.roundId }
            if (outcome is RoundOutcome.Accepted && outcome.verifying) {
                // TODO(backend): the server confirms the replay; until then the mock clears it after a moment.
                timerJob = viewModelScope.launch {
                    delay(VERIFY_MS)
                    _state.update { s ->
                        if (s is GameUiState.Result && s.outcome === outcome) s.copy(outcome = outcome.copy(verifying = false)) else s
                    }
                }
            }
            val pendingFor = SystemClock.elapsedRealtime() - endedAt
            if (outcome is RoundOutcome.PendingUpload && pendingFor < UPLOAD_WINDOW_MS) {
                timerJob = viewModelScope.launch {
                    delay(AUTO_RETRY_MS)
                    retryUpload()
                }
            }
        }
    }

    /** Waits [ms] of countdown time; the time the exit dialog is open does not count. */
    private suspend fun holdUnlessPaused(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(TICK_MS, left)
            delay(step)
            if (!_exitDialog.value) left -= step
        }
    }

    private fun cancelJobs() {
        roundJob?.cancel()
        submitJob?.cancel()
        adJob?.cancel()
        timerJob?.cancel()
    }

    private companion object {
        const val TICK_MS = 50L
        val AD_SECONDS = (DemoSettings.AD_MS / 1000).toInt()
        const val VERIFY_MS = 3_000L
        const val NO_FILL_RETRY_SECONDS = 30L
        const val AUTO_RETRY_MS = 15_000L

        /** A finished round can still be sent up to 10 minutes after it ended. */
        const val UPLOAD_WINDOW_MS = 10 * 60_000L
    }
}
