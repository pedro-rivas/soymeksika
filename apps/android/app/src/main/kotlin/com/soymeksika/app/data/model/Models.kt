package com.soymeksika.app.data.model

import kotlinx.serialization.Serializable
import java.time.Instant

/** The signed-in player as shown in the app. The phone number is never shown in full. */
data class Player(
    val id: String,
    val nickname: String,
    val accountLabel: String,
    val state: String?,
    val record: Int,
    val eventsPlayed: Int,
    val trophies: Int,
    val newBadges: Int,
    val notificationsOn: Boolean,
)

sealed interface Session {
    data object SignedOut : Session

    /** Phone verified, nickname not chosen yet. */
    data class NeedsProfile(val contact: String) : Session

    data class SignedIn(val player: Player) : Session
}

enum class EventStatus { UPCOMING, LIVE, REVIEW, FINAL }

data class GameEvent(
    val id: String,
    val name: String,
    val rewardsSummary: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val status: EventStatus,
    val players: Int,
)

/** Reward tier a final rank earns. Digital only: no prizes with monetary value. */
enum class RewardTier { CROWN, SILVER, BRONZE, TOP10, PARTICIPANT }

data class Standing(
    val rank: Int,
    val nickname: String,
    /** Event points: the total of every accepted round. */
    val score: Int,
    val isMe: Boolean = false,
    /** Opens this player's scores (their uid on the server). */
    val playerId: String = nickname,
) {
    val tier: RewardTier
        get() = when (rank) {
            1 -> RewardTier.CROWN
            2 -> RewardTier.SILVER
            3 -> RewardTier.BRONZE
            in 4..10 -> RewardTier.TOP10
            else -> RewardTier.PARTICIPANT
        }
}

/**
 * The player's numbers in one event. Every round adds to [total], which is what the ranking
 * uses; [best] is the best single round ("Mejor" on screen).
 */
data class MyEventStats(
    val best: Int,
    val rank: Int,
    val roundsPlayed: Int,
    /** Points needed to enter the top 10, or 0 when already in it. */
    val pointsToTop10: Int,
    /** Points needed to pass the player right above, or null when first. */
    val pointsToNextRank: Int?,
    /** Event total: the sum of every accepted round. */
    val total: Int = best,
)

/** One accepted round in a player's public history. */
data class PlayerRound(val roundId: String, val score: Int, val finishedAt: Instant)

/** What anyone sees when they tap a player on the ranking. */
data class PlayerScores(
    val eventId: String,
    val eventName: String,
    val playerId: String,
    val nickname: String,
    val rank: Int,
    val players: Int,
    val total: Int,
    val best: Int,
    val isMe: Boolean,
    /** Newest first. */
    val rounds: List<PlayerRound>,
)

/** One event the signed-in player has points in, for Perfil → Historial de eventos. */
data class PlayedEvent(
    val event: GameEvent,
    val rank: Int,
    val total: Int,
    val rounds: Int,
)

data class Leaderboard(
    val event: GameEvent,
    val top: List<Standing>,
    val me: Standing?,
    val myStats: MyEventStats?,
)

/** An event that hasn't started, and whether the player joined it (reminder when it starts). */
data class UpcomingEvent(
    val event: GameEvent,
    val joined: Boolean = false,
    /** Players who joined ("N inscritos"). */
    val joinedCount: Int = 0,
)

sealed interface HomeState {
    data class Live(
        val event: GameEvent,
        val myStats: MyEventStats,
        val top3: List<Standing>,
        val freeRoundsLeft: Int,
        /** Every event still to come, soonest first. */
        val upcoming: List<UpcomingEvent> = emptyList(),
        /** Other events live at the same time ("También en vivo"), ending soonest first. */
        val alsoLive: List<GameEvent> = emptyList(),
    ) : HomeState

    /** Nothing live: the next event up top with its countdown, the others after it. */
    data class Upcoming(
        val next: UpcomingEvent,
        val later: List<UpcomingEvent>,
        val lastEvent: GameEvent?,
        val lastEventRank: Int?,
    ) : HomeState

    data object Empty : HomeState
}

enum class BadgeKind { CROWN, SILVER, BRONZE, TOP10, PARTICIPANT, MILESTONE }

data class Badge(
    val id: String,
    val name: String,
    /** "Reto Navideño", "4 eventos", or how to earn it when locked. */
    val detail: String,
    val mark: String,
    val kind: BadgeKind,
    val earned: Boolean,
    val isNew: Boolean = false,
    /** Event the badge was won in, for event badges. */
    val eventId: String? = null,
)

data class Champion(
    val nickname: String,
    val eventName: String,
    val monthLabel: String,
    val score: Int,
)

data class FinalResults(
    val event: GameEvent,
    val podium: List<Standing>,
    val me: Standing?,
    val myRounds: Int,
    /** Badge the player earned in this event, if any. */
    val earnedBadgeId: String?,
    val officialResultsDate: String,
)

/** What the server hands out when a round may start. */
data class RoundTicket(
    val roundId: String,
    val seed: String,
    val eventId: String?,
    val eventName: String?,
    val practice: Boolean,
    val personalBest: Int,
)

sealed interface RoundOutcome {
    data class Accepted(
        /** This round's points. */
        val score: Int,
        /** Best single round before this one. */
        val previousBest: Int,
        val rank: Int,
        val rankChange: Int,
        val pointsToNextRank: Int?,
        val verifying: Boolean,
        /** Event total after adding this round (what the ranking uses). */
        val total: Int = score,
    ) : RoundOutcome {
        val isNewRecord: Boolean get() = score > previousBest
    }

    /** Anti-cheat rejected the round. [strike] of [maxStrikes]. */
    data class Rejected(val score: Int, val strike: Int, val maxStrikes: Int) : RoundOutcome

    /** No connection when the round ended: the screen keeps trying to send it for a while. */
    data class PendingUpload(val score: Int) : RoundOutcome

    /**
     * The server refused the round (it took too long to send, a newer round replaced it, the
     * event closed, or the account is banned): its points don't count. [reason] is the API code.
     */
    data class NotCounted(val score: Int, val reason: String) : RoundOutcome

    data class Practice(val score: Int) : RoundOutcome
}

sealed interface AdResult {
    data object Rewarded : AdResult

    data object NoFill : AdResult

    data object ClosedEarly : AdResult
}

sealed interface GoogleSignInResult {
    data object Ok : GoogleSignInResult

    /** The player closed the account picker. */
    data object Cancelled : GoogleSignInResult

    /** No Google account on the device. */
    data object NoAccount : GoogleSignInResult

    data class Failed(val message: String) : GoogleSignInResult
}

sealed interface VerifyResult {
    data object Ok : VerifyResult

    data class WrongCode(val attemptsLeft: Int) : VerifyResult

    data object TooManyAttempts : VerifyResult
}

/** Mexican states for the optional profile field. */
@Serializable
enum class MxState(val label: String) {
    AGS("Aguascalientes"), BC("Baja California"), BCS("Baja California Sur"), CAM("Campeche"),
    CHIS("Chiapas"), CHIH("Chihuahua"), CDMX("Ciudad de México"), COAH("Coahuila"), COL("Colima"),
    DGO("Durango"), MEX("Estado de México"), GTO("Guanajuato"), GRO("Guerrero"), HGO("Hidalgo"),
    JAL("Jalisco"), MICH("Michoacán"), MOR("Morelos"), NAY("Nayarit"), NL("Nuevo León"), OAX("Oaxaca"),
    PUE("Puebla"), QRO("Querétaro"), QROO("Quintana Roo"), SLP("San Luis Potosí"), SIN("Sinaloa"),
    SON("Sonora"), TAB("Tabasco"), TAMPS("Tamaulipas"), TLAX("Tlaxcala"), VER("Veracruz"),
    YUC("Yucatán"), ZAC("Zacatecas"),
}
