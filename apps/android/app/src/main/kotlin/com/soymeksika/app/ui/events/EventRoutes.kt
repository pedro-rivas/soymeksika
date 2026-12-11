package com.soymeksika.app.ui.events

import com.soymeksika.app.ui.components.rememberNotificationPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.appContainer

/** Home tab: live event, next event or nothing scheduled (2a–2c). */
@Composable
fun HomeRoute(
    onPlay: (eventId: String) -> Unit,
    onPractice: () -> Unit,
    onOpenEvent: (eventId: String) -> Unit,
    onOpenLeaderboard: (eventId: String) -> Unit,
    onOpenEventResults: (eventId: String) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { HomeViewModel(container.events, container.auth, container.reminders) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val requestNotifications = rememberNotificationPermission()
    HomeScreen(
        state = state,
        onPlay = onPlay,
        onPractice = onPractice,
        onOpenEvent = onOpenEvent,
        onOpenLeaderboard = onOpenLeaderboard,
        onOpenEventResults = onOpenEventResults,
        onSetJoined = { event, join ->
            // Joining asks for the notification permission (for the reminder); the player joins
            // either way. Leaving never needs it.
            if (join) requestNotifications { viewModel.setJoined(event, true) } else viewModel.setJoined(event, false)
        },
        onEnableNotifications = { requestNotifications { granted -> if (granted) viewModel.enableNotifications() } },
        onRetry = viewModel::retry,
    )
}

/** Event detail (2d). The NavDisplay scopes the view model to this back stack entry. */
@Composable
fun EventDetailRoute(eventId: String, onBack: () -> Unit, onPlay: () -> Unit, onOpenRules: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { EventDetailViewModel(eventId, container.events) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EventDetailScreen(
        state = state,
        onBack = onBack,
        onPlay = onPlay,
        onOpenRules = onOpenRules,
        onRetry = viewModel::retry,
    )
}
