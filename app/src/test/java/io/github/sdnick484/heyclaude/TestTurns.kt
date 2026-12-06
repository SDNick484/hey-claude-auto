package io.github.sdnick484.heyclaude

import android.app.Application
import android.os.Looper
import io.github.sdnick484.heyclaude.settings.Settings
import io.github.sdnick484.heyclaude.turn.TurnService
import io.github.sdnick484.heyclaude.turn.Turns
import java.util.concurrent.Executors
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

val EXAMPLE_SETTINGS = Settings("https://relay.example.com", "phone-id.access", "phone-secret")

/** Points the process-wide [Turns] at [relay] and at settings that need no Keystore. */
fun useFakeRelay(relay: FakeRelay, settings: Settings? = EXAMPLE_SETTINGS) {
    Turns.resetForTest()
    Turns.relayFactory = { relay }
    Turns.settingsProvider = { settings }
    Turns.executor = Executors.newSingleThreadExecutor()
}

/**
 * Runs every service start Robolectric has recorded, as the system would, then waits for the
 * turn executor and the main looper to finish.
 */
fun runStartedServices(app: Application) {
    var startId = 1
    while (true) {
        val intent = shadowOf(app).nextStartedService ?: break
        Robolectric.buildService(TurnService::class.java, intent).create().startCommand(0, startId++)
    }
    Turns.executor.submit {}.get()
    shadowOf(Looper.getMainLooper()).idle()
}
