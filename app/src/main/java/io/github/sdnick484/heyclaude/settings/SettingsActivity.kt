package io.github.sdnick484.heyclaude.settings

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.sdnick484.heyclaude.R
import io.github.sdnick484.heyclaude.notify.StandingMessage
import io.github.sdnick484.heyclaude.relay.RelayClient
import io.github.sdnick484.heyclaude.relay.TurnOutcome
import io.github.sdnick484.heyclaude.relay.TurnRequest
import io.github.sdnick484.heyclaude.speech.Spoken
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The phone's one screen: the relay URL and the Access service token, and a way to check them.
 * The secret is never shown again once saved.
 */
class SettingsActivity : Activity() {
    private lateinit var store: SettingsStore
    private lateinit var url: EditText
    private lateinit var clientId: EditText
    private lateinit var secret: EditText
    private lateinit var problems: TextView
    private lateinit var result: TextView
    private val background: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AppSettings.store(this)
        setContentView(buildLayout())
        store.load()?.let {
            url.setText(it.relayUrl)
            clientId.setText(it.clientId)
        }
        showSecretHint()
        // A force-stop or an app update removes Claude's message, and with it the car's way in.
        if (store.load() != null) StandingMessage.post(this)
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // Saved before notifications were allowed: post Claude's message now.
        if (store.load() != null) StandingMessage.post(this)
    }

    override fun onDestroy() {
        background.shutdownNow()
        super.onDestroy()
    }

    private fun save() {
        val typedSecret = secret.text.toString()
        val secretToUse = typedSecret.ifBlank { store.load()?.clientSecret.orEmpty() }
        val (settings, found) = Settings.from(url.text.toString(), clientId.text.toString(), secretToUse)
        problems.text = found.joinToString("\n") { describe(it) }
        if (settings == null) return
        store.save(settings)
        StandingMessage.post(this)
        secret.text.clear()
        showSecretHint()
        result.text = getString(R.string.saved)
    }

    private fun sendTestMessage() {
        val settings = store.load()
        if (settings == null) {
            result.text = getString(R.string.save_first)
            return
        }
        result.text = getString(R.string.sending)
        background.execute {
            val shown = try {
                val client = RelayClient(settings)
                when (val outcome = client.turn(TurnRequest(UUID.randomUUID().toString(), TEST_TEXT, null, secret = false))) {
                    is TurnOutcome.Reply -> {
                        client.endConversation(outcome.conversationId)
                        outcome.reply
                    }
                    is TurnOutcome.Failure -> Spoken.forFailure(outcome)
                }
            } catch (_: Exception) {
                Spoken.APP_FAULT
            }
            runOnUiThread { if (!isDestroyed) result.text = shown }
        }
    }

    private fun forget() {
        store.clear()
        url.text.clear()
        clientId.text.clear()
        secret.text.clear()
        problems.text = ""
        result.text = ""
        showSecretHint()
    }

    private fun showSecretHint() {
        secret.hint = getString(if (store.hasSecret()) R.string.secret_saved_hint else R.string.secret_hint)
    }

    private fun describe(problem: SettingsProblem): String = getString(
        when (problem) {
            SettingsProblem.URL_NOT_HTTPS -> R.string.problem_url_not_https
            SettingsProblem.URL_HAS_QUERY_OR_FRAGMENT -> R.string.problem_url_query
            SettingsProblem.CLIENT_ID_FORMAT -> R.string.problem_client_id
            SettingsProblem.SECRET_EMPTY -> R.string.problem_secret_empty
            SettingsProblem.URL_INVALID -> R.string.problem_url_invalid
            SettingsProblem.SECRET_FORMAT -> R.string.problem_secret_format
        },
    )

    private fun buildLayout(): View {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        url = field(R.string.relay_url_hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        clientId = field(R.string.client_id_hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        secret = field(R.string.secret_hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        problems = TextView(this)
        result = TextView(this).apply { setTextIsSelectable(true) }
        listOf(url, clientId, secret, problems).forEach { column.addView(it, MATCH_PARENT, WRAP_CONTENT) }
        column.addView(button(R.string.save) { save() })
        column.addView(button(R.string.send_test_message) { sendTestMessage() })
        column.addView(button(R.string.forget_settings) { forget() })
        column.addView(result, MATCH_PARENT, WRAP_CONTENT)
        return ScrollView(this).apply {
            // Android 15 and later draw apps edge to edge; keep clear of the system bars.
            fitsSystemWindows = true
            addView(column, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun field(hint: Int, type: Int) = EditText(this).apply {
        setHint(hint)
        inputType = type
        isSingleLine = true
        // Keep what is typed here out of the keyboard's learned words.
        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }

    private fun button(label: Int, onClick: () -> Unit) = Button(this).apply {
        setText(label)
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private companion object {
        const val TEST_TEXT = "This is a test from the phone. Reply with the single word: ready."
    }
}
