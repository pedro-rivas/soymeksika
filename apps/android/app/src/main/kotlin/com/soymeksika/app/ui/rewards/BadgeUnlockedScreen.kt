package com.soymeksika.app.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.soymeksika.app.R
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.BadgeKind
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.components.badgeColor
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ state

/** Where the player finished in the event the badge belongs to. */
data class BadgeEventResult(val eventName: String, val rank: Int, val score: Int, val players: Int)

sealed interface BadgeUnlockedUiState {
    data object Loading : BadgeUnlockedUiState

    data object Error : BadgeUnlockedUiState

    data class Content(val badge: Badge, val result: BadgeEventResult?) : BadgeUnlockedUiState
}

// ------------------------------------------------------------------ view model

class BadgeUnlockedViewModel(
    private val badgeId: String,
    private val events: EventRepository,
    private val rewards: RewardsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<BadgeUnlockedUiState>(BadgeUnlockedUiState.Loading)
    val state: StateFlow<BadgeUnlockedUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = BadgeUnlockedUiState.Loading
        viewModelScope.launch {
            // Badge has no event id yet, so the rank comes from the live event's results when the names match.
            val results = async { attempt { events.finalResults(LIVE_EVENT_FALLBACK_ID) }.getOrNull() }
            val badge = attempt { rewards.badge(badgeId) }.getOrElse {
                results.cancel()
                _state.value = BadgeUnlockedUiState.Error
                return@launch
            }
            val result = if (badge.kind in EventBadgeKinds) {
                results.await()
                    ?.takeIf { it.event.name == badge.detail }
                    ?.let { r -> r.me?.let { me -> BadgeEventResult(r.event.name, me.rank, me.score, r.event.players) } }
            } else {
                results.cancel()
                null
            }
            _state.value = BadgeUnlockedUiState.Content(badge, result)
        }
    }

    private companion object {
        val EventBadgeKinds = setOf(BadgeKind.CROWN, BadgeKind.SILVER, BadgeKind.BRONZE, BadgeKind.TOP10)
    }
}

// ------------------------------------------------------------------ screen

/** 4c · Badge unlocked: the medal, what it is for, share and go to the trophy case. */
@Composable
fun BadgeUnlockedScreen(
    state: BadgeUnlockedUiState,
    onClose: () -> Unit,
    onShare: (text: String) -> Unit,
    onOpenTrophies: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .confetti(gold = colors.gold, green = colors.green, rosa = colors.rosa, white = colors.text)
            .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SurfaceIconButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.cd_close),
            shape = CircleShape,
            onClick = onClose,
            modifier = Modifier.align(Alignment.End),
        )
        when (state) {
            BadgeUnlockedUiState.Loading -> LoadingBox(Modifier.weight(1f))
            BadgeUnlockedUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry, Modifier.weight(1f))
            is BadgeUnlockedUiState.Content -> BadgeContent(
                badge = state.badge,
                result = state.result,
                onShare = onShare,
                onOpenTrophies = onOpenTrophies,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BadgeContent(
    badge: Badge,
    result: BadgeEventResult?,
    onShare: (text: String) -> Unit,
    onOpenTrophies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    val eventName = result?.eventName ?: badge.detail
    val headline = when (badge.kind) {
        BadgeKind.CROWN -> stringResource(R.string.badge_headline_crown, eventName)
        BadgeKind.SILVER -> stringResource(R.string.badge_headline_silver, eventName)
        BadgeKind.BRONZE -> stringResource(R.string.badge_headline_bronze, eventName)
        BadgeKind.TOP10 -> stringResource(R.string.badge_headline_top10, eventName)
        BadgeKind.PARTICIPANT -> stringResource(R.string.badge_headline_participant)
        BadgeKind.MILESTONE -> stringResource(R.string.badge_headline_milestone, badge.name)
    }
    val shareText = when (badge.kind) {
        BadgeKind.CROWN -> stringResource(R.string.badge_share_text_crown, eventName)
        BadgeKind.SILVER -> stringResource(R.string.badge_share_text_silver, eventName)
        BadgeKind.BRONZE -> stringResource(R.string.badge_share_text_bronze, eventName)
        BadgeKind.TOP10 -> stringResource(R.string.badge_share_text_top10, eventName)
        BadgeKind.PARTICIPANT -> stringResource(R.string.badge_share_text_participant)
        BadgeKind.MILESTONE -> stringResource(R.string.badge_share_text_milestone, badge.name)
    }
    val medalUpper = stringResource(
        when (badge.kind) {
            BadgeKind.CROWN, BadgeKind.SILVER, BadgeKind.BRONZE -> R.string.badge_medal_place
            BadgeKind.TOP10 -> R.string.badge_medal_top
            BadgeKind.PARTICIPANT -> R.string.badge_medal_events
            BadgeKind.MILESTONE -> R.string.badge_medal_points
        },
    )
    val explanation = if (result != null) {
        pluralStringResource(R.plurals.badge_explanation_result, result.score, result.rank, result.score)
    } else {
        stringResource(R.string.badge_explanation_generic)
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                stringResource(R.string.badge_unlocked_label).uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp, letterSpacing = 1.7.sp),
                color = colors.gold,
            )
            MedalArt(
                upper = medalUpper,
                lower = badge.mark,
                color = colors.badgeColor(badge.kind),
                contentDescription = stringResource(R.string.badge_medal_cd, badge.name, badge.detail),
            )
            Text(
                headline,
                style = MaterialTheme.typography.displaySmall,
                color = colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                explanation,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = colors.textSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (result != null) {
                    Pill(stringResource(R.string.badge_pill_rank, result.rank, formatCount(result.players)))
                    Pill(stringResource(R.string.badge_pill_record, result.score))
                } else {
                    Pill(badge.detail)
                }
            }
        }
        SoyButton(
            stringResource(R.string.badge_share),
            onClick = { onShare(shareText) },
            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
        )
        SoyTextButton(stringResource(R.string.badge_view_trophies), onClick = onOpenTrophies, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Pill(text: String) {
    val colors = LocalSoyColors.current
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = colors.textSoft,
        modifier = Modifier
            .background(colors.surface, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun BadgeUnlockedTop10Preview() {
    SoyPreview {
        BadgeUnlockedScreen(
            state = BadgeUnlockedUiState.Content(
                badge = RewardPreviewData.badges[0],
                result = BadgeEventResult("Reto Navideño", rank = 7, score = 118, players = 1284),
            ),
            onClose = {},
            onShare = {},
            onOpenTrophies = {},
            onRetry = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 800)
@Composable
private fun BadgeUnlockedParticipantPreview() {
    SoyPreview {
        BadgeUnlockedScreen(
            state = BadgeUnlockedUiState.Content(badge = RewardPreviewData.badges[2], result = null),
            onClose = {},
            onShare = {},
            onOpenTrophies = {},
            onRetry = {},
        )
    }
}
