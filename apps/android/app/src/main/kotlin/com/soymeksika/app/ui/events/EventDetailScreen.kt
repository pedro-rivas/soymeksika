package com.soymeksika.app.ui.events

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soymeksika.app.R
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyButtonStyle
import com.soymeksika.app.ui.components.SoyCard
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.theme.LocalSoyColors
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Event times are always shown in Mexico City time, whatever the phone's zone. */
private val CdmxZone: ZoneId = ZoneId.of("America/Mexico_City")
private val SpanishMexico: Locale = Locale.forLanguageTag("es-MX")
private val RangeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm", SpanishMexico).withZone(CdmxZone)
private val StartFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", SpanishMexico).withZone(CdmxZone)

/** "15 dic 2026, 10:00". Some ICU versions abbreviate months with a period ("dic."); the design has none. */
private fun DateTimeFormatter.formatCdmx(instant: Instant): String = format(instant).replace(".", "")

/** Event detail (2d). */
@Composable
fun EventDetailScreen(
    state: EventDetailUiState,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onOpenRules: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
    ) {
        BackHeader(onBack = onBack, title = stringResource(R.string.event_detail_title))
        when (state) {
            EventDetailUiState.Loading -> LoadingBox(Modifier.weight(1f))
            EventDetailUiState.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry = onRetry, modifier = Modifier.weight(1f))
            is EventDetailUiState.Ready -> {
                val event = state.event
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 18.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    EventTitle(event)
                    RewardsCard()
                    HowToPlay()
                }
                SoyTextButton(
                    stringResource(R.string.event_detail_rules),
                    onClick = onOpenRules,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                PlayNowButton(event = event, onPlay = onPlay, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun EventTitle(event: GameEvent, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val start = remember(event.startsAt) { RangeFormatter.formatCdmx(event.startsAt) }
    val end = remember(event.endsAt) { RangeFormatter.formatCdmx(event.endsAt) }
    val datesDescription = stringResource(R.string.event_detail_dates_cd, start, end)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            event.name,
            style = MaterialTheme.typography.headlineLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.event_detail_dates, start, end),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSoft,
            modifier = Modifier.semantics { contentDescription = datesDescription },
        )
    }
}

@Composable
private fun RewardsCard(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    SoyCard(modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.event_detail_rewards), color = colors.gold)
        RewardLine(R.string.event_detail_reward_first, R.string.event_detail_reward_first_value, colors.text)
        RewardLine(R.string.event_detail_reward_podium, R.string.event_detail_reward_podium_value, colors.text)
        RewardLine(R.string.event_detail_reward_top10, R.string.event_detail_reward_top10_value, colors.text)
        RewardLine(R.string.event_detail_reward_everyone, R.string.event_detail_reward_everyone_value, colors.textSoft)
        Text(
            stringResource(R.string.event_detail_rewards_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun RewardLine(@StringRes label: Int, @StringRes value: Int, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = color)
        Text(
            stringResource(value),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = color,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
    }
}

@Composable
private fun HowToPlay(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val steps = stringArrayResource(R.array.event_detail_steps)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.event_detail_how_to))
        steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(24.dp)
                        .background(colors.surfaceHigh, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelSmall, color = colors.text)
                }
                Text(step, style = MaterialTheme.typography.bodyMedium, color = colors.text, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PlayNowButton(event: GameEvent, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val label = when (event.status) {
        EventStatus.LIVE -> stringResource(R.string.event_detail_play)
        EventStatus.UPCOMING -> {
            val start = remember(event.startsAt) { StartFormatter.formatCdmx(event.startsAt) }
            stringResource(R.string.event_detail_starts_on, start)
        }
        EventStatus.REVIEW, EventStatus.FINAL -> stringResource(R.string.event_detail_ended)
    }
    SoyButton(
        text = label,
        onClick = onPlay,
        modifier = modifier,
        style = SoyButtonStyle.Gold,
        enabled = event.status == EventStatus.LIVE,
    )
}

// ------------------------------------------------------------------------------------ previews

private val previewEvent = GameEvent(
    id = "reto-navideno",
    name = "Reto Navideño",
    rewardsSummary = "Corona para el #1 · trofeos top 3 · insignia top 10",
    startsAt = Instant.parse("2026-12-15T16:00:00Z"),
    endsAt = Instant.parse("2026-12-23T04:00:00Z"),
    status = EventStatus.LIVE,
    players = 1284,
)

@Composable
private fun EventDetailPreview(state: EventDetailUiState) {
    SoyPreview {
        EventDetailScreen(state = state, onBack = {}, onPlay = {}, onOpenRules = {}, onRetry = {})
    }
}

@Preview(name = "2d · Live", widthDp = 390, heightDp = 844)
@Composable
private fun EventDetailLivePreview() = EventDetailPreview(EventDetailUiState.Ready(previewEvent))

@Preview(name = "2d · Upcoming", widthDp = 390, heightDp = 844)
@Composable
private fun EventDetailUpcomingPreview() = EventDetailPreview(
    EventDetailUiState.Ready(
        previewEvent.copy(
            name = "Copa de Reyes",
            startsAt = previewEvent.startsAt.plus(Duration.ofDays(21)),
            endsAt = previewEvent.endsAt.plus(Duration.ofDays(21)),
            status = EventStatus.UPCOMING,
        ),
    ),
)

@Preview(name = "Loading", widthDp = 390, heightDp = 844)
@Composable
private fun EventDetailLoadingPreview() = EventDetailPreview(EventDetailUiState.Loading)

@Preview(name = "Error", widthDp = 390, heightDp = 844)
@Composable
private fun EventDetailErrorPreview() = EventDetailPreview(EventDetailUiState.Error)
