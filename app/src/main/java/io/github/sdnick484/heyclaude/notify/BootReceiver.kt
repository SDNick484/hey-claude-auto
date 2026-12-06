package io.github.sdnick484.heyclaude.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.sdnick484.heyclaude.settings.AppSettings

/**
 * A reboot clears every notification, and with it Claude's way into the car. Once the phone is
 * unlocked, post the standing message again, if the app has been set up.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (AppSettings.store(context).load() != null) StandingMessage.post(context)
    }
}
