package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.R
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.RewardTier
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyButtonStyle
import com.soymeksika.app.ui.components.SoyCard
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ state

sealed interface EventEndedUiState {
    data object Loading : EventEndedUiState

    data object Error : EventEndedUiState

    data class Content(val results: FinalResults) : EventEndedUiState
}

// ------------------------------------------------------------------ view model

class EventEndedViewModel(
    private val eventId: String,
    private val events: EventRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<EventEndedUiState>(EventEndedUiState.Loading)
    val state: StateFlow<EventEndedUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = EventEndedUiState.Loading
        viewModelScope.launch {
            _state.value = attempt { events.finalResults(eventId) }.fold(
                onSuccess = { EventEndedUiState.Content(it) },
                onFailure = { EventEndedUiState.Error },
            )
        }
    }
}

// ------------------------------------------------------------------ screen

/** 4b · Event ended: podium, your final result and the badge you earned. */
@Composable
fun EventEndedScreen(
    state: EventEndedUiState,
    onBack: () -> Unit,
    onOpenBadge: (badgeId: String) -> Unit,
    onOpenLeaderboard: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (state) {
        is EventEndedUiState.Content -> stringResource(R.string.ended_title, state.results.event.name)
        else -> stringResource(R.string.ended_title_loading)
    }
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
    ) {
        BackHeader(onBack = onBack, title = title)
        when (state) {
            EventEndedUiState.Loading -> LoadingBox(Modifier.weight(1f))
            EventEndedUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, Modifier.weight(1f))
            is EventEndedUiState.Content -> EventEndedContent(
                results = state.results,
                onOpenBadge = onOpenBadge,
                onOpenLeaderboard = onOpenLeaderboard,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EventEndedContent(
    results: FinalResults,
    onOpenBadge: (badgeId: String) -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ResultsNote(results)
            Podium(results.podium)
            MyFinalResult(results)
        }
        val badgeId = results.earnedBadgeId
        if (results.me != null && badgeId != null) {
            SoyButton(stringResource(R.string.ended_view_badge), onClick = { onOpenBadge(badgeId) }, style = SoyButtonStyle.Gold)
        }
        SoyTextButton(
            stringResource(R.string.ended_view_ranking),
            onClick = onOpenLeaderboard,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp),
        )
    }
}

@Composable
private fun ResultsNote(results: FinalResults) {
    val text = when (results.event.status) {
        EventStatus.REVIEW -> stringResource(R.string.ended_review_note, results.officialResultsDate)
        EventStatus.FINAL -> stringResource(R.string.ended_final_note)
        EventStatus.LIVE, EventStatus.UPCOMING -> return
    }
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.gold.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(ShieldCheckIcon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.gold)
    }
}

/** 2 - 1 - 3 podium with the crown over first place. */
@Composable
private fun Podium(podium: List<Standing>) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(250.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PodiumColumn(podium.getOrNull(1), 2, 110.dp, colors.surfaceHigh, colors.silver, 34.sp, Modifier.weight(1f))
        PodiumColumn(podium.getOrNull(0), 1, 150.dp, colors.rosa, Color.White, 40.sp, Modifier.weight(1f), crown = true)
        PodiumColumn(podium.getOrNull(2), 3, 80.dp, colors.surfaceHigh, colors.bronze, 30.sp, Modifier.weight(1f))
    }
}

@Composable
private fun PodiumColumn(
    standing: Standing?,
    place: Int,
    blockHeight: Dp,
    blockColor: Color,
    numberColor: Color,
    numberSize: TextUnit,
    modifier: Modifier = Modifier,
    crown: Boolean = false,
) {
    val colors = LocalSoyColors.current
    val description = standing?.let {
        pluralStringResource(R.plurals.ended_podium_cd, it.score, place, it.nickname, formatCount(it.score))
    }.orEmpty()
    Column(
        modifier.clearAndSetSemantics { if (standing != null) contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (crown) Icon(CrownIcon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(30.dp))
        if (standing != null) {
            Text(
                standing.nickname,
                style = MaterialTheme.typography.titleSmall,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(formatCount(standing.score), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.textSoft)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(blockHeight)
                .background(blockColor, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .padding(top = 10.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text("$place", style = MaterialTheme.typography.displaySmall.copy(fontSize = numberSize, lineHeight = numberSize), color = numberColor)
        }
    }
}

@Composable
private fun MyFinalResult(results: FinalResults) {
    val colors = LocalSoyColors.current
    SoyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        SectionLabel(stringResource(R.string.ended_my_result), color = colors.muted)
        val me = results.me
        if (me == null) {
            Text(stringResource(R.string.ended_not_played), style = MaterialTheme.typography.bodyLarge, color = colors.textSoft)
            return@SoyCard
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.ended_rank, me.rank),
                style = MaterialTheme.typography.displaySmall,
                color = colors.text,
                modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(
                    R.string.ended_points_rounds,
                    pluralStringResource(R.plurals.ended_points, me.score, formatCount(me.score)),
                    pluralStringResource(R.plurals.ended_rounds, results.myRounds, results.myRounds),
                ),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = colors.textSoft,
                modifier = Modifier.alignByBaseline(),
            )
        }
        // Rewards are handed out once results are official; during review they are only pending.
        val official = results.event.status == EventStatus.FINAL
        Text(
            if (official) {
                stringResource(
                    when (me.tier) {
                        RewardTier.CROWN -> R.string.ended_earned_crown
                        RewardTier.SILVER -> R.string.ended_earned_silver
                        RewardTier.BRONZE -> R.string.ended_earned_bronze
                        RewardTier.TOP10 -> R.string.ended_earned_top10
                        RewardTier.PARTICIPANT -> R.string.ended_earned_participant
                    },
                )
            } else {
                stringResource(
                    when (me.tier) {
                        RewardTier.CROWN -> R.string.ended_pending_crown
                        RewardTier.SILVER -> R.string.ended_pending_silver
                        RewardTier.BRONZE -> R.string.ended_pending_bronze
                        RewardTier.TOP10 -> R.string.ended_pending_top10
                        RewardTier.PARTICIPANT -> R.string.ended_pending_participant
                    },
                    results.officialResultsDate,
                )
            },
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
            color = if (official) colors.green else colors.gold,
        )
    }
}

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun EventEndedPreview() {
    SoyPreview {
        EventEndedScreen(
            state = EventEndedUiState.Content(RewardPreviewData.finalResults),
            onBack = {},
            onOpenBadge = {},
            onOpenLeaderboard = {},
            onRetry = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun EventEndedNotPlayedPreview() {
    SoyPreview {
        EventEndedScreen(
            state = EventEndedUiState.Content(
                RewardPreviewData.finalResults.copy(me = null, earnedBadgeId = null, event = RewardPreviewData.pastEvents[0]),
            ),
            onBack = {},
            onOpenBadge = {},
            onOpenLeaderboard = {},
            onRetry = {},
        )
    }
}
