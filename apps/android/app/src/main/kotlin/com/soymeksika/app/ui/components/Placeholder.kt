package com.soymeksika.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.soymeksika.app.ui.theme.LocalSoyColors

/** Temporary stand-in while a screen is being built. */
@Composable
fun PlaceholderScreen(name: String, vararg actions: Pair<String, () -> Unit>) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = MaterialTheme.typography.headlineMedium, color = LocalSoyColors.current.text)
        actions.forEach { (label, onClick) -> SoyButton(label, onClick = onClick, style = SoyButtonStyle.Secondary) }
    }
}
