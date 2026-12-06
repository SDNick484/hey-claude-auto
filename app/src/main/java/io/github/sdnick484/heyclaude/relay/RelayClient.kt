package io.github.sdnick484.heyclaude.relay

import android.net.Uri
import io.github.sdnick484.heyclaude.settings.Settings
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import org.json.JSONException
import org.json.JSONObject

/**
 * HTTP to the relay, and nothing else. Every request carries the phone's Access service token.
 * Redirects are never followed: Access answers a token it refuses with a 302 to its login page.
 */
class RelayClient(
    private val settings: Settings,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 65_000,
) : RelayApi {

    override fun turn(request: TurnRequest): TurnOutcome {
        val body = JSONObject().apply {
            put("turn_id", request.turnId)
            put("text", request.text)
            request.conversationId?.let { put("conversation_id", it) }
            put("client", CLIENT)
            put("secret", request.secret)
        }
        val response = when (val sent = post("/v1/turn", body.toString())) {
            is Sent.Answered -> sent
            Sent.NotConnected -> return TurnOutcome.Failure(FailureKind.CONNECT)
            Sent.TimedOut -> return TurnOutcome.Failure(FailureKind.TIMEOUT)
        }
        return when (response.status) {
            in 200..299 -> readReply(response.body)
            in 300..399 -> TurnOutcome.Failure(FailureKind.ACCESS_REJECTED)
            else -> readError(response.status, response.body)
        }
    }

    override fun endConversation(id: String): Boolean {
        val sent = post("/v1/conversations/${Uri.encode(id)}/end", null)
        return sent is Sent.Answered && sent.status in 200..299
    }

    private fun readReply(body: String): TurnOutcome {
        val json = parse(body) ?: return TurnOutcome.Failure(FailureKind.UNREADABLE)
        val conversationId = json.opt("conversation_id") as? String
        val reply = json.opt("reply") as? String
        if (conversationId == null || reply == null) return TurnOutcome.Failure(FailureKind.UNREADABLE)
        return TurnOutcome.Reply(conversationId, reply, json.optBoolean("expect_secret", false))
    }

    private fun readError(status: Int, body: String): TurnOutcome {
        val error = parse(body)?.optJSONObject("error")
        val code = error?.opt("code") as? String
        if (code != null) {
            val spoken = (error.opt("spoken") as? String)?.takeIf { it.isNotBlank() }
            return TurnOutcome.Failure(FailureKind.RELAY_ERROR, code, spoken)
        }
        // Not the relay's JSON: Access refusing the token, or Cloudflare answering for a relay that is down.
        return if (status == 401 || status == 403) {
            TurnOutcome.Failure(FailureKind.ACCESS_REJECTED)
        } else {
            TurnOutcome.Failure(FailureKind.CONNECT)
        }
    }

    private fun parse(body: String): JSONObject? =
        try {
            JSONObject(body)
        } catch (_: JSONException) {
            null
        }

    private sealed interface Sent {
        data class Answered(val status: Int, val body: String) : Sent

        /**
         * No answer was read: nothing reached the relay, or the connection broke before its answer.
         * Retrying with the same turn id is safe; the relay answers a repeated id from its record.
         */
        data object NotConnected : Sent

        /** The request went out and no answer came in time. The turn may still be running. */
        data object TimedOut : Sent
    }

    private fun post(path: String, json: String?): Sent {
        val connection = try {
            URL(settings.relayUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return Sent.NotConnected
        }
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            try {
                connection.setRequestProperty("CF-Access-Client-Id", settings.clientId)
                connection.setRequestProperty("CF-Access-Client-Secret", settings.clientSecret)
            } catch (_: IllegalArgumentException) {
                // A character no header may carry. The exception's message would hold the token: drop it.
                return Sent.NotConnected
            }
            connection.setRequestProperty("Accept", "application/json")
            val bytes = (json ?: "").toByteArray(Charsets.UTF_8)
            if (json != null) connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(bytes.size)
            try {
                connection.connect()
            } catch (_: IOException) {
                return Sent.NotConnected
            }
            return try {
                connection.outputStream.use { it.write(bytes) }
                val status = connection.responseCode
                val stream = if (status >= 400) connection.errorStream else connection.inputStream
                Sent.Answered(status, stream?.let(::readCapped) ?: "")
            } catch (_: SocketTimeoutException) {
                Sent.TimedOut
            } catch (_: IOException) {
                Sent.NotConnected
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readCapped(stream: InputStream): String =
        stream.use { String(it.readNBytes(MAX_BODY_BYTES), Charsets.UTF_8) }

    companion object {
        const val CLIENT = "android-auto"

        /** A reply meant to be read aloud is short; anything this large is not the relay's. */
        private const val MAX_BODY_BYTES = 256 * 1024
    }
}
