package io.github.sdnick484.heyclaude.turn

import android.os.SystemClock
import android.util.Log
import io.github.sdnick484.heyclaude.conversation.ConversationStore
import io.github.sdnick484.heyclaude.relay.FailureKind
import io.github.sdnick484.heyclaude.relay.RelayApi
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.relay.TurnRequest
import io.github.sdnick484.heyclaude.settings.Settings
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
) {
    /** Returns the line that was added from Claude. */
    fun run(text: String): String {
        val started = SystemClock.elapsedRealtime()
        val secret = conversation.expectsSecret()
        conversation.addFromUser(text, secret)
        val current = settings()
        val outcome = if (current == null) {
            TurnOutcome.Failure(FailureKind.NOT_CONFIGURED)
        } else {
            relay(current).turn(TurnRequest(newTurnId(), text, conversation.conversationId(), secret))
        }
        val line = when (outcome) {
            is TurnOutcome.Reply -> {
                conversation.onReply(outcome.conversationId, outcome.expectSecret)
                outcome.reply
            }
            is TurnOutcome.Failure -> {
                if (secret) conversation.clearSecret()
                outcome.spoken ?: "Something went wrong."
            }
        }
        conversation.addFromClaude(line)
        log(outcome, SystemClock.elapsedRealtime() - started)
        return line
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
    }
}
