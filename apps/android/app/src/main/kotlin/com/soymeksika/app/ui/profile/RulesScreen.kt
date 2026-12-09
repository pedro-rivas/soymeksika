package com.soymeksika.app.ui.profile

import androidx.annotation.ArrayRes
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soymeksika.app.R
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyCard
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors

private class RulesSection(@param:StringRes val title: Int, @param:ArrayRes val items: Int)

private val sections = listOf(
    RulesSection(R.string.rules_how_title, R.array.rules_how),
    RulesSection(R.string.rules_winner_title, R.array.rules_winner),
    RulesSection(R.string.rules_events_title, R.array.rules_events),
    RulesSection(R.string.rules_rewards_title, R.array.rules_rewards),
    RulesSection(R.string.rules_account_title, R.array.rules_account),
    RulesSection(R.string.rules_fair_title, R.array.rules_fair),
)

/** Full game rules, linked from the welcome screen, profile setup, event detail and profile. */
@Composable
fun RulesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackHeader(onBack = onBack)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.rules_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 35.sp),
                color = colors.text,
            )
            Text(stringResource(R.string.rules_intro), style = MaterialTheme.typography.bodyMedium, color = colors.textSoft)
        }
        sections.forEach { section ->
            SoyCard(Modifier.fillMaxWidth()) {
                SectionLabel(stringResource(section.title))
                stringArrayResource(section.items).forEachIndexed { index, item ->
                    NumberedRule(index + 1, item)
                }
            }
        }
        Text(stringResource(R.string.rules_contact), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun NumberedRule(number: Int, text: String) {
    val colors = LocalSoyColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .background(colors.surfaceHigh, CircleShape)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = colors.gold)
        }
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.text)
    }
}

@Preview(widthDp = 390, heightDp = 1800)
@Composable
private fun RulesPreview() {
    SoyPreview { RulesScreen(onBack = {}) }
}
