package com.soymeksika.app.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.soymeksika.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Calls the Next.js API (apps/web/src/app/api) with the signed-in player's Firebase ID token. */
class ApiClient(private val baseUrl: String = BuildConfig.API_BASE_URL) {

    /** A non-2xx answer from the API; [reason] is the server's `error` code (e.g. "event-not-live"). */
    class ApiException(val status: Int, val reason: String) : IOException("API $status: $reason")

    /** Sends JSON; retries once with a fresh token on 401. Network problems throw [IOException]. */
    suspend fun request(method: String, path: String, body: JsonObject? = null): JsonObject {
        val user = FirebaseAuth.getInstance().currentUser ?: throw ApiException(401, "unauthenticated")
        var token = user.getIdToken(false).await().token.orEmpty()
        repeat(2) { attempt ->
            val (status, text) = withContext(Dispatchers.IO) { send(method, path, body, token) }
            when {
                status in 200..299 -> return if (text.isBlank()) JsonObject(emptyMap()) else Json.parseToJsonElement(text).jsonObject
                status == 401 && attempt == 0 -> token = user.getIdToken(true).await().token.orEmpty()
                else -> throw ApiException(status, errorReason(text))
            }
        }
        throw ApiException(401, "unauthenticated")
    }

    private fun send(method: String, path: String, body: JsonObject?, token: String): Pair<Int, String> {
        val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            return status to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    private fun errorReason(text: String): String =
        runCatching { Json.parseToJsonElement(text).jsonObject.string("error") }.getOrNull() ?: "http-error"
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
