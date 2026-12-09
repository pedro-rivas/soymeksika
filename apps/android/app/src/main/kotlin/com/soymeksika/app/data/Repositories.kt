package com.soymeksika.app.data

import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.Champion
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.data.model.VerifyResult
import com.soymeksika.game.Tap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The screens only talk to these interfaces. Today they are backed by the mocks in
 * data/mock; the real versions call Clerk and the Next.js API (/api/...).
 */
interface AuthRepository {
    val session: StateFlow<Session>

    /** Sends the SMS code (Clerk phone OTP). [phone] is 10 digits, without +52. */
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

    suspend fun finalResults(eventId: String): FinalResults
}

interface RewardsRepository {
    fun badges(): Flow<List<Badge>>

    suspend fun badge(badgeId: String): Badge

    suspend fun hallOfFame(): List<Champion>
}

interface GameRepository {
    /** POST /api/rounds/start. Null [eventId] means a practice round (not ranked). */
    suspend fun startRound(eventId: String?): Result<RoundTicket>

    /** POST /api/rounds/finish with the raw taps; the server replays them with game-core. */
    suspend fun finishRound(ticket: RoundTicket, taps: List<Tap>): RoundOutcome

    /** Shows an AdMob rewarded ad. The credit itself is granted by the server (SSV). */
    suspend fun showRewardedAd(): AdResult
}
