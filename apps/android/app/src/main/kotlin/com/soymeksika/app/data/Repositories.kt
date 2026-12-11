package com.soymeksika.app.data

import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.Champion
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.GoogleSignInResult
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.data.model.PlayedEvent
import com.soymeksika.app.data.model.PlayerScores
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.data.model.VerifyResult
import com.soymeksika.game.Tap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The screens only talk to these interfaces. Today they are backed by the mocks in
 * data/mock; sign-in is Firebase phone auth (data/firebase) when configured, and the rest will call the Next.js API (/api/...).
 */
interface AuthRepository {
    val session: StateFlow<Session>

    /** Sign in with Google (Credential Manager bottom sheet). The main way in. */
    suspend fun signInWithGoogle(): GoogleSignInResult

    /** Sends the SMS code (Firebase phone auth). [phone] is 10 digits, without +52. */
    suspend fun sendCode(phone: String): Result<Unit>

    suspend fun verifyCode(code: String): VerifyResult

    suspend fun isNicknameAvailable(nickname: String): Boolean

    suspend fun completeProfile(nickname: String, state: MxState?, notifications: Boolean): Result<Unit>

    suspend fun setNotifications(enabled: Boolean)

    suspend fun signOut()

    suspend fun deleteAccount()
}

interface EventRepository {
    fun home(): Flow<HomeState>

    suspend fun event(eventId: String): GameEvent

    fun leaderboard(eventId: String): Flow<Leaderboard>

    suspend fun pastEvents(): List<GameEvent>

    /** Join an upcoming event ("Unirme") or leave it. Home reflects it right away. */
    suspend fun setJoined(eventId: String, joined: Boolean)

    /** Every event the signed-in player has points in (live, in review or final), newest first. */
    suspend fun myEvents(): List<PlayedEvent>

    suspend fun finalResults(eventId: String): FinalResults

    /** A player's total, best and every accepted round (score and time) in an event. */
    suspend fun playerScores(eventId: String, playerId: String): PlayerScores
}

interface RewardsRepository {
    fun badges(): Flow<List<Badge>>

    suspend fun badge(badgeId: String): Badge

    suspend fun hallOfFame(): List<Champion>

    /** The player has seen their trophy case: badges stop being marked new. */
    fun markBadgesSeen()
}

/** startRound fails with this when the player has no round left: they must watch an ad first. */
class NoPlaysLeftException : Exception("No rounds left")

interface GameRepository {
    /**
     * POST /api/rounds/start. Null [eventId] means a practice round (not ranked, always free).
     * Fails with [NoPlaysLeftException] when an official round needs an ad first.
     */
    suspend fun startRound(eventId: String?): Result<RoundTicket>

    /**
     * POST /api/rounds/finish with the raw taps; the server replays them with game-core.
     * Network failures come back as [RoundOutcome.PendingUpload], not as exceptions.
     */
    suspend fun finishRound(ticket: RoundTicket, taps: List<Tap>): RoundOutcome

    /**
     * Shows an AdMob rewarded ad. On [AdResult.Rewarded] the server has granted one round (SSV).
     * Every round is free and there is no limit on how many ads a player may watch.
     * [onShowing] runs just before a real ad goes full screen: from then on the player can no
     * longer cancel from the app, only from the ad itself.
     */
    suspend fun showRewardedAd(onShowing: () -> Unit = {}): AdResult
}
