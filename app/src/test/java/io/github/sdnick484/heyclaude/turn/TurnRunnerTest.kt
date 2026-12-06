package io.github.sdnick484.heyclaude.turn

import android.app.Application
import android.content.Context
import io.github.sdnick484.heyclaude.EXAMPLE_SETTINGS
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.conversation.ConversationStore
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.runStartedServices
import io.github.sdnick484.heyclaude.useFakeRelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Before
    fun setUp() {
        conversation = ConversationStore(app.getSharedPreferences("runner-test", Context.MODE_PRIVATE))
        conversation.reset()
        runner = TurnRunner({ EXAMPLE_SETTINGS }, conversation, { relay })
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
