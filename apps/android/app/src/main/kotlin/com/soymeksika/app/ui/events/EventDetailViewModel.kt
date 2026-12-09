package com.soymeksika.app.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.GameEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EventDetailUiState {
    data object Loading : EventDetailUiState

    data object Error : EventDetailUiState

    data class Ready(val event: GameEvent) : EventDetailUiState
}

class EventDetailViewModel(
    private val eventId: String,
    private val events: EventRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<EventDetailUiState>(EventDetailUiState.Loading)
    val uiState: StateFlow<EventDetailUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = EventDetailUiState.Loading
            _uiState.value = try {
                EventDetailUiState.Ready(events.event(eventId))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                EventDetailUiState.Error
            }
        }
    }
}
