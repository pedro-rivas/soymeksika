package com.soymeksika.app.data.firebase

import com.soymeksika.app.analytics.Tracker
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.NoPlaysLeftException
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.game.GameRules
import com.soymeksika.game.Tap
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException

/**
 * Rounds scored by the Next.js API on Vercel (apps/web/src/app/api/rounds): `start` hands out
 * the seed, `finish` replays the raw taps on the server, adds the round's points to the player's
 * event total and returns the rank. The phone never sends a score.
 *
 * The ad gate (one free official round a day, then one rewarded ad per round) is enforced on the
 * phone with credits saved on the device (RoundCredits).
 */
class ApiGameRepository(
    private val backend: MockBackend,
    private val tracker: Tracker,
    private val api: ApiClient = ApiClient(),
) : GameRepository {

    override suspend fun startRound(eventId: String?): Result<RoundTicket> {
        // Credits live in the mock backend so Home's "Jugar · ver anuncio" label stays in sync.
        if (eventId != null && !backend.takeCredit()) return Result.failure(NoPlaysLeftException())
        return try {
            val data = api.request("POST", "/api/rounds/start", buildJsonObject { put("eventId", eventId) })
            Result.success(
                RoundTicket(
                    roundId = data.string("roundId") ?: throw IOException("start: no roundId"),
                    seed = data.string("seed") ?: throw IOException("start: no seed"),
                    eventId = data.string("eventId"),
                    eventName = data.string("eventName"),
                    practice = data["practice"]?.jsonPrimitive?.booleanOrNull ?: (eventId == null),
                    personalBest = data.int("personalBest") ?: 0,
                ),
            )
        } catch (e: IOException) {
            if (eventId != null) backend.refundCredit()
            if (e is ApiClient.ApiException && e.status >= 500) tracker.recordError(e)
            Result.failure(e)
        }
    }

    override suspend fun finishRound(ticket: RoundTicket, taps: List<Tap>): RoundOutcome {
        val localScore = GameRules.replayRound(ticket.seed, taps).score
        val body = buildJsonObject {
            put("roundId", ticket.roundId)
            put(
                "taps",
                buildJsonArray {
                    taps.forEach { tap -> add(buildJsonObject { put("t", tap.t); put("x", tap.x); put("y", tap.y) }) }
                },
            )
        }
        val data = try {
            api.request("POST", "/api/rounds/finish", body)
        } catch (e: ApiClient.ApiException) {
            // The server answered no (round expired or closed, event over, banned): retrying
            // won't help, so say so instead of offering to send it again.
            if (e.status >= 500) {
                tracker.recordError(e)
                return RoundOutcome.PendingUpload(localScore)
            }
            return RoundOutcome.NotCounted(localScore, e.reason)
        } catch (_: IOException) {
            // No connection: keep it on the phone and let the screen retry.
            return RoundOutcome.PendingUpload(localScore)
        }
        return when (data.string("status")) {
            "practice" -> RoundOutcome.Practice(data.int("score") ?: localScore)
            "rejected" -> RoundOutcome.Rejected(
                score = data.int("score") ?: localScore,
                strike = data.int("strike") ?: 1,
                maxStrikes = data.int("maxStrikes") ?: 3,
            )
            else -> RoundOutcome.Accepted(
                score = data.int("score") ?: 0,
                previousBest = data.int("previousBest") ?: 0,
                rank = data.int("rank") ?: 0,
                rankChange = data.int("rankChange") ?: 0,
                pointsToNextRank = data.int("pointsToNextRank"),
                // The server already replayed and stored the round.
                verifying = false,
                total = data.int("total") ?: 0,
            )
        }
    }

    override suspend fun showRewardedAd(onShowing: () -> Unit): AdResult = backend.showRewardedAd(onShowing) // the mock grants the credit

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
}
