package com.soymeksika.app.ui.rewards

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.R
import com.soymeksika.app.appContainer

// Leaderboard (4a), event ended (4b), badge unlocked (4c), trophy case (4d).
// Each route wires its ViewModel to a stateless screen.

@Composable
fun LeaderboardRoute(
    eventId: String?,
    showPast: Boolean,
    onOpenEventResults: (eventId: String) -> Unit,
    onOpenPlayer: (eventId: String, playerId: String) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { LeaderboardViewModel(eventId, container.events, showPast) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LeaderboardScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onRefresh = viewModel::refresh,
        onRetryCurrent = viewModel::retryCurrent,
        onRetryPast = viewModel::retryPast,
        onOpenEventResults = onOpenEventResults,
        onOpenPlayer = onOpenPlayer,
    )
}

@Composable
fun EventEndedRoute(
    eventId: String,
    onBack: () -> Unit,
    onOpenBadge: (badgeId: String) -> Unit,
    onOpenLeaderboard: () -> Unit,
) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { EventEndedViewModel(eventId, container.events) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventEndedScreen(
        state = state,
        onBack = onBack,
        onOpenBadge = onOpenBadge,
        onOpenLeaderboard = onOpenLeaderboard,
        onRetry = viewModel::retry,
    )
}

@Composable
fun BadgeUnlockedRoute(badgeId: String, onClose: () -> Unit, onOpenTrophies: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel = viewModel { BadgeUnlockedViewModel(badgeId, container.events, container.rewards) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chooserTitle = stringResource(R.string.badge_share_chooser)
    BadgeUnlockedScreen(
        state = state,
        onClose = onClose,
        onShare = { text ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(send, chooserTitle))
        },
        onOpenTrophies = onOpenTrophies,
        onRetry = viewModel::retry,
    )
}

@Composable
fun EventHistoryRoute(onBack: () -> Unit, onOpen: (com.soymeksika.app.data.model.PlayedEvent) -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { EventHistoryViewModel(container.events) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventHistoryScreen(state = state, onBack = onBack, onOpen = onOpen, onRetry = viewModel::retry)
}

@Composable
fun TrophyCaseRoute(onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { TrophyCaseViewModel(container.rewards) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TrophyCaseScreen(state = state, onBack = onBack, onRetry = viewModel::retry)
}
