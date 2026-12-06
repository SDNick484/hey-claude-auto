package io.github.sdnick484.heyclaude.notify

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import io.github.sdnick484.heyclaude.EXAMPLE_SETTINGS
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.settings.AppSettings
import io.github.sdnick484.heyclaude.settings.SecretBox
import io.github.sdnick484.heyclaude.turn.Turns
import io.github.sdnick484.heyclaude.useFakeRelay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BootReceiverTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val boot = Intent(Intent.ACTION_BOOT_COMPLETED)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        useFakeRelay(FakeRelay())
        Turns.conversation(app).reset()
        AppSettings.boxFactory = {
            object : SecretBox {
                override fun seal(plain: ByteArray) = plain.reversedArray()
                override fun open(sealed: ByteArray) = sealed.reversedArray()
            }
        }
        AppSettings.store(app).clear()
    }

    @After
    fun tearDown() {
        AppSettings.boxFactory = AppSettings.KEYSTORE
    }

    @Test
    fun `boot with settings posts the standing message`() {
        AppSettings.store(app).save(EXAMPLE_SETTINGS)
        val registered = app.packageManager.queryBroadcastReceivers(boot.setPackage(app.packageName), 0)
        assertEquals(BootReceiver::class.java.name, registered.single().activityInfo.name)

        BootReceiver().onReceive(app, boot)

        assertTrue(Notifier.isShowing(app))
        assertEquals("claude_quiet", manager.activeNotifications.single().notification.channelId)
    }

    @Test
    fun `an app update posts the standing message`() {
        AppSettings.store(app).save(EXAMPLE_SETTINGS)
        val replaced = Intent(Intent.ACTION_MY_PACKAGE_REPLACED).setPackage(app.packageName)
        val registered = app.packageManager.queryBroadcastReceivers(replaced, 0)
        assertEquals(BootReceiver::class.java.name, registered.single().activityInfo.name)

        BootReceiver().onReceive(app, replaced)

        assertTrue(Notifier.isShowing(app))
    }

    @Test
    fun `boot without settings posts nothing`() {
        BootReceiver().onReceive(app, boot)

        assertEquals(0, manager.activeNotifications.size)
    }
}
