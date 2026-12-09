package com.soymeksika.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.Wordmark
import com.soymeksika.app.ui.theme.LocalSoyColors

/** 1a · First screen: pitch + "Entrar con mi número". */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, onOpenRules: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
    ) {
        Wordmark()

        // Hero: the tap button with its halo, over decorative rings (drawn, not composed).
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .drawBehind {
                    val center = this.center
                    val unit = size.minDimension / 2f
                    drawCircle(colors.surfaceHigh, radius = unit * 0.98f, center = center, style = Stroke(2.dp.toPx()))
                    drawCircle(colors.locked, radius = unit * 0.75f, center = center, style = Stroke(2.dp.toPx()))
                    drawCircle(colors.rosa.copy(alpha = 0.45f), radius = unit * 0.52f, center = center, style = Stroke(3.dp.toPx()))
                },
            contentAlignment = Alignment.Center,
        ) {
            TapHero()
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val tagline1 = stringResource(R.string.auth_welcome_tagline_1)
            val tagline2 = stringResource(R.string.auth_welcome_tagline_2)
            Text(
                buildAnnotatedString {
                    append(tagline1)
                    append('\n')
                    withStyle(SpanStyle(color = colors.gold)) { append(tagline2) }
                },
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displayMedium.copy(lineHeight = 45.sp, letterSpacing = (-1.2).sp),
                color = colors.text,
            )
            Text(
                stringResource(R.string.auth_welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSoft,
            )
            Spacer(Modifier.height(4.dp))
            SoyButton(stringResource(R.string.auth_welcome_cta), onClick = onContinue)
            val terms = stringResource(R.string.auth_link_terms)
            val privacy = stringResource(R.string.auth_link_privacy)
            Text(
                rememberLinkedText(
                    full = stringResource(R.string.auth_welcome_legal, terms, privacy),
                    links = listOf(InlineLink.Action(terms, onOpenRules), InlineLink.Url(privacy, SoyLinks.PRIVACY)),
                ),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TapHero() {
    val colors = LocalSoyColors.current
    Box(
        Modifier
            .size(240.dp)
            .drawBehind {
                // Two soft halos around the 180 dp button (14 dp and 30 dp wide in the design).
                val r = 90.dp.toPx()
                drawCircle(colors.rosa.copy(alpha = 0.08f), radius = r + 30.dp.toPx())
                drawCircle(colors.rosa.copy(alpha = 0.18f), radius = r + 14.dp.toPx())
            }
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(180.dp)
                .background(colors.rosa, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.auth_welcome_tap),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp),
                color = Color.White,
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun WelcomePreview() {
    SoyPreview { WelcomeScreen(onContinue = {}, onOpenRules = {}) }
}

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun WelcomeSmallPreview() {
    SoyPreview { WelcomeScreen(onContinue = {}, onOpenRules = {}) }
}
