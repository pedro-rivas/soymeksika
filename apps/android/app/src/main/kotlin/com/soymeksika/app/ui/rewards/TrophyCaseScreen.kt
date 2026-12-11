package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.R
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.Champion
import com.soymeksika.app.ui.components.BadgeMedal
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

// ------------------------------------------------------------------ state

sealed interface TrophyCaseUiState {
    data object Loading : TrophyCaseUiState

    data object Error : TrophyCaseUiState

    data class Content(val badges: List<Badge>, val champions: List<Champion>) : TrophyCaseUiState
}

// ------------------------------------------------------------------ view model

class TrophyCaseViewModel(private val rewards: RewardsRepository) : ViewModel() {
    private val _state = MutableStateFlow<TrophyCaseUiState>(TrophyCaseUiState.Loading)
    val state: StateFlow<TrophyCaseUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() = load()

    /** Leaving the trophy case: the new badges have been seen, so "nueva" clears on the profile. */
    override fun onCleared() {
        rewards.markBadgesSeen()
    }

    private fun load() {
        job?.cancel()
        job = combine(rewards.badges(), flow { emit(rewards.hallOfFame()) }) { badges, champions ->
            TrophyCaseUiState.Content(badges, champions) as TrophyCaseUiState
        }
            .onStart { emit(TrophyCaseUiState.Loading) }
            .catch { emit(TrophyCaseUiState.Error) }
            .onEach { _state.value = it }
            .launchIn(viewModelScope)
    }
}

// ------------------------------------------------------------------ screen

/** 4d · Trophy case: your badges (earned and locked) and the hall of fame. */
@Composable
fun TrophyCaseScreen(
    state: TrophyCaseUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SurfaceIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                shape = RoundedCornerShape(12.dp),
                onClick = onBack,
            )
            Text(
                stringResource(R.string.trophies_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.text,
                modifier = Modifier.semantics { heading() },
            )
        }
        when (state) {
            TrophyCaseUiState.Loading -> LoadingBox(Modifier.weight(1f))
            TrophyCaseUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, Modifier.weight(1f))
            is TrophyCaseUiState.Content -> TrophyGrid(state.badges, state.champions, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TrophyGrid(badges: List<Badge>, champions: List<Champion>, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    // Resolved once here, not per lazy item.
    val resources = LocalResources.current
    val hallEmpty = stringResource(R.string.trophies_hall_empty)
    val footer = stringResource(R.string.trophies_footer)
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(badges, key = { "badge:${it.id}" }, contentType = { "badge" }) { badge ->
            BadgeCell(
                badge = badge,
                description = resources.getString(
                    if (badge.earned) R.string.trophies_badge_earned_cd else R.string.trophies_badge_locked_cd,
                    badge.name,
                    badge.detail,
                ),
            )
        }
        item(key = "hall-header", span = { GridItemSpan(maxLineSpan) }, contentType = "hall-header") {
            HallOfFameHeader(Modifier.padding(top = 8.dp))
        }
        if (champions.isEmpty()) {
            item(key = "hall-empty", span = { GridItemSpan(maxLineSpan) }, contentType = "hall-empty") {
                Text(hallEmpty, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
        }
        items(
            champions,
            key = { "champion:${it.eventName}:${it.monthLabel}" },
            span = { GridItemSpan(maxLineSpan) },
            contentType = { "champion" },
        ) { champion ->
            ChampionRow(champion, subtitle = resources.getString(R.string.trophies_hall_event, champion.eventName, champion.monthLabel))
        }
        item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun BadgeCell(badge: Badge, description: String, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .alpha(if (badge.earned) 1f else 0.55f)
            .background(colors.surface, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 14.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BadgeMedal(mark = badge.mark, kind = badge.kind, locked = !badge.earned)
        Text(
            badge.name,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = colors.text,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            badge.detail,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = colors.muted,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HallOfFameHeader(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.trophies_hall_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            modifier = Modifier
                .weight(1f)
                .alignByBaseline()
                .semantics { heading() },
        )
        Text(
            stringResource(R.string.trophies_hall_subtitle),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = colors.muted,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun ChampionRow(champion: Champion, subtitle: String, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(CrownIcon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(
                champion.nickname,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatCount(champion.score), style = MaterialTheme.typography.titleMedium, color = colors.text)
    }
}

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun TrophyCasePreview() {
    SoyPreview {
        TrophyCaseScreen(
            state = TrophyCaseUiState.Content(RewardPreviewData.badges, RewardPreviewData.champions),
            onBack = {},
            onRetry = {},
        )
    }
}
