package io.github.sdnick484.heyclaude.speech

import io.github.sdnick484.heyclaude.relay.FailureKind
import io.github.sdnick484.heyclaude.relay.TurnOutcome.Failure
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTest {
    @Test
    fun `the relay's spoken line wins`() {
        assertEquals(
            "I'm getting too many requests. Give me a minute.",
            Spoken.forFailure(Failure(FailureKind.RELAY_ERROR, "rate_limited", "I'm getting too many requests. Give me a minute.")),
        )
    }

    @Test
    fun `each kind has its line`() {
        assertEquals(
            "Hey Claude isn't set up yet. Open the app on your phone and add the relay.",
            Spoken.forFailure(Failure(FailureKind.NOT_CONFIGURED)),
        )
        assertEquals(
            "I couldn't reach the relay. Check the phone's connection and try again.",
            Spoken.forFailure(Failure(FailureKind.CONNECT)),
        )
        assertEquals(
            "The relay took too long to answer. Try again in a moment.",
            Spoken.forFailure(Failure(FailureKind.TIMEOUT)),
        )
        assertEquals(
            "The relay didn't accept this phone's credentials. Check the settings on the phone.",
            Spoken.forFailure(Failure(FailureKind.ACCESS_REJECTED)),
        )
        assertEquals(
            "Something went wrong at the relay. Try again in a moment.",
            Spoken.forFailure(Failure(FailureKind.RELAY_ERROR, "internal", null)),
        )
        assertEquals(
            "The relay sent an answer I couldn't read.",
            Spoken.forFailure(Failure(FailureKind.UNREADABLE)),
        )
        assertEquals("I didn't catch that.", Spoken.DIDNT_CATCH)
        assertEquals("Something went wrong on the phone. Try again in a moment.", Spoken.APP_FAULT)
    }
}
