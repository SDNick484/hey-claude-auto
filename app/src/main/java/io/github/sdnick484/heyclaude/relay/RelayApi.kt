package io.github.sdnick484.heyclaude.relay

/** What the rest of the app needs from the relay. Both calls block: never call them on the main thread. */
interface RelayApi {
    fun turn(request: TurnRequest): TurnOutcome

    /** Asks the relay to forget a conversation. True when it answered with a success status. */
    fun endConversation(id: String): Boolean
}
