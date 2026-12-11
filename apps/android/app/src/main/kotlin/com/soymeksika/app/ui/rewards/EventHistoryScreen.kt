package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.R
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.PlayedEvent
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ state

sealed interface EventHistoryUiState {
    data object Loading : EventHistoryUiState

    data object Error : EventHistoryUiState

    data class Content(val events: List<PlayedEvent>) : EventHistoryUiState
}

// ------------------------------------------------------------------ view model

class EventHistoryViewModel(private val events: EventRepository) : ViewModel() {
    private val _state = MutableStateFlow<EventHistoryUiState>(EventHistoryUiState.Loading)
    val state: StateFlow<EventHistoryUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = EventHistoryUiState.Loading
        viewModelScope.launch {
            _state.value = attempt { events.myEvents() }.fold(
                onSuccess = { EventHistoryUiState.Content(it) },
                onFailure = { EventHistoryUiState.Error },
            )
        }
    }
}

// ------------------------------------------------------------------ screen

/** Perfil → Historial de eventos: every event the player has points in, with where they finished. */
@Composable
fun EventHistoryScreen(
    state: EventHistoryUiState,
    onBack: () -> Unit,
    onOpen: (PlayedEvent) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp),
    ) {
        BackHeader(onBack = onBack, title = stringResource(R.string.history_title))
        when (state) {
            EventHistoryUiState.Loading -> LoadingBox(Modifier.weight(1f))
            EventHistoryUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, Modifier.weight(1f))
            is EventHistoryUiState.Content -> HistoryList(state.events, onOpen, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HistoryList(events: List<PlayedEvent>, onOpen: (PlayedEvent) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    if (events.isEmpty()) {
        Text(
            stringResource(R.string.history_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSoft,
            textAlign = TextAlign.Center,
            modifier = modifier.fillMaxWidth().padding(vertical = 32.dp),
        )
        return
    }
    val openLabel = stringResource(R.string.history_open)
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(events, key = { it.event.id }, contentType = { "played-event" }) { played ->
            HistoryRow(played, openLabel, onClick = { onOpen(played) })
        }
    }
}

@Composable
private fun HistoryRow(played: PlayedEvent, openLabel: String, onClick: () -> Unit) {
    val colors = LocalSoyColors.current
    val event = played.event
    val date = event.endsAt.formatEndDate()
    val (status, statusColor) = when (event.status) {
        EventStatus.LIVE -> stringResource(R.string.history_live, date) to colors.green
        EventStatus.REVIEW -> stringResource(R.string.history_review, date) to colors.gold
        else -> stringResource(R.string.history_final, date) to colors.muted
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.name, style = MaterialTheme.typography.titleMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = MaterialTheme.typography.bodySmall, color = statusColor)
            Text(
                pluralStringResource(R.plurals.history_result, played.total, played.rank, formatCount(event.players), formatCount(played.total)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSoft,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.muted)
    }
}

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun EventHistoryPreview() {
    SoyPreview {
        EventHistoryScreen(
            state = EventHistoryUiState.Content(
                listOf(
                    PlayedEvent(RewardPreviewData.pastEvents[0].copy(status = EventStatus.LIVE), rank = 64, total = 556, rounds = 4),
                    PlayedEvent(RewardPreviewData.pastEvents[0], rank = 3, total = 1074, rounds = 6),
                ),
            ),
            onBack = {},
            onOpen = {},
            onRetry = {},
        )
    }
}
