package com.soymeksika.app.ui.rewards

import androidx.compose.runtime.Composable
import com.soymeksika.app.ui.components.PlaceholderScreen

// Stubs: replaced by leaderboard (4a), event ended (4b), badge unlocked (4c), trophy case (4d).

@Composable
fun LeaderboardRoute(eventId: String?, onOpenEventResults: (eventId: String) -> Unit) =
    PlaceholderScreen("4a · Ranking")

@Composable
fun EventEndedRoute(eventId: String, onBack: () -> Unit, onOpenBadge: (badgeId: String) -> Unit, onOpenLeaderboard: () -> Unit) =
    PlaceholderScreen("4b · Event ended", "Insignia" to { onOpenBadge("top10-navidad") })

@Composable
fun BadgeUnlockedRoute(badgeId: String, onClose: () -> Unit, onOpenTrophies: () -> Unit) =
    PlaceholderScreen("4c · Badge $badgeId", "Trofeos" to onOpenTrophies)

@Composable
fun TrophyCaseRoute(onBack: () -> Unit) = PlaceholderScreen("4d · Trophy case", "Back" to onBack)
