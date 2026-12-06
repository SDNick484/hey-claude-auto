package io.github.sdnick484.heyclaude.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.runStartedServices
import io.github.sdnick484.heyclaude.turn.Turns
import io.github.sdnick484.heyclaude.useFakeRelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Guards what Android Auto checks before it treats a notification as a message it can read out
 * and reply to, carried over from the M0 spike, and the reply path through the relay.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifierTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val relay = FakeRelay().answer(TurnOutcome.Reply("c1", "Four.", false))

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        useFakeRelay(relay)
        Turns.conversation(app).reset()
    }

    @Test
    fun `a fresh conversation is a messaging notification Android Auto accepts`() {
        Notifier.post(app, alert = true)

        val posted = claudeNotification()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted)!!
        assertEquals("Claude", style.conversationTitle)
        assertFalse(style.isGroupConversation)
        assertEquals(listOf("What do you need?"), style.messages.map { it.text.toString() })
        assertEquals("Claude", style.messages.single().person?.name)

        val reply = NotificationCompat.getAction(posted, 0)!!
        assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_REPLY, reply.semanticAction)
        assertFalse(reply.showsUserInterface)
        assertEquals(1, reply.remoteInputs!!.size)

        val markAsRead = NotificationCompat.getInvisibleActions(posted).single()
        assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ, markAsRead.semanticAction)
        assertFalse(markAsRead.showsUserInterface)
    }

    @Test
    fun `a reply sent through the notification is answered by the relay as a new message`() {
        Notifier.post(app, alert = true)

        sendReply(claudeNotification(), "two plus two")
        shadowOf(Looper.getMainLooper()).idle()
        runStartedServices(app)

        assertEquals("two plus two", relay.requests.single().text)
        val posted = claudeNotification()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted)!!
        assertEquals(listOf("Four."), style.messages.map { it.text.toString() })
        assertEquals(0, posted.flags and Notification.FLAG_ONLY_ALERT_ONCE)
        assertEquals("claude_loud", posted.channelId)
    }

    @Test
    fun `marking as read leaves the message in place to be replied to`() {
        Notifier.post(app, alert = true)

        NotificationCompat.getInvisibleActions(claudeNotification()).single().actionIntent!!.send()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(Turns.conversation(app).snapshot().all { it.read })
        assertEquals(1, manager.activeNotifications.count { it.id == Notifier.NOTIFICATION_ID })
    }

    private fun claudeNotification(): Notification =
        manager.activeNotifications.single { it.id == Notifier.NOTIFICATION_ID }.notification

    /** Fires the reply action the way the system does once it has the driver's words. */
    private fun sendReply(notification: Notification, text: String) {
        val reply = NotificationCompat.getAction(notification, 0)!!
        val fillIn = Intent()
        RemoteInput.addResultsToIntent(
            reply.remoteInputs!!,
            fillIn,
            Bundle().apply { putCharSequence(Notifier.KEY_REPLY_TEXT, text) },
        )
        reply.actionIntent!!.send(app, 0, fillIn)
    }
}
