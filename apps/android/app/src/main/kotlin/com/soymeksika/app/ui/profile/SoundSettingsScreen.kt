package com.soymeksika.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.data.GameFeel
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.SectionLabel
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors

/** Perfil → Sonido y vibración. Saved on the phone, applied from the next tap. */
@Composable
fun SoundSettingsRoute(onBack: () -> Unit) {
    val settings = LocalContext.current.appContainer.gameFeel
    val feel by settings.state.collectAsStateWithLifecycle()
    SoundSettingsScreen(feel = feel, onChange = { next -> settings.update { next } }, onBack = onBack)
}

@Composable
fun SoundSettingsScreen(feel: GameFeel, onChange: (GameFeel) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackHeader(onBack = onBack, title = stringResource(R.string.sound_title))
        FeelSwitch(stringResource(R.string.sound_music), stringResource(R.string.sound_music_detail), feel.music) { onChange(feel.copy(music = it)) }
        FeelSwitch(stringResource(R.string.sound_effects), stringResource(R.string.sound_effects_detail), feel.soundEffects) { onChange(feel.copy(soundEffects = it)) }
        FeelSwitch(stringResource(R.string.sound_vibration), stringResource(R.string.sound_vibration_detail), feel.vibration) { onChange(feel.copy(vibration = it)) }
        FeelSwitch(stringResource(R.string.sound_numbers), stringResource(R.string.sound_numbers_detail), feel.floatingNumbers) { onChange(feel.copy(floatingNumbers = it)) }
        FeelSwitch(stringResource(R.string.sound_shake), stringResource(R.string.sound_shake_detail), feel.shakeOnMiss) { onChange(feel.copy(shakeOnMiss = it)) }

        val volumeLabel = stringResource(R.string.sound_music_volume)
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionLabel(volumeLabel, color = colors.gold)
            Slider(
                value = feel.musicVolume,
                onValueChange = { onChange(feel.copy(musicVolume = it)) },
                enabled = feel.music,
                modifier = Modifier.semantics { contentDescription = volumeLabel },
                colors = SliderDefaults.colors(thumbColor = colors.text, activeTrackColor = colors.gold, inactiveTrackColor = colors.surfaceHigh),
            )
            Text(stringResource(R.string.sound_music_volume_detail), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

@Composable
private fun FeelSwitch(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(colors.surface, RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.text)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.rosa, checkedThumbColor = colors.text, uncheckedTrackColor = colors.locked),
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SoundSettingsPreview() {
    SoyPreview { SoundSettingsScreen(GameFeel(), onChange = {}, onBack = {}) }
}
