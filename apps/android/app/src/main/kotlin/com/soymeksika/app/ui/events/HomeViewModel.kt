package com.soymeksika.app.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.push.EventReminders
import com.soymeksika.app.data.model.Session
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val nickname: String? = null,
    val notificationsOn: Boolean = false,
    val content: HomeContent = HomeContent.Loading,
)

sealed interface HomeContent {
    data object Loading : HomeContent

    data object Error : HomeContent

    data class Ready(val home: HomeState) : HomeContent
}

class HomeViewModel(
    private val events: EventRepository,
    private val auth: AuthRepository,
    private val reminders: EventReminders? = null,
) : ViewModel() {

    private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Follows [EventRepository.home], which also reacts to the demo switch. The spinner is only
     * shown on first load and on retry: when collection restarts (coming back to the tab) the
     * last content stays on screen until fresh data arrives.
     *
     * When loading fails (offline, server error) Home keeps what it already shows and tries again
     * on its own, waiting a little longer each time (up to 30 s). The error screen, with its
     * "Reintentar" button, only appears when there is nothing to show yet.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<HomeContent> = retries
        .map { true }
        .onStart { emit(false) }
        .flatMapLatest { isRetry ->
            var shown = false
            events.home()
                .onEach { home -> reminders?.sync(home.upcomingEvents()) }
                .map<HomeState, HomeContent> { HomeContent.Ready(it) }
                .onEach { shown = true }
                .onStart { if (isRetry) emit(HomeContent.Loading) }
                .retryWhen { _, attempt ->
                    if (!shown) emit(HomeContent.Error)
                    delay(retryDelayMs(attempt))
                    true
                }
        }

    val uiState: StateFlow<HomeUiState> = combine(content, auth.session) { content, session ->
        val player = (session as? Session.SignedIn)?.player
        HomeUiState(
            nickname = player?.nickname,
            notificationsOn = player?.notificationsOn == true,
            content = content,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun retry() {
        retries.tryEmit(Unit)
    }

    /** "Unirme" / leave an upcoming event; the reminder follows right away. */
    fun setJoined(event: GameEvent, joined: Boolean) {
        viewModelScope.launch {
            runCatching { events.setJoined(event.id, joined) }
                .onSuccess { if (joined) reminders?.schedule(event) else reminders?.cancel(event.id) }
        }
    }

    fun enableNotifications() {
        viewModelScope.launch { auth.setNotifications(true) }
    }
}

/** 2 s, 4 s, 8 s, 16 s, then every 30 s. */
private fun retryDelayMs(attempt: Long): Long = (2_000L shl attempt.coerceAtMost(4).toInt()).coerceAtMost(30_000L)

private fun HomeState.upcomingEvents() = when (this) {
    is HomeState.Live -> upcoming
    is HomeState.Upcoming -> listOf(next) + later
    HomeState.Empty -> emptyList()
}
