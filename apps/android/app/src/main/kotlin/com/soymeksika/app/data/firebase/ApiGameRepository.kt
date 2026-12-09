package com.soymeksika.app.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.soymeksika.app.BuildConfig
import com.soymeksika.app.analytics.Tracker
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.NoPlaysLeftException
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.game.GameRules
import com.soymeksika.game.Tap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Rounds scored by the Next.js API on Vercel (apps/web/src/app/api/rounds): `start` hands out
 * the seed, `finish` replays the raw taps on the server, adds the round's points to the player's
 * event total and returns the rank. The phone never sends a score.
 *
 * The ad gate (first official round free, then one rewarded ad per round) is enforced on the
 * phone until AdMob server-side verification exists; ads themselves are still the mock.
 */
class ApiGameRepository(
    private val backend: MockBackend,
    private val tracker: Tracker,
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : GameRepository {

    /** A non-2xx answer from the API; [reason] is the server's `error` code (e.g. "event-not-live"). */
    class ApiException(val status: Int, val reason: String) : IOException("API $status: $reason")

    override suspend fun startRound(eventId: String?): Result<RoundTicket> {
        // Credits live in the mock backend so Home's "Jugar · ver anuncio" label stays in sync.
        if (eventId != null && !backend.takeCredit()) return Result.failure(NoPlaysLeftException())
        return try {
            val data = post("/api/rounds/start", buildJsonObject { put("eventId", eventId) })
            Result.success(
                RoundTicket(
                    roundId = data.string("roundId")!!,
                    seed = data.string("seed")!!,
                    eventId = data.string("eventId"),
                    eventName = data.string("eventName"),
                    practice = data["practice"]?.jsonPrimitive?.booleanOrNull ?: (eventId == null),
                    personalBest = data.int("personalBest") ?: 0,
                ),
            )
        } catch (e: IOException) {
            if (eventId != null) backend.refundCredit()
            if (e is ApiException && e.status >= 500) tracker.recordError(e)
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
            post("/api/rounds/finish", body)
        } catch (e: ApiException) {
            // Already finished, expired or not found: retrying won't help.
            tracker.recordError(e)
            throw IllegalStateException("finish failed: ${e.reason}", e)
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

    /** POSTs JSON with the player's Firebase ID token; retries once with a fresh token on 401. */
    private suspend fun post(path: String, body: JsonObject): JsonObject {
        val user = FirebaseAuth.getInstance().currentUser ?: throw ApiException(401, "unauthenticated")
        var token = user.getIdToken(false).await().token.orEmpty()
        repeat(2) { attempt ->
            val (status, text) = withContext(Dispatchers.IO) { send(path, body, token) }
            when {
                status in 200..299 -> return Json.parseToJsonElement(text).jsonObject
                status == 401 && attempt == 0 -> token = user.getIdToken(true).await().token.orEmpty()
                else -> throw ApiException(status, errorReason(text))
            }
        }
        throw ApiException(401, "unauthenticated")
    }

    private fun send(path: String, body: JsonObject, token: String): Pair<Int, String> {
        val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            return status to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    private fun errorReason(text: String): String =
        runCatching { Json.parseToJsonElement(text).jsonObject.string("error") }.getOrNull() ?: "http-error"

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
}
