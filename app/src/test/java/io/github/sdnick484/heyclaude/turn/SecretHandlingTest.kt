package io.github.sdnick484.heyclaude.turn

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.os.Bundle
import io.github.sdnick484.heyclaude.FakeRelay
import io.github.sdnick484.heyclaude.notify.Notifier
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.runStartedServices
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
import org.robolectric.shadows.ShadowLog

/**
 * The passphrase is never shown, logged or carried anywhere it could leak, and nothing else the
 * driver says or hears is logged either (Global Constraints).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecretHandlingTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val relay = FakeRelay().answer(
        TurnOutcome.Reply("c1", "Say your passphrase.", true),
        TurnOutcome.Reply("c1", "Done, the garage is opening.", false),
    )

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        useFakeRelay(relay)
        Turns.conversation(app).reset()
        ShadowLog.clear()
    }

    private fun askThenSayPassphrase() {
        TurnService.start(app, "open the garage")
        runStartedServices(app)
        TurnService.start(app, PASSPHRASE)
        runStartedServices(app)
        assertEquals(true, relay.requests.last().secret)
    }

    @Test
    fun `nothing dictated reaches logcat`() {
        askThenSayPassphrase()

        val logged = ShadowLog.getLogs().joinToString("\n") { "${it.tag} ${it.msg} ${it.throwable}" }
        for (said in listOf("open the garage", PASSPHRASE, "Say your passphrase.", "Done, the garage is opening.")) {
            assertFalse("logcat holds \"$said\"", logged.contains(said, ignoreCase = true))
        }
        assertTrue("a turn still logs its outcome", logged.contains("turn ok"))
    }

    @Test
    fun `the secret never reaches a notification`() {
        askThenSayPassphrase()

        for (active in manager.activeNotifications) {
            assertFalse(
                "notification ${active.id} holds the passphrase",
                bundleText(active.notification.extras).contains(PASSPHRASE, ignoreCase = true),
            )
        }
    }

    @Test
    fun `the secret never leaves the process in an intent`() {
        relay.answer(TurnOutcome.Reply("c1", "Say your passphrase.", true))
        TurnService.start(app, "open the garage")
        runStartedServices(app)

        TurnService.start(app, PASSPHRASE)
        val started = shadowOf(app).peekNextStartedService()
        assertEquals(TurnService::class.java.name, started.component?.className)
        assertEquals(app.packageName, started.component?.packageName)
        runStartedServices(app)

        for (active in manager.activeNotifications) {
            val n = active.notification
            val pending = listOfNotNull(n.contentIntent, n.deleteIntent) + (n.actions ?: emptyArray()).map { it.actionIntent }
            for (p in pending) {
                val saved = shadowOf(p).savedIntent
                assertFalse(bundleText(saved.extras).contains(PASSPHRASE, ignoreCase = true))
            }
        }
    }

    /** Every value in a bundle, nested bundles and parcelable arrays included, as text. */
    private fun bundleText(bundle: Bundle?): String {
        if (bundle == null) return ""
        return bundle.keySet().joinToString("\n") { key ->
            @Suppress("DEPRECATION")
            when (val value = bundle.get(key)) {
                is Bundle -> bundleText(value)
                is Array<*> -> value.joinToString("\n") { if (it is Bundle) bundleText(it) else it.toString() }
                else -> value.toString()
            }
        }
    }

    private companion object {
        const val PASSPHRASE = "purple elephant marmalade"
    }
}
