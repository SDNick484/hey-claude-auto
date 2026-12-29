package io.github.sdnick484.heyclaude.turn

import android.app.Application
import android.content.Context
import io.github.sdnick484.heyclaude.EXAMPLE_SETTINGS
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.conversation.ConversationStore
import io.github.sdnick484.heyclaude.relay.FailureKind
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.runStartedServices
import io.github.sdnick484.heyclaude.speech.Spoken
import io.github.sdnick484.heyclaude.useFakeRelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TurnRunnerTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val relay = FakeRelay()
    private lateinit var conversation: ConversationStore
    private lateinit var runner: TurnRunner
    private val pauses = mutableListOf<Long>()

    @Before
    fun setUp() {
        conversation = ConversationStore(app.getSharedPreferences("runner-test", Context.MODE_PRIVATE))
        conversation.reset()
        runner = TurnRunner({ EXAMPLE_SETTINGS }, conversation, { relay }, pause = { pauses += it })
    }

    private fun texts() = conversation.snapshot().map { it.text }

    @Test
    fun `a dictated turn is sent and the reply is added`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))

        assertEquals("Four.", runner.run("two plus two"))

        val sent = relay.requests.single()
        assertEquals("two plus two", sent.text)
        assertNull(sent.conversationId)
        assertFalse(sent.secret)
        assertEquals(listOf("What do you need?", "two plus two", "Four."), texts())
        assertEquals("c1", conversation.conversationId())
    }

    @Test
    fun `the next turn carries the conversation id`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false), TurnOutcome.Reply("c1", "Eight.", false))

        runner.run("two plus two")
        runner.run("and doubled")

        assertEquals("c1", relay.requests[1].conversationId)
    }

    @Test
    fun `a new id from the relay replaces the old one`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false), TurnOutcome.Reply("c2", "Hello again.", false))

        runner.run("two plus two")
        runner.run("hello")

        assertEquals("c2", conversation.conversationId())
    }

    @Test
    fun `after expect secret the next turn is secret and never shown`() {
        relay.answer(TurnOutcome.Reply("c1", "Say your passphrase.", true), TurnOutcome.Reply("c1", "Done.", false))

        runner.run("open the garage")
        runner.run("open sesame")

        assertEquals(true, relay.requests[1].secret)
        assertFalse(texts().contains("open sesame"))
        assertEquals("(passphrase)", conversation.snapshot()[3].text)
        assertFalse(conversation.expectsSecret())
    }

    @Test
    fun `a suggested reply emoji is sent as is`() {
        relay.answer(TurnOutcome.Reply("c1", "Sorry to hear that.", false))

        assertEquals("Sorry to hear that.", runner.run("😟"))
        assertEquals("😟", relay.requests.single().text)
    }

    @Test
    fun `new conversation ends the old one on the relay`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        runner.run("two plus two")

        runner.newConversation()

        assertEquals(listOf("c1"), relay.ended)
        assertNull(conversation.conversationId())
        assertEquals(listOf("What do you need?"), texts())
    }

    @Test
    fun `not configured speaks and sends nothing`() {
        val unconfigured = TurnRunner({ null }, conversation, { relay })

        assertEquals(Spoken.NOT_CONFIGURED, unconfigured.run("hello"))
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun `blank dictation sends nothing`() {
        assertEquals(Spoken.DIDNT_CATCH, runner.run("  "))
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun `a connect failure is retried once with the same turn id`() {
        relay.answer(TurnOutcome.Failure(FailureKind.CONNECT), TurnOutcome.Reply("c1", "Four.", false))

        assertEquals("Four.", runner.run("two plus two"))
        assertEquals(2, relay.requests.size)
        assertEquals(relay.requests[0].turnId, relay.requests[1].turnId)
        assertEquals(listOf(2_000L), pauses)
    }

    @Test
    fun `a second connect failure is spoken`() {
        relay.answer(TurnOutcome.Failure(FailureKind.CONNECT), TurnOutcome.Failure(FailureKind.CONNECT))

        assertEquals(Spoken.CANT_REACH, runner.run("two plus two"))
        assertEquals(2, relay.requests.size)
    }

    @Test
    fun `a read timeout is not retried`() {
        relay.answer(TurnOutcome.Failure(FailureKind.TIMEOUT))

        assertEquals(Spoken.TOO_SLOW, runner.run("two plus two"))
        assertEquals(1, relay.requests.size)
    }

    @Test
    fun `a failure keeps the conversation id`() {
        relay.answer(
            TurnOutcome.Reply("c1", "Four.", false),
            TurnOutcome.Failure(FailureKind.RELAY_ERROR, "upstream_error", "I couldn't reach Claude just now."),
        )

        runner.run("two plus two")
        assertEquals("I couldn't reach Claude just now.", runner.run("and doubled"))

        assertEquals("c1", conversation.conversationId())
    }

    @Test
    fun `a failed secret turn still never shows the secret`() {
        relay.answer(
            TurnOutcome.Reply("c1", "Say your passphrase.", true),
            TurnOutcome.Failure(FailureKind.CONNECT),
            TurnOutcome.Failure(FailureKind.CONNECT),
        )

        runner.run("open the garage")
        runner.run("open sesame")

        assertFalse(texts().contains("open sesame"))
        assertTrue("the relay never saw it, so the next turn is still the attempt", conversation.expectsSecret())
    }

    @Test
    fun `a second try of the passphrase after a failure is still secret`() {
        relay.answer(
            TurnOutcome.Reply("c1", "Say your passphrase.", true),
            TurnOutcome.Failure(FailureKind.CONNECT),
            TurnOutcome.Failure(FailureKind.CONNECT),
            TurnOutcome.Reply("c1", "Done.", false),
        )

        runner.run("open the garage")
        runner.run("open sesame")
        runner.run("open sesame")

        assertEquals(true, relay.requests[3].secret)
        assertFalse(texts().contains("open sesame"))
        assertFalse(conversation.expectsSecret())
    }

    @Test
    fun `a crash inside a turn still ends in a spoken line`() {
        val crashing = TurnRunner({ EXAMPLE_SETTINGS }, conversation, { throw IllegalStateException("boom") })

        assertEquals(Spoken.APP_FAULT, crashing.run("two plus two"))
        assertEquals(Spoken.APP_FAULT, texts().last())
    }

    @Test
    fun `new conversation resets before asking the relay to end the old one`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        runner.run("two plus two")
        var seenByRelay: List<String>? = null
        val watching = object : io.github.sdnick484.heyclaude.relay.RelayApi by relay {
            override fun endConversation(id: String): Boolean {
                seenByRelay = texts()
                return true
            }
        }

        TurnRunner({ EXAMPLE_SETTINGS }, conversation, { watching }).newConversation()

        assertEquals(listOf("What do you need?"), seenByRelay)
    }

    @Test
    fun `a relay fault while ending a conversation is not fatal`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        runner.run("two plus two")
        val failing = object : io.github.sdnick484.heyclaude.relay.RelayApi by relay {
            override fun endConversation(id: String): Boolean = throw IllegalStateException("boom")
        }

        TurnRunner({ EXAMPLE_SETTINGS }, conversation, { failing }).newConversation()

        assertNull(conversation.conversationId())
        assertEquals(listOf("What do you need?"), texts())
    }

    @Test
    fun `turns run one at a time in the order heard`() {
        val shared = FakeRelay().answer(TurnOutcome.Reply("c1", "One.", false), TurnOutcome.Reply("c1", "Two.", false))
        useFakeRelay(shared)

        TurnService.start(app, "one")
        TurnService.start(app, "two")
        runStartedServices(app)

        assertEquals(listOf("one", "two"), shared.requests.map { it.text })
        assertNotEquals(shared.requests[0].turnId, shared.requests[1].turnId)
        assertEquals("c1", shared.requests[1].conversationId)
    }
}
