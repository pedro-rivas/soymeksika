package com.soymeksika.app.ui.events

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.MyEventStats
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.data.model.UpcomingEvent
import com.soymeksika.app.ui.components.ErrorBox
import com.soymeksika.app.ui.components.formatCount
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.RankRow
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.components.Wordmark
import com.soymeksika.app.ui.theme.LocalSoyColors
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ContentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp)

/** Home tab (2a–2c). The bottom bar is drawn by AppNavigation. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onPlay: (eventId: String) -> Unit,
    onPractice: () -> Unit,
    onOpenEvent: (eventId: String) -> Unit,
    onOpenLeaderboard: (eventId: String) -> Unit,
    onOpenEventResults: (eventId: String) -> Unit,
    onSetJoined: (event: GameEvent, join: Boolean) -> Unit,
    onEnableNotifications: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        HomeHeader(
            nickname = state.nickname,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
        )
        val contentModifier = Modifier
            .weight(1f)
            .fillMaxWidth()
        when (val content = state.content) {
            HomeContent.Loading -> LoadingBox(contentModifier)
            HomeContent.Error -> ErrorBox(stringResource(R.string.error_generic), onRetry = onRetry, modifier = contentModifier)
            is HomeContent.Ready -> when (val home = content.home) {
                is HomeState.Live -> LiveContent(
                    live = home,
                    onPlay = onPlay,
                    onOpenEvent = onOpenEvent,
                    onOpenLeaderboard = onOpenLeaderboard,
                    onSetJoined = onSetJoined,
                    modifier = contentModifier,
                )
                is HomeState.Upcoming -> UpcomingContent(
                    upcoming = home,
                    onSetJoined = onSetJoined,
                    onOpenEvent = onOpenEvent,
                    onPractice = onPractice,
                    onOpenEventResults = onOpenEventResults,
                    modifier = contentModifier,
                )
                HomeState.Empty -> EmptyContent(
                    notificationsOn = state.notificationsOn,
                    onPractice = onPractice,
                    onEnableNotifications = onEnableNotifications,
                    modifier = contentModifier,
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(nickname: String?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Wordmark()
        if (nickname != null) {
            Text(
                stringResource(R.string.home_nickname, nickname),
                style = MaterialTheme.typography.titleSmall,
                color = LocalSoyColors.current.textSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

// ------------------------------------------------------------------------------------ 2a live

@Composable
private fun LiveContent(
    live: HomeState.Live,
    onPlay: (eventId: String) -> Unit,
    onOpenEvent: (eventId: String) -> Unit,
    onOpenLeaderboard: (eventId: String) -> Unit,
    onSetJoined: (event: GameEvent, join: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val eventId = live.event.id
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(ContentPadding),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        LiveEventCard(event = live.event, stats = live.myStats, onClick = { onOpenEvent(eventId) })
        PlayButton(freeRoundsLeft = live.freeRoundsLeft, onClick = { onPlay(eventId) })
        TopOfEvent(top3 = live.top3, onSeeAll = { onOpenLeaderboard(eventId) })
        if (live.alsoLive.isNotEmpty()) {
            AlsoLiveList(events = live.alsoLive, onOpenEvent = onOpenEvent, onPlay = onPlay)
        }
        if (live.upcoming.isNotEmpty()) {
            UpcomingList(
                title = stringResource(R.string.home_upcoming_list_title),
                events = live.upcoming,
                onOpenEvent = onOpenEvent,
                onSetJoined = onSetJoined,
            )
        }
    }
}

@Composable
private fun LiveEventCard(event: GameEvent, stats: MyEventStats, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.rosa)
            .clickable(onClickLabel = stringResource(R.string.home_event_open), role = Role.Button, onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LivePill()
            EndsInText(endsAt = event.endsAt, modifier = Modifier.padding(start = 8.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                event.name,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                modifier = Modifier.semantics { heading() },
            )
            Text(event.rewardsSummary, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tileModifier = Modifier.weight(1f)
            CardStat(stringResource(R.string.home_stat_best), formatCount(stats.best), tileModifier)
            CardStat(stringResource(R.string.home_stat_rank), stringResource(R.string.home_stat_rank_value, stats.rank), tileModifier)
            if (stats.pointsToTop10 > 0) {
                CardStat(
                    stringResource(R.string.home_stat_to_top10),
                    stringResource(R.string.home_stat_to_top10_value, formatCount(stats.pointsToTop10)),
                    tileModifier,
                )
            } else {
                InTop10Stat(tileModifier)
            }
        }
    }
}

@Composable
private fun LivePill(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.22f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(colors.green, CircleShape),
        )
        Text(stringResource(R.string.home_live_badge), style = pillTextStyle(), color = Color.White)
    }
}

/** The only part of the live card that recomposes every second. */
@Composable
private fun EndsInText(endsAt: Instant, modifier: Modifier = Modifier) {
    val secondsLeft by rememberSecondsUntil(endsAt)
    val parts = TimeParts.of(secondsLeft)
    val text = when {
        secondsLeft == 0L -> stringResource(R.string.home_live_ended)
        parts.days > 0 -> stringResource(R.string.home_live_ends_in_days, parts.days, parts.hours, parts.minutes)
        else -> stringResource(R.string.home_live_ends_in_hours, parts.hours, parts.minutes, parts.seconds)
    }
    Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, modifier = modifier)
}

@Composable
private fun CardStat(label: String, value: String, modifier: Modifier = Modifier) {
    CardStatFrame(label, modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun InTop10Stat(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.home_stat_in_top10_cd)
    CardStatFrame(
        label = stringResource(R.string.home_stat_in_top10),
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = LocalSoyColors.current.gold, modifier = Modifier.size(22.dp))
            Text(
                stringResource(R.string.home_stat_in_top10_value),
                style = MaterialTheme.typography.headlineSmall,
                color = LocalSoyColors.current.gold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CardStatFrame(label: String, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Column(
        modifier
            .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.4.sp),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        value()
    }
}

@Composable
private fun PlayButton(freeRoundsLeft: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val label = if (freeRoundsLeft > 0) {
        stringResource(R.string.home_play)
    } else {
        stringResource(R.string.home_play_ad)
    }
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.gold, contentColor = colors.onGold),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TopOfEvent(top3: List<Standing>, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            SectionTitle(stringResource(R.string.home_top_title))
            SoyTextButton(stringResource(R.string.home_top_see_all), onClick = onSeeAll)
        }
        top3.forEach { standing -> RankRow(standing) }
    }
}

// ------------------------------------------------------------------------------------ 2b upcoming

@Composable
private fun UpcomingContent(
    upcoming: HomeState.Upcoming,
    onSetJoined: (event: GameEvent, join: Boolean) -> Unit,
    onOpenEvent: (eventId: String) -> Unit,
    onPractice: () -> Unit,
    onOpenEventResults: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(ContentPadding),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        val next = upcoming.next
        UpcomingEventCard(upcoming = next, onToggleJoined = { onSetJoined(next.event, !next.joined) })
        if (upcoming.later.isNotEmpty()) {
            UpcomingList(
                title = stringResource(R.string.home_upcoming_later_title),
                events = upcoming.later,
                onOpenEvent = onOpenEvent,
                onSetJoined = onSetJoined,
            )
        }
        PracticeCard(onPractice = onPractice)
        val lastEvent = upcoming.lastEvent
        if (lastEvent != null) {
            LastEvent(event = lastEvent, rank = upcoming.lastEventRank, onClick = { onOpenEventResults(lastEvent.id) })
        }
    }
}

@Composable
private fun UpcomingEventCard(upcoming: UpcomingEvent, onToggleJoined: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val event = upcoming.event
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surface, shape)
            .border(1.5.dp, colors.locked, shape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            stringResource(R.string.home_upcoming_badge),
            style = pillTextStyle(),
            color = colors.gold,
            modifier = Modifier
                .background(colors.surfaceHigh, CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                event.name,
                style = MaterialTheme.typography.headlineLarge,
                color = colors.text,
                modifier = Modifier.semantics { heading() },
            )
            Text(event.rewardsSummary, style = MaterialTheme.typography.bodyMedium, color = colors.textSoft)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.home_upcoming_starts_in), style = MaterialTheme.typography.labelMedium, color = colors.muted)
            StartsInCountdown(startsAt = event.startsAt)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RemindMeToggle(on = upcoming.joined, onToggle = onToggleJoined)
            if (upcoming.joinedCount > 0) {
                Text(
                    pluralStringResource(R.plurals.home_joined_count, upcoming.joinedCount, formatCount(upcoming.joinedCount)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** "También en vivo": other events live right now, each playable from its own button. */
@Composable
private fun AlsoLiveList(
    events: List<GameEvent>,
    onOpenEvent: (eventId: String) -> Unit,
    onPlay: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.home_also_live_title))
        for (event in events) {
            AlsoLiveRow(event = event, onClick = { onOpenEvent(event.id) }, onPlay = { onPlay(event.id) })
        }
    }
}

@Composable
private fun AlsoLiveRow(event: GameEvent, onClick: () -> Unit, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .clickable(onClickLabel = stringResource(R.string.home_event_open), role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = MaterialTheme.typography.titleSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.home_also_live_ends, StartDate.format(event.endsAt)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.green,
            )
            if (event.players > 0) {
                Text(
                    pluralStringResource(R.plurals.ranking_players, event.players, formatCount(event.players)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
        PlayChip(eventName = event.name, onClick = onPlay)
    }
}

/** Small solid "Jugar" button for a live event in a list. */
@Composable
private fun PlayChip(eventName: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val description = stringResource(R.string.home_also_live_play_cd, eventName)
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.gold)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.onGold, modifier = Modifier.size(16.dp))
        Text(stringResource(R.string.home_also_live_play), style = MaterialTheme.typography.labelLarge, color = colors.onGold, maxLines = 1)
    }
}

/** "Próximos eventos": one compact card per event, each with its own Unirme button. */
@Composable
private fun UpcomingList(
    title: String,
    events: List<UpcomingEvent>,
    onOpenEvent: (eventId: String) -> Unit,
    onSetJoined: (event: GameEvent, join: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        for (upcoming in events) {
            UpcomingRow(
                upcoming = upcoming,
                onClick = { onOpenEvent(upcoming.event.id) },
                onToggleJoined = { onSetJoined(upcoming.event, !upcoming.joined) },
            )
        }
    }
}

@Composable
private fun UpcomingRow(upcoming: UpcomingEvent, onClick: () -> Unit, onToggleJoined: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val event = upcoming.event
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .clickable(onClickLabel = stringResource(R.string.home_event_open), role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = MaterialTheme.typography.titleSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.home_upcoming_starts, StartDate.format(event.startsAt)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.gold,
            )
            if (upcoming.joinedCount > 0) {
                Text(
                    pluralStringResource(R.plurals.home_joined_count, upcoming.joinedCount, formatCount(upcoming.joinedCount)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
        JoinChip(joined = upcoming.joined, eventName = event.name, onToggle = onToggleJoined)
    }
}

/** Small "Unirme" button; solid with a check once joined (tap again to leave). */
@Composable
private fun JoinChip(joined: Boolean, eventName: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val shape = RoundedCornerShape(12.dp)
    val contentColor = if (joined) Color.White else colors.rosaLight
    val description = stringResource(if (joined) R.string.home_joined_cd else R.string.home_join_cd, eventName)
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (joined) colors.rosa else Color.Transparent)
            .border(1.5.dp, colors.rosa, shape)
            .toggleable(value = joined, role = Role.Switch, onValueChange = { onToggle() })
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            if (joined) Icons.Filled.Check else Icons.Filled.Notifications,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(if (joined) R.string.home_joined else R.string.home_join),
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** "6 de enero, 10:00" in the phone's time zone. */
private val StartDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", Locale.forLanguageTag("es-MX")).withZone(ZoneId.systemDefault())

/** DÍAS / HRS / MIN / SEG tiles; the only part of the upcoming card that recomposes every second. */
@Composable
private fun StartsInCountdown(startsAt: Instant, modifier: Modifier = Modifier) {
    val secondsLeft by rememberSecondsUntil(startsAt)
    val parts = TimeParts.of(secondsLeft)
    val description = stringResource(
        R.string.home_countdown_cd,
        pluralStringResource(R.plurals.home_countdown_cd_days, parts.days.toInt(), parts.days),
        pluralStringResource(R.plurals.home_countdown_cd_hours, parts.hours.toInt(), parts.hours),
        pluralStringResource(R.plurals.home_countdown_cd_minutes, parts.minutes.toInt(), parts.minutes),
    )
    Row(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val tileModifier = Modifier.weight(1f)
        CountdownTile(parts.days.twoDigits(), stringResource(R.string.home_countdown_days), tileModifier)
        CountdownTile(parts.hours.twoDigits(), stringResource(R.string.home_countdown_hours), tileModifier)
        CountdownTile(parts.minutes.twoDigits(), stringResource(R.string.home_countdown_minutes), tileModifier)
        CountdownTile(parts.seconds.twoDigits(), stringResource(R.string.home_countdown_seconds), tileModifier)
    }
}

@Composable
private fun CountdownTile(value: String, label: String, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .background(colors.ground, RoundedCornerShape(14.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.headlineLarge, color = colors.text, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.4.sp), color = colors.muted, maxLines = 1)
    }
}

/** Outlined bell button that turns solid once the reminder is on. */
@Composable
private fun RemindMeToggle(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val shape = RoundedCornerShape(16.dp)
    val contentColor = if (on) Color.White else colors.rosaLight
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(if (on) colors.rosa else Color.Transparent)
            .border(1.5.dp, colors.rosa, shape)
            .toggleable(value = on, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            if (on) Icons.Filled.Check else Icons.Filled.Notifications,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(if (on) R.string.home_remind_me_on else R.string.home_remind_me),
            style = MaterialTheme.typography.titleMedium,
            color = contentColor,
        )
    }
}

@Composable
private fun PracticeCard(onPractice: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier
            .fillMaxWidth()
            // Slightly darker than the event card, as in the design (#1A1524).
            .background(lerp(colors.ground, colors.surface, 0.4f), RoundedCornerShape(18.dp))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TargetMark()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.home_practice_title), style = MaterialTheme.typography.titleMedium, color = colors.text)
            Text(stringResource(R.string.home_practice_body), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        Button(
            onClick = onPractice,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceHigh, contentColor = colors.text),
        ) {
            Text(stringResource(R.string.home_practice_action), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

/** Gold target inside a dark circle (practice icon). */
@Composable
private fun TargetMark(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Box(
        modifier
            .size(48.dp)
            .background(colors.surfaceHigh, CircleShape)
            .drawWithCache {
                val stroke = Stroke(width = 2.dp.toPx())
                val outer = 9.dp.toPx()
                val inner = 4.dp.toPx()
                onDrawBehind {
                    drawCircle(colors.gold, radius = outer, style = stroke)
                    drawCircle(colors.gold, radius = inner, style = stroke)
                }
            },
    )
}

@Composable
private fun LastEvent(event: GameEvent, rank: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.home_last_event_title))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(event.name, style = MaterialTheme.typography.titleSmall, color = colors.text)
                Text(
                    if (rank != null) {
                        stringResource(R.string.home_last_event_result, rank)
                    } else {
                        stringResource(R.string.home_last_event_winners)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.text)
        }
    }
}

// ------------------------------------------------------------------------------------ 2c empty

@Composable
private fun EmptyContent(
    notificationsOn: Boolean,
    onPractice: () -> Unit,
    onEnableNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            // Centered when it fits, scrollable when it doesn't.
            .wrapContentHeight(Alignment.CenterVertically)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        EmptyCalendarArt()
        Text(
            stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SoyButton(stringResource(R.string.home_empty_practice), onClick = onPractice)
            OutlinedButton(
                onClick = onEnableNotifications,
                enabled = !notificationsOn,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, colors.locked),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.text,
                    disabledContentColor = colors.green,
                ),
            ) {
                if (notificationsOn) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(
                    stringResource(if (notificationsOn) R.string.home_empty_notifications_on else R.string.home_empty_notifications),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

/** Empty calendar inside a dashed ring, drawn from shapes (no image asset). */
@Composable
private fun EmptyCalendarArt(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Spacer(
        modifier
            .size(120.dp)
            .drawWithCache {
                // The design is drawn on a 120 x 120 grid.
                val unit = size.width / 120f
                val stroke = 3f * unit
                val ring = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * unit, 10f * unit)))
                val outline = Stroke(width = stroke)
                onDrawBehind {
                    drawCircle(colors.surfaceHigh, radius = 56f * unit, style = ring)
                    drawRoundRect(
                        colors.muted,
                        topLeft = Offset(32f * unit, 38f * unit),
                        size = Size(56f * unit, 50f * unit),
                        cornerRadius = CornerRadius(8f * unit),
                        style = outline,
                    )
                    drawLine(colors.muted, Offset(32f * unit, 52f * unit), Offset(88f * unit, 52f * unit), stroke, StrokeCap.Round)
                    drawLine(colors.muted, Offset(46f * unit, 30f * unit), Offset(46f * unit, 44f * unit), stroke, StrokeCap.Round)
                    drawLine(colors.muted, Offset(74f * unit, 30f * unit), Offset(74f * unit, 44f * unit), stroke, StrokeCap.Round)
                    drawCircle(colors.rosa, radius = 6f * unit, center = Offset(60f * unit, 70f * unit))
                }
            },
    )
}

// ------------------------------------------------------------------------------------ shared bits

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = LocalSoyColors.current.text,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
@ReadOnlyComposable
private fun pillTextStyle(): TextStyle = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp)

// ------------------------------------------------------------------------------------ previews

private val previewNow: Instant = Instant.now()

private val previewLive = HomeState.Live(
    event = GameEvent(
        id = "reto-navideno",
        name = "Reto Navideño",
        rewardsSummary = "Corona para el #1 · trofeos top 3 · insignia top 10",
        startsAt = previewNow.minus(Duration.ofDays(5)),
        endsAt = previewNow.plus(Duration.ofDays(2).plusHours(4).plusMinutes(13)),
        status = EventStatus.LIVE,
        players = 1284,
    ),
    myStats = MyEventStats(best = 87, rank = 42, roundsPlayed = 22, pointsToTop10 = 19, pointsToNextRank = 1),
    top3 = listOf(Standing(1, "dedos_de_oro", 142), Standing(2, "la_guera_mx", 138), Standing(3, "chilango_tap", 131)),
    freeRoundsLeft = 1,
    alsoLive = listOf(
        GameEvent("maraton-relampago", "Maratón Relámpago", "Insignia top 10", previewNow.minus(Duration.ofDays(1)), previewNow.plus(Duration.ofDays(6)), EventStatus.LIVE, 418),
    ),
)

private val previewUpcoming = HomeState.Upcoming(
    next = UpcomingEvent(GameEvent(
        id = "copa-de-reyes",
        name = "Copa de Reyes",
        rewardsSummary = "Trofeos para el top 3 · insignia top 10",
        startsAt = previewNow.plus(Duration.ofDays(3).plusHours(11).plusMinutes(42).plusSeconds(8)),
        endsAt = previewNow.plus(Duration.ofDays(10)),
        status = EventStatus.UPCOMING,
        players = 0,
    ), joinedCount = 312),
    later = listOf(
        UpcomingEvent(
            GameEvent("copa-del-amor", "Copa del Amor", "Trofeos para el top 3", previewNow.plus(Duration.ofDays(40)), previewNow.plus(Duration.ofDays(47)), EventStatus.UPCOMING, 0),
            joined = true,
            joinedCount = 48,
        ),
    ),
    lastEvent = previewLive.event.copy(status = EventStatus.FINAL),
    lastEventRank = 42,
)

@Composable
private fun HomePreview(state: HomeUiState) {
    SoyPreview {
        HomeScreen(
            state = state,
            onPlay = {},
            onPractice = {},
            onOpenEvent = {},
            onOpenLeaderboard = {},
            onOpenEventResults = {},
            onSetJoined = { _, _ -> },
            onEnableNotifications = {},
            onRetry = {},
        )
    }
}

@Preview(name = "2a · Live", widthDp = 390, heightDp = 768)
@Composable
private fun HomeLivePreview() = HomePreview(
    HomeUiState(nickname = "taquero_veloz", content = HomeContent.Ready(previewLive.copy(upcoming = listOf(previewUpcoming.next) + previewUpcoming.later))),
)

@Preview(name = "2a · Live, in top 10, no free rounds", widthDp = 390, heightDp = 768)
@Composable
private fun HomeLiveTop10Preview() = HomePreview(
    HomeUiState(
        nickname = "taquero_veloz",
        content = HomeContent.Ready(
            previewLive.copy(myStats = previewLive.myStats.copy(rank = 7, best = 118, pointsToTop10 = 0), freeRoundsLeft = 0),
        ),
    ),
)

@Preview(name = "2b · Upcoming", widthDp = 390, heightDp = 768)
@Composable
private fun HomeUpcomingPreview() = HomePreview(HomeUiState(nickname = "taquero_veloz", content = HomeContent.Ready(previewUpcoming)))

@Preview(name = "2b · Upcoming, reminder on", widthDp = 390, heightDp = 768)
@Composable
private fun HomeUpcomingReminderPreview() =
    HomePreview(
        HomeUiState(
            nickname = "taquero_veloz",
            content = HomeContent.Ready(previewUpcoming.copy(next = previewUpcoming.next.copy(joined = true))),
        ),
    )

@Preview(name = "2c · Empty", widthDp = 390, heightDp = 768)
@Composable
private fun HomeEmptyPreview() = HomePreview(HomeUiState(nickname = "taquero_veloz", content = HomeContent.Ready(HomeState.Empty)))

@Preview(name = "Loading", widthDp = 390, heightDp = 768)
@Composable
private fun HomeLoadingPreview() = HomePreview(HomeUiState())

@Preview(name = "Error", widthDp = 390, heightDp = 768)
@Composable
private fun HomeErrorPreview() = HomePreview(HomeUiState(nickname = "taquero_veloz", content = HomeContent.Error))
