package com.soymeksika.app.ui.events

import androidx.compose.runtime.Composable
import com.soymeksika.app.ui.components.PlaceholderScreen

// Stubs: replaced by home (2a–2c) and event detail (2d).

@Composable
fun HomeRoute(
    onPlay: (eventId: String) -> Unit,
    onPractice: () -> Unit,
    onOpenEvent: (eventId: String) -> Unit,
    onOpenLeaderboard: (eventId: String) -> Unit,
    onOpenEventResults: (eventId: String) -> Unit,
) = PlaceholderScreen(
    "2a · Home",
    "Jugar" to { onPlay("reto-navideno") },
    "Práctica" to onPractice,
    "Evento" to { onOpenEvent("reto-navideno") },
    "Resultados" to { onOpenEventResults("reto-navideno") },
)

@Composable
fun EventDetailRoute(eventId: String, onBack: () -> Unit, onPlay: () -> Unit, onOpenRules: () -> Unit) =
    PlaceholderScreen("2d · Event $eventId", "Jugar" to onPlay)
