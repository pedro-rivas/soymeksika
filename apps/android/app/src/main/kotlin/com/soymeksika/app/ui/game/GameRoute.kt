package com.soymeksika.app.ui.game

import androidx.compose.runtime.Composable

/** Entry point for a round (3a–3f, 5b, 5c). [eventId] null = practice. */
@Composable
fun GameRoute(eventId: String?, onExit: () -> Unit, onOpenLeaderboard: (eventId: String) -> Unit) {
    GameScreen(onExit = onExit)
}
