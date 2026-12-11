package com.soymeksika.app.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Every destination in the app. A sealed class so kotlinx.serialization handles the back
 * stack's polymorphic saving automatically (Navigation 3 recipe: saveable back stack).
 */
@Serializable
sealed class Route(
    /** Shown with the bottom navigation bar. */
    val isTopLevel: Boolean = false,
    /** Part of sign-in; dropped from the back stack once the player is signed in. */
    val isAuth: Boolean = false,
) : NavKey {
    // Sign-in
    @Serializable data object Welcome : Route(isAuth = true)

    @Serializable data object PhoneEntry : Route(isAuth = true)

    @Serializable data class OtpEntry(val phone: String) : Route(isAuth = true)

    @Serializable data object ProfileSetup : Route(isAuth = true)

    // Bottom bar tabs
    @Serializable data object Home : Route(isTopLevel = true)

    /** [showPast] opens the "Eventos pasados" tab. */
    @Serializable data class Ranking(val eventId: String? = null, val showPast: Boolean = false) : Route(isTopLevel = true)

    @Serializable data object Profile : Route(isTopLevel = true)

    // Events
    @Serializable data class EventDetail(val eventId: String) : Route()

    /** A round. [eventId] null means practice mode (not ranked). */
    @Serializable data class Game(val eventId: String?) : Route()

    // Results and rewards
    @Serializable data class EventEnded(val eventId: String) : Route()

    @Serializable data class BadgeUnlocked(val badgeId: String) : Route()

    @Serializable data object TrophyCase : Route()

    /** Perfil → Historial de eventos: the events the player has points in. */
    @Serializable data object EventHistory : Route()

    /** Someone's scores in an event: total, best and every round with its time. */
    @Serializable data class PlayerScores(val eventId: String, val playerId: String) : Route()

    @Serializable data object Rules : Route()

    /** Perfil → Sonido y vibración. */
    @Serializable data object SoundSettings : Route()
}
