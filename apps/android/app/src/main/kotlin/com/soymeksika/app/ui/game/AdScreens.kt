package com.soymeksika.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soymeksika.app.R
import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyButtonStyle
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.theme.LocalSoyColors

private val AdBackground = Color(0xFF0B0910)
private val Translucent = Color.White.copy(alpha = 0.12f)

// ------------------------------------------------------------------ 3e: loading the ad

/**
 * 3e. Shown while the AdMob ad loads; the SDK then plays it full screen over this screen and
 * the player comes back here for a moment when it closes.
 */
@Composable
internal fun AdLoadingScreen(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .background(AdBackground)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FilledIconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Translucent, contentColor = colors.text),
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_ad_close), modifier = Modifier.size(18.dp))
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(FieldColor, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = colors.gold)
                Text(stringResource(R.string.ad_loading), style = MaterialTheme.typography.bodyMedium, color = colors.textSoft)
            }
        }
        val prefix = stringResource(R.string.ad_reward_prefix)
        val value = stringResource(R.string.ad_reward_value)
        Row(
            Modifier
                .fillMaxWidth()
                .background(FieldColor, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(GameIcons.Gift, contentDescription = null, tint = colors.gold, modifier = Modifier.size(20.dp))
            Text(
                buildAnnotatedString {
                    append(prefix)
                    append(' ')
                    withStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.Bold)) { append(value) }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSoft,
            )
        }
    }
}

// ------------------------------------------------------------------ 3f: no ad

/**
 * 3f. [secondsLeft] is the wait before the next attempt (no fill) or until midnight (daily limit).
 */
@Composable
internal fun NeedsAdScreen(onWatchAd: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    ResultLayout(
        modifier = modifier,
        centerContent = true,
        content = {
            StatusHeader(
                icon = GameIcons.VideoOff,
                iconTint = colors.gold,
                iconBackground = colors.surface,
                title = stringResource(R.string.ad_needed_title),
                body = stringResource(R.string.ad_needed_body),
            )
        },
        actions = {
            SoyButton(stringResource(R.string.ad_needed_cta), onClick = onWatchAd)
            SoyTextButton(stringResource(R.string.timeup_home), onClick = onExit)
        },
    )
}

@Composable
internal fun AdUnavailableScreen(
    reason: AdResult,
    secondsLeft: Long,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    val (title, body) = when (reason) {
        AdResult.ClosedEarly -> R.string.ad_closed_title to R.string.ad_closed_body
        AdResult.NoFill, AdResult.Rewarded -> R.string.ad_nofill_title to R.string.ad_nofill_body
    }
    val chip = when (reason) {
        AdResult.ClosedEarly -> null
        AdResult.NoFill, AdResult.Rewarded ->
            if (secondsLeft > 0) {
                stringResource(R.string.ad_nofill_next, secondsLeft / 60, secondsLeft % 60)
            } else {
                stringResource(R.string.ad_nofill_ready)
            }
    }
    ResultLayout(
        modifier = modifier,
        centerContent = true,
        content = {
            StatusHeader(
                icon = GameIcons.VideoOff,
                iconTint = colors.gold,
                iconBackground = colors.surface,
                title = stringResource(title),
                body = stringResource(body),
            )
            if (chip != null) {
                Text(
                    chip,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.gold,
                    modifier = Modifier
                        .background(colors.surface, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        actions = {
            when (reason) {
                AdResult.ClosedEarly -> SoyButton(stringResource(R.string.ad_try_again), onClick = onRetry)
                AdResult.NoFill, AdResult.Rewarded -> {
                    val ready = secondsLeft <= 0
                    SoyButton(
                        stringResource(R.string.action_retry),
                        onClick = onRetry,
                        enabled = ready,
                        style = if (ready) SoyButtonStyle.Primary else SoyButtonStyle.Secondary,
                    )
                }
            }
            SoyTextButton(stringResource(R.string.timeup_home), onClick = onExit)
        },
    )
}

// ------------------------------------------------------------------ previews

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AdLoadingPreview() {
    SoyPreview { AdLoadingScreen(onClose = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AdNoFillPreview() {
    SoyPreview { AdUnavailableScreen(AdResult.NoFill, secondsLeft = 30, onRetry = {}, onExit = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AdClosedEarlyPreview() {
    SoyPreview { AdUnavailableScreen(AdResult.ClosedEarly, secondsLeft = 0, onRetry = {}, onExit = {}) }
}

