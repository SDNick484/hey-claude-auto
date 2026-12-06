package io.github.sdnick484.heyclaude.relay

/** One turn as the relay's `POST /v1/turn` takes it. `client` is always "android-auto". */
data class TurnRequest(
    val turnId: String,
    val text: String,
    val conversationId: String?,
    val secret: Boolean,
)

sealed interface TurnOutcome {
    data class Reply(
        val conversationId: String,
        val reply: String,
        val expectSecret: Boolean,
    ) : TurnOutcome

    /** [code] and [spoken] are the relay's own, present only for [FailureKind.RELAY_ERROR]. */
    data class Failure(
        val kind: FailureKind,
        val code: String? = null,
        val spoken: String? = null,
    ) : TurnOutcome
}

enum class FailureKind {
    /** No relay URL or token on the phone yet. */
    NOT_CONFIGURED,

    /** The request never reached the relay, or Cloudflare answered for a relay that is down. */
    CONNECT,

    /** The relay took longer than the read timeout. It may still be running the turn. */
    TIMEOUT,

    /** Cloudflare Access refused the phone's service token before the relay saw anything. */
    ACCESS_REJECTED,

    /** The relay answered with its own error JSON. */
    RELAY_ERROR,

    /** A success status whose body is not the contract's. */
    UNREADABLE,
}
