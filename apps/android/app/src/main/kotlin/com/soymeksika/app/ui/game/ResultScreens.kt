package com.soymeksika.app.ui.game

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyButtonStyle
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.theme.Display
import com.soymeksika.app.ui.theme.LocalSoyColors

private val TimeUpRed = Color(0xFFFF8A8A)
private val ListText = Color(0xFFE4DCEE)
private val WarningText = Color(0xFFFFD872)

private val BigScore = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 120.sp, lineHeight = 120.sp)
private val TileNumber = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp)

// ------------------------------------------------------------------ 3d: time up

/** 3d, ranked round accepted by the server. */
@Composable
internal fun TimeUpScreen(
    outcome: RoundOutcome.Accepted,
    stats: RoundStats,
    onWatchAd: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onShare: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Box(modifier) {
        ResultLayout(
            content = {
                TimeUpScore(outcome.score)
                StatsRow(stats)
                if (outcome.isNewRecord) RecordChip(outcome.previousBest)
                // Every round adds to the event total, which is what the ranking uses.
                Text(
                    stringResource(
                        R.string.timeup_total,
                        outcome.score,
                        java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("es-MX")).format(outcome.total),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.gold,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatBox(stringResource(R.string.timeup_rank_label), Modifier.weight(1f)) {
                        Text(stringResource(R.string.timeup_rank, outcome.rank), style = TileNumber, color = colors.text, modifier = Modifier.alignByBaseline())
                        RankChange(outcome.rankChange, Modifier.alignByBaseline())
                    }
                    val toNext = outcome.pointsToNextRank
                    if (toNext != null && outcome.rank > 1) {
                        StatBox(stringResource(R.string.timeup_next_rank_label, outcome.rank - 1), Modifier.weight(1f)) {
                            Text(stringResource(R.string.timeup_next_rank_points, toNext), style = TileNumber, color = colors.text)
                        }
                    }
                }
                if (outcome.verifying) {
                    NoteRow(GameIcons.Clock, stringResource(R.string.timeup_verifying))
                }
            },
            actions = {
                SoyButton(
                    stringResource(R.string.timeup_watch_ad),
                    onClick = onWatchAd,
                    style = SoyButtonStyle.Primary,
                    leadingIcon = { Icon(GameIcons.Video, contentDescription = null, modifier = Modifier.size(20.dp)) },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedAction(stringResource(R.string.timeup_ranking), onOpenLeaderboard, Modifier.weight(1f))
                    OutlinedAction(stringResource(R.string.timeup_share), onShare, Modifier.weight(1f))
                }
                SoyTextButton(stringResource(R.string.timeup_home), onClick = onExit)
            },
        )
        ConfettiBurst(confettiPieces(outcome.score, outcome.isNewRecord), startDelayMs = CONFETTI_DELAY_MS)
    }
}

/** Time up in practice mode: no ranking, play again for free. */
@Composable
internal fun PracticeTimeUpScreen(score: Int, stats: RoundStats, onPlayAgain: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Box(modifier) {
        ResultLayout(
            content = {
                Text(
                    stringResource(R.string.game_header_practice),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(colors.surface, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                TimeUpScore(score)
                StatsRow(stats)
            },
            actions = {
                SoyButton(stringResource(R.string.timeup_practice_again), onClick = onPlayAgain)
                SoyTextButton(stringResource(R.string.timeup_home), onClick = onExit)
            },
        )
        ConfettiBurst(confettiPieces(score, newRecord = false), startDelayMs = CONFETTI_DELAY_MS)
    }
}

/** The score counts up over about a second; the confetti lands as it finishes. */
@Composable
private fun TimeUpScore(score: Int) {
    val colors = LocalSoyColors.current
    val shown = remember(score) { Animatable(0f) }
    LaunchedEffect(score) {
        shown.animateTo(score.toFloat(), tween(COUNT_UP_MS, easing = FastOutSlowInEasing))
    }
    Column(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.timeup_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp),
            color = TimeUpRed,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "${shown.value.toInt()}",
            style = BigScore,
            color = colors.text,
            modifier = Modifier.semantics { contentDescription = "$score" },
        )
        Text(pluralStringResource(R.plurals.timeup_points_unit, score), style = MaterialTheme.typography.bodyLarge, color = colors.textSoft)
    }
}

/** Hits, misses and best streak side by side, so the −1 rule is never a surprise. */
@Composable
private fun StatsRow(stats: RoundStats) {
    val colors = LocalSoyColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCell(stringResource(R.string.timeup_hits), if (stats.hits == 0) "0" else stringResource(R.string.timeup_hits_value, stats.hits), colors.green, Modifier.weight(1f))
        StatCell(stringResource(R.string.timeup_misses_label), if (stats.misses == 0) "0" else stringResource(R.string.timeup_misses_value, stats.misses), colors.danger, Modifier.weight(1f))
        StatCell(stringResource(R.string.timeup_best_streak), stringResource(R.string.timeup_streak_value, stats.bestStreak), colors.gold, Modifier.weight(1f))
    }
}

@Composable
private fun StatCell(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .background(colors.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), color = colors.muted, maxLines = 1)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor, maxLines = 1)
    }
}

@Composable
private fun RecordChip(previousBest: Int) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .background(colors.green.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(GameIcons.ArrowUp, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
        Text(stringResource(R.string.timeup_record, previousBest), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.green)
    }
}

@Composable
private fun RankChange(change: Int, modifier: Modifier = Modifier) {
    if (change == 0) return
    val colors = LocalSoyColors.current
    val up = change > 0
    val amount = if (up) change else -change
    val description = pluralStringResource(if (up) R.plurals.cd_rank_up else R.plurals.cd_rank_down, amount, amount)
    Text(
        stringResource(if (up) R.string.timeup_rank_up else R.string.timeup_rank_down, amount),
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
        color = if (up) colors.green else colors.danger,
        modifier = modifier
            .padding(start = 6.dp)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun StatBox(label: String, modifier: Modifier = Modifier, value: @Composable RowScope.() -> Unit) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .background(colors.surface, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = colors.muted)
        Row(content = value)
    }
}

@Composable
private fun NoteRow(icon: ImageVector, text: String) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.textSoft)
    }
}

@Composable
private fun OutlinedAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, colors.locked),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), maxLines = 1)
    }
}

// ------------------------------------------------------------------ 5b: rejected

@Composable
internal fun RejectedScreen(
    outcome: RoundOutcome.Rejected,
    onAcknowledge: () -> Unit,
    onAppeal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    ResultLayout(
        modifier = modifier,
        content = {
            StatusHeader(
                icon = GameIcons.Shield,
                iconTint = TimeUpRed,
                iconBackground = colors.danger.copy(alpha = 0.14f),
                title = stringResource(R.string.rejected_title),
                body = stringResource(R.string.rejected_body, outcome.score),
            )
            InfoList(
                title = stringResource(R.string.rejected_checks_title),
                background = colors.surface,
                items = listOf(
                    AnnotatedString(stringResource(R.string.rejected_check_1)),
                    AnnotatedString(stringResource(R.string.rejected_check_2)),
                    AnnotatedString(stringResource(R.string.rejected_check_3)),
                ),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.gold.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(GameIcons.Info, contentDescription = null, tint = WarningText, modifier = Modifier.size(18.dp))
                Text(
                    pluralStringResource(R.plurals.rejected_strike, outcome.maxStrikes, outcome.strike, outcome.maxStrikes),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = WarningText,
                )
            }
        },
        actions = {
            SoyButton(stringResource(R.string.rejected_ok), onClick = onAcknowledge)
            SoyTextButton(stringResource(R.string.rejected_appeal), onClick = onAppeal)
        },
    )
}

// ------------------------------------------------------------------ not counted (server said no)

@Composable
internal fun NotCountedScreen(outcome: RoundOutcome.NotCounted, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    val body = when (outcome.reason) {
        "round-expired", "round-closed", "round-missing" -> pluralStringResource(R.plurals.not_counted_expired, outcome.score, outcome.score)
        "event-closed", "event-not-live" -> pluralStringResource(R.plurals.not_counted_event_closed, outcome.score, outcome.score)
        "banned" -> stringResource(R.string.not_counted_banned)
        else -> pluralStringResource(R.plurals.not_counted_other, outcome.score, outcome.score)
    }
    ResultLayout(
        modifier = modifier,
        content = {
            StatusHeader(
                icon = GameIcons.Info,
                iconTint = colors.gold,
                iconBackground = colors.surface,
                title = stringResource(R.string.not_counted_title),
                body = body,
            )
        },
        actions = {
            SoyButton(stringResource(R.string.not_counted_ok), onClick = onExit)
        },
    )
}

// ------------------------------------------------------------------ 5c: offline

@Composable
internal fun OfflineScreen(score: Int, retrying: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    ResultLayout(
        modifier = modifier,
        content = {
            StatusHeader(
                icon = GameIcons.WifiOff,
                iconTint = colors.gold,
                iconBackground = colors.surface,
                title = stringResource(R.string.offline_title),
                body = pluralStringResource(R.plurals.offline_body, score, score),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surface, RoundedCornerShape(16.dp))
                    .padding(16.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    if (retrying) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = colors.gold, strokeWidth = 2.5.dp)
                    } else {
                        Icon(GameIcons.Retry, contentDescription = null, tint = colors.gold)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.offline_retrying), style = MaterialTheme.typography.titleMedium, color = colors.text)
                    Text(stringResource(R.string.offline_valid), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.muted)
                }
            }
            InfoList(
                title = stringResource(R.string.offline_rules_title),
                background = FieldColor,
                items = listOf(
                    AnnotatedString.fromHtml(stringResource(R.string.offline_rule_1)),
                    AnnotatedString.fromHtml(stringResource(R.string.offline_rule_2)),
                    AnnotatedString(stringResource(R.string.offline_rule_3)),
                ),
            )
        },
        actions = {
            SoyButton(stringResource(R.string.offline_retry_now), onClick = onRetry, loading = retrying)
        },
    )
}

// ------------------------------------------------------------------ shared pieces

/** Scrollable content on top, actions pinned to the bottom. */
@Composable
internal fun ResultLayout(
    modifier: Modifier = Modifier,
    centerContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = if (centerContent) Alignment.Center else Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 24.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
        actions()
    }
}

@Composable
internal fun StatusHeader(icon: ImageVector, iconTint: Color, iconBackground: Color, title: String, body: String) {
    val colors = LocalSoyColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier
                .size(96.dp)
                .background(iconBackground, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(46.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 32.sp),
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = colors.textSoft,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun InfoList(title: String, background: Color, items: List<AnnotatedString>) {
    val colors = LocalSoyColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(title, color = colors.muted)
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("·", style = ListStyle, color = colors.rosaLight, fontWeight = FontWeight.Bold)
                Text(item, style = ListStyle, color = ListText)
            }
        }
    }
}

private val ListStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun TimeUpPreview() {
    SoyPreview {
        TimeUpScreen(
            stats = RoundStats(hits = 124, misses = 6, bestStreak = 31),
            outcome = RoundOutcome.Accepted(score = 118, previousBest = 87, rank = 7, rankChange = 35, pointsToNextRank = 3, verifying = true, total = 1234),
            onWatchAd = {},
            onOpenLeaderboard = {},
            onShare = {},
            onExit = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PracticeTimeUpPreview() {
    SoyPreview { PracticeTimeUpScreen(score = 64, stats = RoundStats(68, 4, 17), onPlayAgain = {}, onExit = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RejectedPreview() {
    SoyPreview { RejectedScreen(RoundOutcome.Rejected(score = 214, strike = 1, maxStrikes = 3), onAcknowledge = {}, onAppeal = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OfflinePreview() {
    SoyPreview { OfflineScreen(score = 96, retrying = false, onRetry = {}) }
}

private const val COUNT_UP_MS = 1_000
/** The burst starts as the count-up lands. */
private const val CONFETTI_DELAY_MS = 800L
