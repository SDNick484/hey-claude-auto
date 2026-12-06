package io.github.sdnick484.heyclaude.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.sdnick484.heyclaude.turn.TurnService
import io.github.sdnick484.heyclaude.turn.Turns

/**
 * The notification's actions. Android Auto fires the same pending intents as the phone's shade,
 * so this is where a voice reply in the car arrives. It hands the words on and returns at once.
 */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Notifier.ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(Notifier.KEY_REPLY_TEXT)
                    ?.toString()
                if (text != null) TurnService.start(context, text)
            }
            Notifier.ACTION_MARK_READ -> Turns.conversation(context).markAllRead()
            Notifier.ACTION_DISMISSED -> StandingMessage.post(context)
        }
    }
}
