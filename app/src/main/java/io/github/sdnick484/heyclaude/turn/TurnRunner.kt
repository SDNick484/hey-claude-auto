package io.github.sdnick484.heyclaude.turn

import android.os.SystemClock
import android.util.Log
import io.github.sdnick484.heyclaude.conversation.ConversationStore
import io.github.sdnick484.heyclaude.relay.FailureKind
import io.github.sdnick484.heyclaude.relay.RelayApi
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.relay.TurnRequest
import io.github.sdnick484.heyclaude.settings.Settings
import io.github.sdnick484.heyclaude.speech.Spoken
import java.util.UUID

/**
 * One turn: what the driver said goes to the relay, and what comes back (or a line saying why
 * nothing did) is added to the conversation. Blocks for as long as the relay takes.
 *
 * Nothing said and nothing replied is ever logged; the log line is outcome and duration only.
 */
class TurnRunner(
    private val settings: () -> Settings?,
    private val conversation: ConversationStore,
    private val relay: (Settings) -> RelayApi,
    private val newTurnId: () -> String = { UUID.randomUUID().toString() },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    /** Returns the line that was added from Claude. */
    fun run(text: String): String {
        val started = SystemClock.elapsedRealtime()
        if (text.isBlank()) {
            conversation.addFromClaude(Spoken.DIDNT_CATCH)
            return Spoken.DIDNT_CATCH
        }
        val secret = conversation.expectsSecret()
        conversation.addFromUser(text, secret)
        val outcome = try {
            val current = settings()
            if (current == null) {
                TurnOutcome.Failure(FailureKind.NOT_CONFIGURED)
            } else {
                send(relay(current), TurnRequest(newTurnId(), text, conversation.conversationId(), secret))
            }
        } catch (e: Exception) {
            // Never let a fault end the turn in silence. Log the kind only: a message can hold a secret.
            Log.w(TAG, "turn crashed ${e.javaClass.simpleName}")
            null
        }
        val line = when (outcome) {
            is TurnOutcome.Reply -> {
                conversation.onReply(outcome.conversationId, outcome.expectSecret)
                outcome.reply
            }
            // A failure leaves a pending passphrase pending: the relay may never have seen the attempt.
            is TurnOutcome.Failure -> Spoken.forFailure(outcome)
            null -> Spoken.APP_FAULT
        }
        conversation.addFromClaude(line)
        if (outcome != null) log(outcome, SystemClock.elapsedRealtime() - started)
        return line
    }

    /**
     * Sends the turn, and once more after [RETRY_PAUSE_MS] if the connection was never made. The
     * same turn id makes the retry safe. A timeout is not retried: the relay may still be running it.
     */
    private fun send(api: RelayApi, request: TurnRequest): TurnOutcome {
        val first = api.turn(request)
        if (first !is TurnOutcome.Failure || first.kind != FailureKind.CONNECT) return first
        pause(RETRY_PAUSE_MS)
        return api.turn(request)
    }

    /** Ends the current conversation on the relay, if there is one, and starts afresh here. */
    fun newConversation() {
        val id = conversation.conversationId()
        val current = settings()
        if (id != null && current != null) relay(current).endConversation(id)
        conversation.reset()
    }

    private fun log(outcome: TurnOutcome, millis: Long) {
        val what = when (outcome) {
            is TurnOutcome.Reply -> "turn ok"
            is TurnOutcome.Failure -> "turn failed ${outcome.kind} ${outcome.code ?: "-"}"
        }
        Log.i(TAG, "$what ${millis}ms")
    }

    companion object {
        const val TAG = "HeyClaude"
        const val RETRY_PAUSE_MS = 2_000L
    }
}
