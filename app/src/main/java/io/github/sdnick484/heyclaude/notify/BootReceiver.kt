package io.github.sdnick484.heyclaude.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.sdnick484.heyclaude.settings.AppSettings

/**
 * A reboot or an app update clears the app's notifications, and with them Claude's way into the
 * car. Afterwards, post the standing message again, if the app has been set up.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (AppSettings.store(context).load() != null) StandingMessage.post(context)
    }
}
