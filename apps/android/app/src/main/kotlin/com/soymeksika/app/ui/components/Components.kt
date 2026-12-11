package com.soymeksika.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.data.model.BadgeKind
import com.soymeksika.app.data.model.RewardTier
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.ui.theme.LocalSoyColors
import com.soymeksika.app.ui.theme.SoyColors
import com.soymeksika.app.ui.theme.SoyMeksikaTheme

/** Standard horizontal padding for screens. */
val ScreenPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)

enum class SoyButtonStyle { Primary, Gold, Secondary }

/** 56 dp tall, 16 dp corners: the main call to action on most screens. */
@Composable
fun SoyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: SoyButtonStyle = SoyButtonStyle.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalSoyColors.current
    val (container, content) = when (style) {
        SoyButtonStyle.Primary -> colors.rosa to Color.White
        SoyButtonStyle.Gold -> colors.gold to colors.onGold
        SoyButtonStyle.Secondary -> colors.surface to colors.text
    }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.4f),
            disabledContentColor = content.copy(alpha = 0.6f),
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), color = content, strokeWidth = 2.5.dp)
        } else {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Pink text link, for secondary actions under a main button. */
@Composable
fun SoyTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalSoyColors.current.rosaLight) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.titleSmall)
    }
}

/** 44 dp rounded-square back (or close) button with an optional title, as in the design. */
@Composable
fun BackHeader(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    close: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalSoyColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledIconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp),
            shape = if (close) CircleShape else RoundedCornerShape(12.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.surface, contentColor = colors.text),
        ) {
            Icon(
                if (close) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(if (close) R.string.cd_close else R.string.cd_back),
            )
        }
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textSoft,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        trailing()
    }
}

/** Dark surface card, 18 dp corners. */
@Composable
fun SoyCard(
    modifier: Modifier = Modifier,
    color: Color = LocalSoyColors.current.surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .background(color, RoundedCornerShape(18.dp))
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** Small caps label above a section ("RECOMPENSAS", "CÓMO SE JUEGA"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalSoyColors.current.textSoft) {
    Text(
        text.uppercase(),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
        color = color,
    )
}

/** "SoyMeksika" wordmark used in headers. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(22.dp)
                .background(colors.gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(15.dp).background(colors.rosa, CircleShape))
        }
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = colors.text)
    }
}

/** Label over a big number, used in stat rows ("TU MEJOR 87"). */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = LocalSoyColors.current.text) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .background(colors.surfaceHigh, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), color = colors.muted, maxLines = 1)
        Text(value, style = MaterialTheme.typography.headlineMedium, color = valueColor, maxLines = 1)
    }
}

fun SoyColors.tierColor(tier: RewardTier): Color = when (tier) {
    RewardTier.CROWN -> gold
    RewardTier.SILVER -> silver
    RewardTier.BRONZE -> bronze
    RewardTier.TOP10 -> rosaLight
    RewardTier.PARTICIPANT -> muted
}

fun SoyColors.badgeColor(kind: BadgeKind): Color = when (kind) {
    BadgeKind.CROWN, BadgeKind.TOP10 -> gold
    BadgeKind.SILVER -> silver
    BadgeKind.BRONZE -> bronze
    BadgeKind.PARTICIPANT -> rosaLight
    BadgeKind.MILESTONE -> green
}

/** Round medal with a short mark ("10", "3", "x4"). Locked badges are dimmed. */
@Composable
fun BadgeMedal(mark: String, kind: BadgeKind, modifier: Modifier = Modifier, size: Dp = 56.dp, locked: Boolean = false) {
    val colors = LocalSoyColors.current
    Box(
        modifier
            .size(size)
            .background(if (locked) colors.locked else colors.badgeColor(kind), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            mark,
            color = if (locked) colors.muted else colors.onGold,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.3f).sp,
            maxLines = 1,
        )
    }
}

/**
 * Rank circle + nickname + optional reward [tag] (colored by tier) + score.
 * [highlight] marks the player's own row.
 */
@Composable
fun RankRow(
    standing: Standing,
    modifier: Modifier = Modifier,
    highlight: Boolean = standing.isMe,
    subtitle: String? = null,
    tag: String? = null,
) {
    val colors = LocalSoyColors.current
    val tierColor = colors.tierColor(standing.tier)
    Row(
        modifier
            .fillMaxWidth()
            .background(if (highlight) colors.rosa.copy(alpha = 0.18f) else colors.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(if (standing.rank <= 3) tierColor else colors.surfaceHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${standing.rank}",
                style = MaterialTheme.typography.titleSmall,
                color = if (standing.rank <= 3) colors.onGold else colors.text,
                maxLines = 1,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(standing.nickname, style = MaterialTheme.typography.titleMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1)
        }
        if (tag != null) {
            Text(
                tag,
                style = MaterialTheme.typography.labelMedium,
                color = tierColor,
                maxLines = 1,
                modifier = Modifier
                    .background(tierColor.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Text(formatCount(standing.score), style = MaterialTheme.typography.titleLarge, color = colors.text)
    }
}

/** Centered spinner for a loading screen or section. */
@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = LocalSoyColors.current.gold)
    }
}

/** Centered message with a retry button. */
@Composable
fun ErrorBox(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = colors.textSoft, textAlign = TextAlign.Center)
        SoyButton(stringResource(R.string.action_retry), onClick = onRetry, style = SoyButtonStyle.Secondary)
    }
}

/** Preview wrapper: theme + dark ground, phone sized. */
@Composable
fun SoyPreview(content: @Composable () -> Unit) {
    SoyMeksikaTheme {
        Box(Modifier.background(LocalSoyColors.current.ground)) { content() }
    }
}

@Preview(widthDp = 390, heightDp = 420)
@Composable
private fun ComponentsPreview() {
    SoyPreview {
        Column(Modifier.padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BackHeader(onBack = {}, title = "Evento")
            SoyButton("Jugar ahora", onClick = {}, style = SoyButtonStyle.Gold)
            RankRow(Standing(1, "dedos_de_oro", 142))
            RankRow(Standing(7, "taquero_veloz", 118, isMe = true), subtitle = "En el top 10")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgeMedal("10", BadgeKind.TOP10)
                BadgeMedal("1", BadgeKind.CROWN, locked = true)
            }
        }
    }
}
