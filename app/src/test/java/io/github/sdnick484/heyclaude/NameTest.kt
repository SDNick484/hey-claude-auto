package io.github.sdnick484.heyclaude

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import io.github.sdnick484.heyclaude.notify.Notifier
import io.github.sdnick484.heyclaude.turn.Turns
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The app is Hey Claude; the one it talks to is Claude. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NameTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `the app is called Hey Claude and the conversation Claude`() {
        assertEquals("Hey Claude", app.packageManager.getApplicationLabel(app.applicationInfo).toString())

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        useFakeRelay(FakeRelay())
        Turns.conversation(app).reset()
        Notifier.post(app, alert = true)

        val posted = app.getSystemService(NotificationManager::class.java)
            .activeNotifications.single { it.id == Notifier.NOTIFICATION_ID }.notification
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted)!!
        assertEquals("Claude", style.conversationTitle)
        assertEquals("Claude", style.messages.single().person?.name)
    }
}
