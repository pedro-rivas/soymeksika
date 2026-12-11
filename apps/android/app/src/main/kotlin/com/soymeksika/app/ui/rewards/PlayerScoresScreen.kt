package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.PlayerRound
import com.soymeksika.app.data.model.PlayerScores
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.StatTile
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ------------------------------------------------------------------ state

sealed interface PlayerScoresUiState {
    data object Loading : PlayerScoresUiState

    data object Error : PlayerScoresUiState

    data class Content(val scores: PlayerScores) : PlayerScoresUiState
}

class PlayerScoresViewModel(
    private val eventId: String,
    private val playerId: String,
    private val events: EventRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<PlayerScoresUiState>(PlayerScoresUiState.Loading)
    val state: StateFlow<PlayerScoresUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = PlayerScoresUiState.Loading
        viewModelScope.launch {
            _state.value = attempt { events.playerScores(eventId, playerId) }
                .fold(onSuccess = { PlayerScoresUiState.Content(it) }, onFailure = { PlayerScoresUiState.Error })
        }
    }
}

// ------------------------------------------------------------------ route + screen

/** A player's scores in an event: total, best and every accepted round with its time. */
@Composable
fun PlayerScoresRoute(eventId: String, playerId: String, onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { PlayerScoresViewModel(eventId, playerId, container.events) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    PlayerScoresScreen(state = state, onBack = onBack, onRetry = viewModel::retry)
}

@Composable
fun PlayerScoresScreen(state: PlayerScoresUiState, onBack: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        BackHeader(onBack = onBack, title = (state as? PlayerScoresUiState.Content)?.scores?.eventName)
        when (state) {
            PlayerScoresUiState.Loading -> LoadingBox(Modifier.weight(1f))
            PlayerScoresUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, Modifier.weight(1f))
            is PlayerScoresUiState.Content -> PlayerScoresContent(state.scores, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PlayerScoresContent(scores: PlayerScores, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val bestRoundId = remember(scores) { scores.rounds.maxByOrNull { it.score }?.roundId }
    val today = remember { LocalDate.now(MexicoCity) }
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header", contentType = "header") { PlayerHeader(scores) }
        item(key = "stats", contentType = "stats") {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.player_stat_total), formatCount(scores.total), Modifier.weight(1f), valueColor = colors.gold)
                StatTile(stringResource(R.string.player_stat_best), formatCount(scores.best), Modifier.weight(1f))
                StatTile(stringResource(R.string.player_stat_rounds), formatCount(scores.rounds.size), Modifier.weight(1f))
            }
        }
        item(key = "label", contentType = "label") {
            Column(Modifier.padding(top = 10.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionLabel(stringResource(R.string.player_rounds_title))
                Text(stringResource(R.string.player_rounds_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
        if (scores.rounds.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                Text(
                    stringResource(R.string.player_rounds_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSoft,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        items(scores.rounds, key = { it.roundId }, contentType = { "round" }) { round ->
            RoundRow(round, isBest = round.roundId == bestRoundId, today = today)
        }
    }
}

@Composable
private fun PlayerHeader(scores: PlayerScores) {
    val colors = LocalSoyColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(60.dp)
                .background(if (scores.isMe) colors.rosa else colors.surfaceHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(scores.nickname.take(2).uppercase(), style = MaterialTheme.typography.titleLarge, color = colors.text)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (scores.isMe) stringResource(R.string.player_me, scores.nickname) else scores.nickname,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.player_rank, scores.rank, formatCount(scores.players)),
                style = MaterialTheme.typography.titleSmall,
                color = colors.gold,
            )
        }
    }
}

@Composable
private fun RoundRow(round: PlayerRound, isBest: Boolean, today: LocalDate) {
    val colors = LocalSoyColors.current
    val time = round.finishedAt.atZone(MexicoCity)
    val day = when (time.toLocalDate()) {
        today -> stringResource(R.string.player_round_today)
        today.minusDays(1) -> stringResource(R.string.player_round_yesterday)
        else -> DayFormatter.format(time)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                pluralStringResource(R.plurals.player_round_points, round.score, round.score),
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
            )
            Text(stringResource(R.string.player_round_time, day, TimeFormatter.format(time)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        if (isBest) {
            Text(
                stringResource(R.string.player_round_best),
                style = MaterialTheme.typography.labelMedium,
                color = colors.gold,
                modifier = Modifier
                    .background(colors.gold.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** Event times are shown in Mexico City time, like the event schedule. */
private val MexicoCity: ZoneId = ZoneId.of("America/Mexico_City")
private val EsMxLocale: Locale = Locale.forLanguageTag("es-MX")
private val DayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", EsMxLocale)
private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", EsMxLocale)

// ------------------------------------------------------------------ previews

private fun previewScores(isMe: Boolean) = PlayerScores(
    eventId = "reto-navideno",
    eventName = "Reto Navideño",
    playerId = "dedos_de_oro",
    nickname = if (isMe) "taquero_veloz" else "dedos_de_oro",
    rank = if (isMe) 42 else 1,
    players = 1284,
    total = 610,
    best = 142,
    isMe = isMe,
    rounds = listOf(
        PlayerRound("r5", 131, Instant.now().minusSeconds(3_600)),
        PlayerRound("r4", 142, Instant.now().minusSeconds(26 * 3_600)),
        PlayerRound("r3", 118, Instant.now().minusSeconds(50 * 3_600)),
        PlayerRound("r2", 121, Instant.now().minusSeconds(75 * 3_600)),
        PlayerRound("r1", 98, Instant.now().minusSeconds(99 * 3_600)),
    ),
)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PlayerScoresPreview() {
    SoyPreview { PlayerScoresScreen(PlayerScoresUiState.Content(previewScores(isMe = false)), onBack = {}, onRetry = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PlayerScoresMePreview() {
    SoyPreview { PlayerScoresScreen(PlayerScoresUiState.Content(previewScores(isMe = true)), onBack = {}, onRetry = {}) }
}

@Preview(widthDp = 390, heightDp = 400)
@Composable
private fun PlayerScoresLoadingPreview() {
    SoyPreview { PlayerScoresScreen(PlayerScoresUiState.Loading, onBack = {}, onRetry = {}) }
}
