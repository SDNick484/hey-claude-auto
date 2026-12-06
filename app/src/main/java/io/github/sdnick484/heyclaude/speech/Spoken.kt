package io.github.sdnick484.heyclaude.speech

import io.github.sdnick484.heyclaude.relay.FailureKind
import io.github.sdnick484.heyclaude.relay.TurnOutcome

/**
 * Every line the app itself says. A turn never ends in silence: when the relay gives no answer,
 * one of these is posted as Claude's message. The relay's own spoken line always wins.
 */
object Spoken {
    const val NOT_CONFIGURED = "Hey Claude isn't set up yet. Open the app on your phone and add the relay."
    const val CANT_REACH = "I couldn't reach the relay. Check the phone's connection and try again."
    const val TOO_SLOW = "The relay took too long to answer. Try again in a moment."
    const val REJECTED = "The relay didn't accept this phone's credentials. Check the settings on the phone."
    const val RELAY_FAULT = "Something went wrong at the relay. Try again in a moment."
    const val UNREADABLE = "The relay sent an answer I couldn't read."
    const val DIDNT_CATCH = "I didn't catch that."
    const val APP_FAULT = "Something went wrong on the phone. Try again in a moment."

    fun forFailure(f: TurnOutcome.Failure): String = f.spoken ?: when (f.kind) {
        FailureKind.NOT_CONFIGURED -> NOT_CONFIGURED
        FailureKind.CONNECT -> CANT_REACH
        FailureKind.TIMEOUT -> TOO_SLOW
        FailureKind.ACCESS_REJECTED -> REJECTED
        FailureKind.RELAY_ERROR -> RELAY_FAULT
        FailureKind.UNREADABLE -> UNREADABLE
    }
}
