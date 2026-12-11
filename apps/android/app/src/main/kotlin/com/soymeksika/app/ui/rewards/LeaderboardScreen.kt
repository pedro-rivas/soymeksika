package com.soymeksika.app.ui.rewards

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.R
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MyEventStats
import com.soymeksika.app.data.model.RewardTier
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.RankRow
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyButtonStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ state

enum class LeaderboardTab { CURRENT, PAST }

sealed interface CurrentTabState {
    data object Loading : CurrentTabState

    data object Error : CurrentTabState

    /** No event is live right now (the tab switches to it by itself when one starts). */
    data object NoLiveEvent : CurrentTabState

    data class Content(val board: Leaderboard) : CurrentTabState
}

sealed interface PastTabState {
    data object Loading : PastTabState

    data object Error : PastTabState

    data class Content(val events: List<GameEvent>) : PastTabState
}

data class LeaderboardUiState(
    val tab: LeaderboardTab = LeaderboardTab.CURRENT,
    val current: CurrentTabState = CurrentTabState.Loading,
    val past: PastTabState = PastTabState.Loading,
    val isRefreshing: Boolean = false,
)

// ------------------------------------------------------------------ view model

class LeaderboardViewModel(
    private val eventId: String?,
    private val events: EventRepository,
    showPast: Boolean = false,
) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardUiState())
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()

    private var boardJob: Job? = null
    private var pastJob: Job? = null

    init {
        loadBoard()
        if (showPast) selectTab(LeaderboardTab.PAST)
    }

    fun selectTab(tab: LeaderboardTab) {
        _state.update { it.copy(tab = tab, isRefreshing = false) }
        if (tab == LeaderboardTab.PAST && _state.value.past !is PastTabState.Content && pastJob?.isActive != true) loadPast()
    }

    fun refresh() {
        _state.update { it.copy(isRefreshing = true) }
        when (_state.value.tab) {
            LeaderboardTab.CURRENT -> loadBoard()
            LeaderboardTab.PAST -> loadPast()
        }
    }

    fun retryCurrent() {
        _state.update { it.copy(current = CurrentTabState.Loading) }
        loadBoard()
    }

    fun retryPast() {
        _state.update { it.copy(past = PastTabState.Loading) }
        loadPast()
    }

    /**
     * The given event's board; without one, the live event's board, following the home state so
     * the tab switches by itself when an event starts or ends.
     */
    private fun boardOrNoLive(): Flow<Leaderboard?> {
        eventId?.let { id -> return events.leaderboard(id) }
        return events.home()
            .map { (it as? HomeState.Live)?.event?.id }
            .distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(null) else events.leaderboard(id) }
    }

    private fun loadBoard() {
        boardJob?.cancel()
        boardJob = viewModelScope.launch {
            boardOrNoLive()
                .catch {
                    _state.update { s ->
                        s.copy(
                            current = if (s.current is CurrentTabState.Content) s.current else CurrentTabState.Error,
                            isRefreshing = false,
                        )
                    }
                }
                .collect { board ->
                    val current = if (board == null) CurrentTabState.NoLiveEvent else CurrentTabState.Content(board)
                    _state.update { it.copy(current = current, isRefreshing = false) }
                }
        }
    }

    private fun loadPast() {
        pastJob?.cancel()
        pastJob = viewModelScope.launch {
            val result = attempt { events.pastEvents() }
            _state.update { s ->
                s.copy(
                    past = result.fold(
                        onSuccess = { PastTabState.Content(it) },
                        onFailure = { if (s.past is PastTabState.Content) s.past else PastTabState.Error },
                    ),
                    isRefreshing = false,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ screen

/** 4a · Ranking: live standings with your pinned row, plus past events. */
@Composable
fun LeaderboardScreen(
    state: LeaderboardUiState,
    onSelectTab: (LeaderboardTab) -> Unit,
    onRefresh: () -> Unit,
    onRetryCurrent: () -> Unit,
    onRetryPast: () -> Unit,
    onOpenEventResults: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPlayer: (eventId: String, playerId: String) -> Unit = { _, _ -> },
) {
    val event = (state.current as? CurrentTabState.Content)?.board?.event
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ranking_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
                color = LocalSoyColors.current.text,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (event != null) PlayersPill(event)
        }
        Spacer(Modifier.size(14.dp))
        SegmentedTabs(
            selected = state.tab,
            currentLabel = event?.name ?: stringResource(R.string.ranking_tab_current_fallback),
            onSelect = onSelectTab,
        )
        Spacer(Modifier.size(14.dp))
        when (state.tab) {
            LeaderboardTab.CURRENT -> when (val current = state.current) {
                CurrentTabState.Loading -> LoadingBox(Modifier.weight(1f))
                CurrentTabState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetryCurrent, Modifier.weight(1f))
                CurrentTabState.NoLiveEvent -> NoLiveEvent(onSeePast = { onSelectTab(LeaderboardTab.PAST) }, Modifier.weight(1f))
                is CurrentTabState.Content -> CurrentStandings(
                    board = current.board,
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefresh,
                    onOpenPlayer = { playerId -> onOpenPlayer(current.board.event.id, playerId) },
                    modifier = Modifier.weight(1f),
                )
            }
            LeaderboardTab.PAST -> PastEvents(
                state = state.past,
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                onRetry = onRetryPast,
                onOpen = onOpenEventResults,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PlayersPill(event: GameEvent) {
    val colors = LocalSoyColors.current
    val live = event.status == EventStatus.LIVE
    val count = formatCount(event.players)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (live) Box(Modifier.size(8.dp).background(colors.green, CircleShape))
        Text(
            if (live) {
                pluralStringResource(R.plurals.ranking_live_players, event.players, count)
            } else {
                pluralStringResource(R.plurals.ranking_players, event.players, count)
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (live) colors.green else colors.muted,
        )
    }
}

@Composable
private fun SegmentedTabs(selected: LeaderboardTab, currentLabel: String, onSelect: (LeaderboardTab) -> Unit) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SegmentTab(currentLabel, selected == LeaderboardTab.CURRENT, { onSelect(LeaderboardTab.CURRENT) }, Modifier.weight(1f))
        SegmentTab(stringResource(R.string.ranking_tab_past), selected == LeaderboardTab.PAST, { onSelect(LeaderboardTab.PAST) }, Modifier.weight(1f))
    }
}

@Composable
private fun SegmentTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.rosa else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (selected) Color.White else colors.textSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrentStandings(
    board: Leaderboard,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenPlayer: (playerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    // Resolved once here, not per lazy item.
    val crownTag = stringResource(R.string.ranking_tag_crown)
    val trophyTag = stringResource(R.string.ranking_tag_trophy)
    val top10Tag = stringResource(R.string.ranking_tag_top10)
    val emptyText = stringResource(R.string.ranking_empty)
    val openPlayerLabel = stringResource(R.string.ranking_open_player)
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.ranking_col_player), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp), color = colors.muted)
            Text(stringResource(R.string.ranking_col_best), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp), color = colors.muted)
        }
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val listState = rememberLazyListState()
            // The ranking updates live. Rows are keyed, so Compose would keep the old first row in
            // place when someone climbs above it and the new #1 would sit hidden above the screen:
            // stay pinned to the top if the player was already looking at the top.
            val leader = board.top.firstOrNull()?.playerId
            LaunchedEffect(leader) {
                if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (board.top.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        Text(
                            emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSoft,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        )
                    }
                }
                items(board.top, key = { it.playerId }, contentType = { "standing" }) { standing ->
                    RankRow(
                        standing = standing,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClickLabel = openPlayerLabel) { onOpenPlayer(standing.playerId) },
                        tag = when (standing.tier) {
                            RewardTier.CROWN -> crownTag
                            RewardTier.SILVER, RewardTier.BRONZE -> trophyTag
                            RewardTier.TOP10 -> top10Tag
                            RewardTier.PARTICIPANT -> null
                        },
                    )
                }
            }
        }
        val me = board.me
        val stats = board.myStats
        if (me != null && stats != null) {
            MyRankBar(
                me,
                stats,
                board.event,
                Modifier
                    .padding(top = 8.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = openPlayerLabel) { onOpenPlayer(me.playerId) },
            )
        }
    }
}

/** The "Tú" row pinned above the bottom bar; stays visible while the list scrolls. */
@Composable
private fun MyRankBar(me: Standing, stats: MyEventStats, event: GameEvent, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val shape = RoundedCornerShape(16.dp)
    val players = formatCount(event.players)
    val progress = when {
        // Once the event is over there is nothing left to chase: say where the player finished.
        event.status == EventStatus.FINAL -> pluralStringResource(R.plurals.ranking_me_final, event.players, players)
        event.status == EventStatus.REVIEW -> pluralStringResource(R.plurals.ranking_me_review, event.players, players)
        me.rank == 1 -> stringResource(R.string.ranking_me_first)
        me.rank <= 10 -> {
            val pts = stats.pointsToNextRank ?: 0
            pluralStringResource(R.plurals.ranking_me_top10, pts, formatCount(pts), me.rank - 1)
        }
        else -> pluralStringResource(R.plurals.ranking_me_outside, stats.pointsToTop10, formatCount(stats.pointsToTop10))
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(colors.surfaceHigh, shape)
            .border(2.dp, colors.rosa, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.ranking_me_rank, me.rank),
            style = MaterialTheme.typography.titleMedium,
            color = colors.rosaLight,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 34.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.ranking_me_name, me.nickname),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(progress, style = MaterialTheme.typography.bodySmall, color = colors.textSoft, maxLines = 2)
        }
        Text(formatCount(me.score), style = MaterialTheme.typography.labelLarge, color = colors.text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastEvents(
    state: PastTabState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        PastTabState.Loading -> LoadingBox(modifier)
        PastTabState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, modifier)
        is PastTabState.Content -> {
            val colors = LocalSoyColors.current
            // Resolved once here, not per lazy item.
            val resources = LocalResources.current
            val openLabel = stringResource(R.string.ranking_past_open)
            val emptyText = stringResource(R.string.ranking_past_empty)
            PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxWidth()) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (state.events.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Text(
                                emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSoft,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            )
                        }
                    }
                    items(state.events, key = { it.id }, contentType = { "past-event" }) { event ->
                        PastEventRow(
                            event = event,
                            subtitle = pastEventSubtitle(resources, event),
                            openLabel = openLabel,
                            onClick = { onOpen(event.id) },
                        )
                    }
                }
            }
        }
    }
}

private fun pastEventSubtitle(resources: Resources, event: GameEvent): String =
    resources.getString(R.string.ranking_past_ended, event.endsAt.formatEndDate()) + " · " +
        resources.getQuantityString(R.plurals.ranking_players, event.players, formatCount(event.players))

@Composable
private fun PastEventRow(event: GameEvent, subtitle: String, openLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.name, style = MaterialTheme.typography.titleMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.muted)
    }
}

// ------------------------------------------------------------------ previews

/** The current tab when nothing is live: say so and point to past results. */
@Composable
private fun NoLiveEvent(onSeePast: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.ranking_no_live),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalSoyColors.current.textSoft,
            textAlign = TextAlign.Center,
        )
        SoyButton(stringResource(R.string.ranking_see_past), onClick = onSeePast, style = SoyButtonStyle.Secondary)
    }
}

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun LeaderboardInTop10Preview() {
    SoyPreview {
        LeaderboardScreen(
            state = LeaderboardUiState(current = CurrentTabState.Content(RewardPreviewData.leaderboard)),
            onSelectTab = {},
            onRefresh = {},
            onRetryCurrent = {},
            onRetryPast = {},
            onOpenEventResults = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun LeaderboardOutsideTop10Preview() {
    SoyPreview {
        LeaderboardScreen(
            state = LeaderboardUiState(current = CurrentTabState.Content(RewardPreviewData.leaderboardOutside)),
            onSelectTab = {},
            onRefresh = {},
            onRetryCurrent = {},
            onRetryPast = {},
            onOpenEventResults = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun LeaderboardPastPreview() {
    SoyPreview {
        LeaderboardScreen(
            state = LeaderboardUiState(
                tab = LeaderboardTab.PAST,
                current = CurrentTabState.Content(RewardPreviewData.leaderboard),
                past = PastTabState.Content(RewardPreviewData.pastEvents),
            ),
            onSelectTab = {},
            onRefresh = {},
            onRetryCurrent = {},
            onRetryPast = {},
            onOpenEventResults = {},
        )
    }
}
