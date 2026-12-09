package com.soymeksika.app.ui.profile

import com.soymeksika.app.ui.components.SoyButtonStyle
import com.soymeksika.app.ui.components.SoyButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soymeksika.app.R
import com.soymeksika.app.data.mock.DemoSettings
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyCard
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors

/** Debug-only switches for the mock data, so reviewers can reach every screen state. */
@Composable
internal fun DemoModeSection(demo: DemoState, actions: ProfileActions, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    SoyCard(modifier, color = colors.surface) {
        SectionLabel(stringResource(R.string.profile_demo_title), color = colors.gold)
        Text(stringResource(R.string.profile_demo_body), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        ScenarioPicker(
            label = stringResource(R.string.profile_demo_home),
            options = DemoSettings.HomeScenario.entries,
            selected = demo.home,
            optionLabel = { it.label },
            onSelect = actions.onDemoHome,
        )
        ScenarioPicker(
            label = stringResource(R.string.profile_demo_ad),
            options = DemoSettings.AdScenario.entries,
            selected = demo.ad,
            optionLabel = { it.label },
            onSelect = actions.onDemoAd,
        )
        ScenarioPicker(
            label = stringResource(R.string.profile_demo_round),
            options = DemoSettings.RoundScenario.entries,
            selected = demo.round,
            optionLabel = { it.label },
            onSelect = actions.onDemoRound,
        )
        // Verifies Crashlytics: the app closes; the report is sent on the next launch.
        SoyButton(
            stringResource(R.string.profile_demo_crash),
            onClick = { throw RuntimeException("Prueba de Crashlytics (Modo demo)") },
            style = SoyButtonStyle.Secondary,
        )
    }
}

@Composable
private fun <T> ScenarioPicker(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = LocalSoyColors.current
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSoft)
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val isSelected = option == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    label = { Text(optionLabel(option)) },
                    modifier = Modifier.semantics { role = Role.RadioButton },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceHigh,
                        labelColor = colors.textSoft,
                        selectedContainerColor = colors.rosa,
                        selectedLabelColor = colors.text,
                    ),
                    border = if (isSelected) null else BorderStroke(1.dp, colors.locked),
                )
            }
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun DemoModePreview() {
    SoyPreview {
        DemoModeSection(
            DemoState(DemoSettings.HomeScenario.UPCOMING, DemoSettings.AdScenario.NO_FILL, DemoSettings.RoundScenario.ACCEPTED),
            ProfileActions(),
            Modifier.padding(20.dp),
        )
    }
}
