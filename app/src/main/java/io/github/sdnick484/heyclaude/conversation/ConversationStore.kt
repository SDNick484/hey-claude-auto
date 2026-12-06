package io.github.sdnick484.heyclaude.conversation

import android.annotation.SuppressLint
import android.content.SharedPreferences
import java.util.concurrent.CopyOnWriteArraySet

// commit(), not apply(): the passphrase deadline must be on disk before the process can die, and
// every write here happens on the turn thread, never the main one.
/**
 * The one conversation with Claude. Messages are held in memory only, seeded with [SEED] so the
 * car always has something to reply to. What must survive the process is persisted: the relay's
 * conversation id, and until when the next turn is the passphrase.
 */
@SuppressLint("ApplySharedPref")
class ConversationStore(
    private val prefs: SharedPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Message(
        val fromClaude: Boolean,
        val text: String,
        val timeMillis: Long,
        val read: Boolean,
    )

    private val lock = Any()
    private val messages = ArrayList<Message>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun snapshot(): List<Message> = synchronized(lock) {
        seedIfEmpty()
        messages.toList()
    }

    /** A [secret] turn is recorded as [SECRET_PLACEHOLDER], never as what was said. */
    fun addFromUser(text: String, secret: Boolean) = change {
        messages += Message(false, if (secret) SECRET_PLACEHOLDER else text, clock(), read = true)
    }

    fun addFromClaude(text: String) = change {
        messages += Message(true, text, clock(), read = false)
    }

    fun markAllRead() = change {
        messages.replaceAll { it.copy(read = true) }
    }

    fun conversationId(): String? = prefs.getString(KEY_ID, null)

    fun expectsSecret(): Boolean = clock() < prefs.getLong(KEY_SECRET_UNTIL, 0L)

    /** Records what the relay said about the conversation after a reply. */
    fun onReply(conversationId: String, expectSecret: Boolean) {
        prefs.edit().apply {
            putString(KEY_ID, conversationId)
            if (expectSecret) putLong(KEY_SECRET_UNTIL, clock() + SECRET_WINDOW_MS) else remove(KEY_SECRET_UNTIL)
        }.commit()
    }

    /** The passphrase turn has been sent (or given up on): the next turn is an ordinary one. */
    fun clearSecret() {
        prefs.edit().remove(KEY_SECRET_UNTIL).commit()
    }

    /** Forgets everything and goes back to the seed message alone. */
    fun reset() {
        prefs.edit().clear().commit()
        change { messages.clear() }
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    private fun change(block: () -> Unit) {
        synchronized(lock) {
            seedIfEmpty()
            block()
            seedIfEmpty()
        }
        listeners.forEach { it() }
    }

    private fun seedIfEmpty() {
        if (messages.isEmpty()) messages += Message(true, SEED, clock(), read = false)
    }

    companion object {
        const val SEED = "What do you need?"
        const val SECRET_PLACEHOLDER = "(passphrase)"

        /** How long after "Say your passphrase." the next turn is still sent as secret. */
        const val SECRET_WINDOW_MS = 120_000L

        private const val KEY_ID = "conversation_id"
        private const val KEY_SECRET_UNTIL = "secret_until"
    }
}
