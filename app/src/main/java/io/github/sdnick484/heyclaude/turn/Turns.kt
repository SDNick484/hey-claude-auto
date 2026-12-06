package io.github.sdnick484.heyclaude.turn

import android.content.Context
import androidx.annotation.VisibleForTesting
import io.github.sdnick484.heyclaude.conversation.ConversationStore
import io.github.sdnick484.heyclaude.relay.RelayApi
import io.github.sdnick484.heyclaude.relay.RelayClient
import io.github.sdnick484.heyclaude.settings.AppSettings
import io.github.sdnick484.heyclaude.settings.Settings
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The process's one conversation and turn runner, and the single thread every turn runs on. */
object Turns {
    @set:VisibleForTesting
    var relayFactory: (Settings) -> RelayApi = { RelayClient(it) }

    @set:VisibleForTesting
    var settingsProvider: (Context) -> Settings? = { AppSettings.store(it).load() }

    /** One thread, so turns run one after another in the order they were heard. */
    @set:VisibleForTesting
    var executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var conversation: ConversationStore? = null

    @Synchronized
    fun conversation(context: Context): ConversationStore =
        conversation ?: ConversationStore(
            context.applicationContext.getSharedPreferences("conversation", Context.MODE_PRIVATE),
        ).also { conversation = it }

    fun runner(context: Context): TurnRunner {
        val app = context.applicationContext
        return TurnRunner({ settingsProvider(app) }, conversation(app), { relayFactory(it) })
    }

    @VisibleForTesting
    @Synchronized
    fun resetForTest() {
        conversation = null
    }
}
