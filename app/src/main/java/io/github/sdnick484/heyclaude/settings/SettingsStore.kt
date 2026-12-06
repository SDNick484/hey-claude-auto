package io.github.sdnick484.heyclaude.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.annotation.VisibleForTesting
import java.security.GeneralSecurityException

/**
 * The three settings, each sealed separately and kept as Base64. Nothing is stored in clear,
 * not even the relay URL, which names the host.
 */
class SettingsStore(private val prefs: SharedPreferences, private val box: SecretBox) {

    /** The saved settings, or null when there are none or they can no longer be opened. */
    fun load(): Settings? {
        val url = prefs.getString(KEY_URL, null) ?: return null
        val id = prefs.getString(KEY_ID, null) ?: return null
        val secret = prefs.getString(KEY_SECRET, null) ?: return null
        return try {
            Settings(open(url), open(id), open(secret))
        } catch (_: GeneralSecurityException) {
            // The key is gone (a restore onto another phone, a wiped keystore). Start over.
            clear()
            null
        } catch (_: IllegalArgumentException) {
            clear()
            null
        } catch (_: Exception) {
            // A fault in the keystore itself, not in what is stored: try again next time.
            null
        }
    }

    fun save(settings: Settings) {
        prefs.edit()
            .putString(KEY_URL, seal(settings.relayUrl))
            .putString(KEY_ID, seal(settings.clientId))
            .putString(KEY_SECRET, seal(settings.clientSecret))
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun hasSecret(): Boolean = prefs.contains(KEY_SECRET)

    private fun seal(value: String): String =
        Base64.encodeToString(box.seal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)

    private fun open(value: String): String =
        String(box.open(Base64.decode(value, Base64.NO_WRAP)), Charsets.UTF_8)

    private companion object {
        const val KEY_URL = "url"
        const val KEY_ID = "id"
        const val KEY_SECRET = "secret"
    }
}

/** The app's one settings store: prefs file "settings", sealed with the Keystore. */
object AppSettings {
    val KEYSTORE: () -> SecretBox = { KeystoreSecretBox() }

    /** Tests replace this: Robolectric has no Android Keystore. */
    @set:VisibleForTesting
    var boxFactory: () -> SecretBox = KEYSTORE

    fun store(context: Context): SettingsStore =
        SettingsStore(
            context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE),
            boxFactory(),
        )
}
