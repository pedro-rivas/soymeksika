package com.soymeksika.app.ui.game

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.data.model.RoundOutcome

private const val SUPPORT_EMAIL = "hola@soymeksika.com"

/** The turbo phase (last 15 s): the music speeds up. */
private const val TURBO_MS = 45_000L

/** Entry point for a round (3a–3f, 5b, 5c). [eventId] null = practice. */
@Composable
fun GameRoute(eventId: String?, onExit: () -> Unit, onOpenLeaderboard: (eventId: String) -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel = viewModel { GameViewModel(eventId, container.game, container.tracker) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exitDialog by viewModel.exitDialog.collectAsStateWithLifecycle()
    val (feedback, feel) = rememberGameFeedback()

    // Back mid-round asks first (and holds the countdown); after the round it simply goes home.
    BackHandler {
        when (state) {
            is GameUiState.Ready, is GameUiState.Playing -> viewModel.showExitDialog()
            is GameUiState.Submitting -> Unit // the result is on its way; don't drop it
            GameUiState.AdLoading -> viewModel.closeAd()
            else -> onExit()
        }
    }

    when (val s = state) {
        is GameUiState.Starting -> ReadyScreen(header = null, practice = s.practice, count = null)
        GameUiState.StartFailed -> StartFailedScreen(onRetry = viewModel::startRound, onExit = onExit)
        GameUiState.NeedsAd -> NeedsAdScreen(onWatchAd = viewModel::watchAd, onExit = onExit)
        is GameUiState.Ready -> {
            LaunchedEffect(s.count) { feedback.onCountdown(go = s.count == 0) }
            ReadyScreen(s.header, s.header.practice, s.count)
        }
        is GameUiState.Playing -> {
            // One simulation step per frame. Only the field's draw pass and the HUD leaves read
            // the frame time, so this screen does not recompose while the round runs.
            LaunchedEffect(s.clock) {
                feedback.startMusic()
                var lastSeconds = -1
                var turbo = false
                while (true) {
                    withFrameMillis { }
                    if (!viewModel.onFrame(SystemClock.uptimeMillis())) break
                    val seconds = s.clock.secondsLeft
                    if (seconds != lastSeconds) {
                        lastSeconds = seconds
                        feedback.onSecondsLeft(seconds)
                    }
                    if (!turbo && s.clock.elapsedMs >= TURBO_MS) {
                        turbo = true
                        feedback.onTurbo()
                    }
                }
            }
            DisposableEffect(s.clock) { onDispose { feedback.stopMusic() } }
            PlayScreen(
                clock = s.clock,
                best = s.header.personalBest,
                showNumbers = feel.floatingNumbers,
                shakeOnMiss = feel.shakeOnMiss,
                onTap = { t, x, y -> feedback.onTap(viewModel.onTap(t, x, y), s.clock.streak) },
            )
        }
        is GameUiState.Submitting -> {
            LaunchedEffect(Unit) { feedback.onTimeUp() }
            SubmittingScreen()
        }
        is GameUiState.Result -> when (val outcome = s.outcome) {
            is RoundOutcome.Accepted -> TimeUpScreen(
                outcome = outcome,
                stats = s.stats,
                onWatchAd = viewModel::watchAd,
                onOpenLeaderboard = { (s.header.eventId ?: eventId)?.let(onOpenLeaderboard) },
                onShare = { shareScore(context, outcome.score) },
                onExit = onExit,
            )
            is RoundOutcome.Practice -> PracticeTimeUpScreen(outcome.score, s.stats, onPlayAgain = viewModel::startRound, onExit = onExit)
            is RoundOutcome.Rejected -> RejectedScreen(
                outcome = outcome,
                onAcknowledge = onExit,
                onAppeal = { appeal(context, s.roundId) },
            )
            is RoundOutcome.PendingUpload -> OfflineScreen(outcome.score, s.retrying, onRetry = viewModel::retryUpload)
            is RoundOutcome.NotCounted -> NotCountedScreen(outcome, onExit = onExit)
        }
        GameUiState.AdLoading -> AdLoadingScreen(onClose = viewModel::closeAd)
        is GameUiState.AdUnavailable -> AdUnavailableScreen(s.reason, s.secondsLeft, onRetry = viewModel::watchAd, onExit = onExit)
    }

    val s = state
    if (exitDialog && (s is GameUiState.Ready || s is GameUiState.Playing)) {
        ExitDialog(onConfirm = onExit, onDismiss = viewModel::dismissExitDialog)
    }
}

/** Android share sheet with "Hice 118 puntos en SoyMeksika 🇲🇽 ¿Me ganas?". */
private fun shareScore(context: Context, score: Int) {
    val text = context.resources.getQuantityString(R.plurals.game_share_text, score, score)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

/** Opens the mail app to appeal a rejected round. */
private fun appeal(context: Context, roundId: String) {
    // Mail apps ignore EXTRA_SUBJECT on ACTION_SENDTO, so the subject goes in the mailto URI.
    val subject = Uri.encode(context.getString(R.string.rejected_appeal_subject, roundId))
    val mail = Intent(Intent.ACTION_SENDTO, "mailto:$SUPPORT_EMAIL?subject=$subject".toUri())
    try {
        context.startActivity(mail)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.rejected_no_mail_app, Toast.LENGTH_LONG).show()
    }
}
