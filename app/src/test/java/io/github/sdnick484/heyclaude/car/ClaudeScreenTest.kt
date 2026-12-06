package io.github.sdnick484.heyclaude.car

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.os.Looper
import androidx.car.app.OnDoneCallback
import androidx.car.app.messaging.model.ConversationItem
import androidx.car.app.model.ListTemplate
import androidx.car.app.testing.ScreenController
import androidx.car.app.testing.TestCarContext
import androidx.lifecycle.Lifecycle
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.notify.Notifier
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.relay.TurnRequest
import io.github.sdnick484.heyclaude.runStartedServices
import io.github.sdnick484.heyclaude.turn.TurnService
import io.github.sdnick484.heyclaude.turn.Turns
import io.github.sdnick484.heyclaude.useFakeRelay
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The car screen cannot run without a head unit, so this proves the template builds without the
 * library rejecting it, and that its callbacks reach the turn loop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClaudeScreenTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val screen by lazy { ClaudeScreen(TestCarContext.createCarContext(app)) }
    private val ignored = object : OnDoneCallback {}
    private lateinit var relay: FakeRelay

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        relay = FakeRelay()
        useFakeRelay(relay)
        Turns.conversation(app).reset()
    }

    private fun template() = screen.onGetTemplate() as ListTemplate

    private fun conversationShown(): ConversationItem = template().singleList!!.items.single() as ConversationItem

    private fun texts() = conversationShown().messages.map { it.body.toString() }

    private fun say(text: String) {
        conversationShown().conversationCallbackDelegate.sendTextReply(text, ignored)
        runStartedServices(app)
    }

    private fun tapNewConversation() {
        template().header!!.endHeaderActions.single().onClickDelegate!!.sendClick(ignored)
    }

    @Test
    fun `the screen lists one conversation holding the seed message`() {
        val conversation = conversationShown()

        assertEquals("Claude", conversation.title.toString())
        assertEquals(listOf("What do you need?"), texts())
        assertEquals("Claude", conversation.messages.single().sender?.name)
        assertEquals("New conversation", template().header!!.endHeaderActions.single().title.toString())
    }

    @Test
    fun `a reply dictated on the car screen is answered and announced`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))

        say("two plus two")

        assertEquals(listOf("What do you need?", "two plus two", "Four."), texts())
        assertEquals(1, manager.activeNotifications.count { it.id == Notifier.NOTIFICATION_ID })
    }

    @Test
    fun `mark as read from the car screen marks every message read`() {
        conversationShown().conversationCallbackDelegate.sendMarkAsRead(ignored)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(conversationShown().messages.all { it.isRead })
    }

    @Test
    fun `a secret reply on the car screen shows the placeholder`() {
        relay.answer(TurnOutcome.Reply("c1", "Say your passphrase.", true), TurnOutcome.Reply("c1", "That didn't match.", false))

        say("open the garage")
        say("open sesame")

        assertTrue(texts().contains("(passphrase)"))
        assertFalse(texts().contains("open sesame"))
    }

    @Test
    fun `new conversation leaves the seed alone`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        say("two plus two")

        tapNewConversation()
        Turns.executor.submit {}.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("c1"), relay.ended)
        assertEquals(listOf("What do you need?"), texts())
    }

    @Test
    fun `new conversation refreshes the notification to the seed`() {
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        say("two plus two")

        tapNewConversation()
        Turns.executor.submit {}.get()
        shadowOf(Looper.getMainLooper()).idle()

        val posted = manager.activeNotifications.single { it.id == Notifier.NOTIFICATION_ID }.notification
        val style = androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted)!!
        assertEquals(listOf("What do you need?"), style.messages.map { it.text.toString() })
    }

    @Test
    fun `the screen redraws when the conversation changes and stops when destroyed`() {
        val controller = ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
        val before = controller.templatesReturned.size

        relay.answer(TurnOutcome.Reply("c1", "Four.", false))
        say("two plus two")
        shadowOf(Looper.getMainLooper()).idle()
        val afterTurn = controller.templatesReturned.size
        assertTrue("the answer redraws the screen", afterTurn > before)

        controller.moveToState(Lifecycle.State.DESTROYED)
        Turns.conversation(app).addFromClaude("Later.")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("a destroyed screen no longer listens", afterTurn, controller.templatesReturned.size)
    }

    @Test
    fun `new conversation runs after the turn in flight`() {
        val release = CountDownLatch(1)
        val slow = object : io.github.sdnick484.heyclaude.relay.RelayApi by relay {
            override fun turn(request: TurnRequest): TurnOutcome {
                release.await()
                return relay.turn(request)
            }
        }
        Turns.relayFactory = { slow }
        relay.answer(TurnOutcome.Reply("c1", "Four.", false))

        conversationShown().conversationCallbackDelegate.sendTextReply("two plus two", ignored)
        val intent = shadowOf(app).nextStartedService
        Robolectric.buildService(TurnService::class.java, intent).create().startCommand(0, 1)
        tapNewConversation()
        release.countDown()
        Turns.executor.submit {}.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("the old conversation is ended after its answer", listOf("c1"), relay.ended)
        assertEquals(listOf("What do you need?"), texts())
    }
}
