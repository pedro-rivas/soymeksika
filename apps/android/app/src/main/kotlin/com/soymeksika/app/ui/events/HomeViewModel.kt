package com.soymeksika.app.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Session
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val nickname: String? = null,
    val notificationsOn: Boolean = false,
    /** "Avísame cuando empiece" on the upcoming event. Local for now. */
    val remindMe: Boolean = false,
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
) : ViewModel() {

    private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val remindMe = MutableStateFlow(false)

    /**
     * Follows [EventRepository.home], which also reacts to the demo switch. The spinner is only
     * shown on first load and on retry: when collection restarts (coming back to the tab) the
     * last content stays on screen until fresh data arrives.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<HomeContent> = retries
        .map { true }
        .onStart { emit(false) }
        .flatMapLatest { isRetry ->
            events.home()
                .map<HomeState, HomeContent> { HomeContent.Ready(it) }
                .onStart { if (isRetry) emit(HomeContent.Loading) }
                .catch { emit(HomeContent.Error) }
        }

    val uiState: StateFlow<HomeUiState> = combine(content, auth.session, remindMe) { content, session, remind ->
        val player = (session as? Session.SignedIn)?.player
        HomeUiState(
            nickname = player?.nickname,
            notificationsOn = player?.notificationsOn == true,
            remindMe = remind,
            content = content,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun retry() {
        retries.tryEmit(Unit)
    }

    fun toggleRemindMe() {
        remindMe.update { !it }
    }

    fun enableNotifications() {
        viewModelScope.launch { auth.setNotifications(true) }
    }
}
