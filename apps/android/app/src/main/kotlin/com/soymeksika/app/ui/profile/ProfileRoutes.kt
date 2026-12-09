package com.soymeksika.app.ui.profile

import androidx.compose.runtime.Composable

// Entry points called from navigation/AppNavigation.kt.

/** 5a · Profile tab. Signing out or deleting the account flips the session; navigation follows. */
@Composable
fun ProfileRoute(
    onOpenTrophies: () -> Unit,
    onOpenEventHistory: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSoundSettings: () -> Unit,
) = ProfileRouteContent(
    onOpenTrophies = onOpenTrophies,
    onOpenEventHistory = onOpenEventHistory,
    onOpenRules = onOpenRules,
    onOpenSoundSettings = onOpenSoundSettings,
)

/** Full game rules. */
@Composable
fun RulesRoute(onBack: () -> Unit) = RulesScreen(onBack = onBack)
