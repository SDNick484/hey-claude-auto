package io.github.sdnick484.heyclaude

import io.github.sdnick484.heyclaude.relay.RelayApi
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.relay.TurnRequest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingDeque

/** A relay that records what it was sent and answers from a queue (by default, "Four." on c1). */
class FakeRelay : RelayApi {
    val requests = CopyOnWriteArrayList<TurnRequest>()
    val ended = CopyOnWriteArrayList<String>()
    private val outcomes = LinkedBlockingDeque<TurnOutcome>()

    fun answer(vararg outcome: TurnOutcome) = apply { outcomes.addAll(outcome) }

    override fun turn(request: TurnRequest): TurnOutcome {
        requests += request
        return outcomes.pollFirst() ?: TurnOutcome.Reply("c1", "Four.", false)
    }

    override fun endConversation(id: String): Boolean {
        ended += id
        return true
    }
}
