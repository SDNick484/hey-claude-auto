package io.github.sdnick484.heyclaude.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import androidx.core.app.NotificationCompat
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.settings.AppSettings
import io.github.sdnick484.heyclaude.settings.SecretBox
import io.github.sdnick484.heyclaude.settings.SettingsActivity
import io.github.sdnick484.heyclaude.turn.Turns
import io.github.sdnick484.heyclaude.useFakeRelay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Branch N: Claude's message is the only way into the conversation from the car, so it is always there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StandingMessageTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        useFakeRelay(FakeRelay())
        Turns.conversation(app).reset()
        // Robolectric has no Keystore; seal with a reversible stand-in.
        AppSettings.boxFactory = {
            object : SecretBox {
                override fun seal(plain: ByteArray) = plain.reversedArray()
                override fun open(sealed: ByteArray) = sealed.reversedArray()
            }
        }
    }

    @After
    fun tearDown() {
        AppSettings.boxFactory = AppSettings.KEYSTORE
    }

    private fun claude(): Notification =
        manager.activeNotifications.single { it.id == Notifier.NOTIFICATION_ID }.notification

    private fun messages(n: Notification) =
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)!!.messages.map { it.text.toString() }

    @Test
    fun `saving settings posts the standing message`() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fields = activity.window.decorView.all<EditText>()
        fields[0].setText("https://relay.example.com")
        fields[1].setText("phone-id.access")
        fields[2].setText("phone-secret")

        activity.window.decorView.all<Button>().single { it.text == "Save" }.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf("What do you need?"), messages(claude()))
    }

    @Test
    fun `opening the app with settings saved posts the standing message`() {
        AppSettings.store(app).save(io.github.sdnick484.heyclaude.EXAMPLE_SETTINGS)

        Robolectric.buildActivity(SettingsActivity::class.java).setup()

        assertEquals(listOf("What do you need?"), messages(claude()))
    }

    @Test
    fun `the standing message is quiet`() {
        StandingMessage.post(app)

        val posted = claude()
        assertEquals("claude_quiet", posted.channelId)
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel("claude_quiet").importance)
        assertNotEquals(0, posted.flags and Notification.FLAG_ONLY_ALERT_ONCE)
    }

    @Test
    fun `posting while a message is showing changes nothing`() {
        Turns.conversation(app).addFromClaude("Four.")
        Notifier.post(app, alert = true)

        StandingMessage.post(app)

        assertEquals("claude_loud", claude().channelId)
        assertEquals(listOf("What do you need?", "Four."), messages(claude()))
    }

    @Test
    fun `swiping the message away posts it again quietly`() {
        Turns.conversation(app).addFromClaude("Four.")
        Notifier.post(app, alert = true)
        val deleteIntent = claude().deleteIntent!!

        manager.cancel(Notifier.NOTIFICATION_ID)
        deleteIntent.send()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("claude_quiet", claude().channelId)
        assertEquals(listOf("What do you need?", "Four."), messages(claude()))
    }

    private inline fun <reified T : View> View.all(): List<T> = descendants(this).filterIsInstance<T>()

    private fun descendants(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) } else emptyList()
}
