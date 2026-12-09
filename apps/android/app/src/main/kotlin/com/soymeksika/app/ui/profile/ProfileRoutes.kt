package com.soymeksika.app.ui.profile

import androidx.compose.runtime.Composable
import com.soymeksika.app.ui.components.PlaceholderScreen

// Stubs: replaced by the profile (5a) and rules screens.

@Composable
fun ProfileRoute(onOpenTrophies: () -> Unit, onOpenEventHistory: () -> Unit, onOpenRules: () -> Unit) =
    PlaceholderScreen("5a · Profile", "Trofeos" to onOpenTrophies)

@Composable
fun RulesRoute(onBack: () -> Unit) = PlaceholderScreen("Reglas", "Back" to onBack)
