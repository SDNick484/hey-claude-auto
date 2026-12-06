package io.github.sdnick484.heyclaude.notify

import android.content.Context

/**
 * Keeps a message from Claude waiting in the car. In Branch N that message is the only way into
 * the conversation from the car, so whenever Claude's notification is gone it is posted again,
 * quietly: no sound, no heads-up. It never resets the conversation.
 */
object StandingMessage {
    fun post(context: Context) {
        if (!Notifier.isShowing(context)) Notifier.post(context, alert = false, quiet = true)
    }
}
