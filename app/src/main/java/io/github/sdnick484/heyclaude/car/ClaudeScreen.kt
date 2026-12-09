package io.github.sdnick484.heyclaude.car

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.messaging.model.CarMessage
import androidx.car.app.messaging.model.ConversationCallback
import androidx.car.app.messaging.model.ConversationItem
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.CarText
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Template
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.sdnick484.heyclaude.R
import io.github.sdnick484.heyclaude.notify.Notifier
import io.github.sdnick484.heyclaude.turn.TurnService
import io.github.sdnick484.heyclaude.turn.Turns

/**
 * The car screen: a list holding the one conversation with Claude, and a **New conversation**
 * action. Tapping the conversation lets the driver dictate with nothing waiting; the answer comes
 * back through the same turn loop and notification as a reply from the notification.
 *
 * The library refuses a conversation with no messages, so it always holds at least the seed.
 */
class ClaudeScreen(carContext: CarContext) : Screen(carContext) {
    private val conversation = Turns.conversation(carContext)
    private val main = Handler(Looper.getMainLooper())

    // The conversation changes on the turn thread; the screen may only be invalidated on the main one.
    private val onConversationChanged: () -> Unit = { main.post { invalidate() } }

    private val callback = object : ConversationCallback {
        override fun onMarkAsRead() {
            conversation.markAllRead()
        }

        override fun onTextReply(replyText: String) {
            TurnService.start(carContext, replyText)
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                conversation.addListener(onConversationChanged)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                conversation.removeListener(onConversationChanged)
            }
        })
    }

    override fun onGetTemplate(): Template {
        val me = Person.Builder().setName("Me").setKey("me").build()
        val claude = Person.Builder().setName(TITLE).setKey(PERSON_KEY).build()

        // The docs recommend sending no more than the five most recent messages.
        val messages = conversation.snapshot().takeLast(5).map { message ->
            CarMessage.Builder()
                .setSender(if (message.fromClaude) claude else me)
                .setBody(CarText.create(message.text))
                .setReceivedTimeEpochMillis(message.timeMillis)
                .setRead(message.read)
                .build()
        }

        val item = ConversationItem.Builder(PERSON_KEY, CarText.create(TITLE), me, messages, callback)
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_bubble)).build())
            .setGroupConversation(false)
            .build()

        val newConversation = Action.Builder()
            .setTitle(carContext.getString(R.string.new_conversation))
            // Queued on the turn thread, so it waits for any turn in flight before ending the conversation.
            .setOnClickListener {
                val app = carContext.applicationContext
                Turns.executor.execute {
                    Turns.runner(app).newConversation()
                    // The notification still shows the old exchange; show the fresh start there too.
                    Notifier.refreshIfShowing(app)
                }
            }
            .build()

        return ListTemplate.Builder()
            .setHeader(
                Header.Builder()
                    .setTitle(TITLE)
                    .setStartHeaderAction(Action.APP_ICON)
                    .addEndHeaderAction(newConversation)
                    .build(),
            )
            .setSingleList(ItemList.Builder().addItem(item).build())
            .build()
    }

    private companion object {
        const val TITLE = "Claude"
        const val PERSON_KEY = "claude"
    }
}
