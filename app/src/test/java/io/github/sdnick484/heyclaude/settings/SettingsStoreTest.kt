package io.github.sdnick484.heyclaude.settings

import android.content.Context
import android.content.SharedPreferences
import java.security.GeneralSecurityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The store with a stand-in for the Keystore, which Robolectric does not have. The real
 * KeystoreSecretBox is covered by hardware checklist steps 3 and 4.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {
    private val prefs: SharedPreferences =
        RuntimeEnvironment.getApplication().getSharedPreferences("settings-test", Context.MODE_PRIVATE)

    private val xor = object : SecretBox {
        override fun seal(plain: ByteArray) = ByteArray(plain.size) { (plain[it].toInt() xor 0x5A).toByte() }
        override fun open(sealed: ByteArray) = seal(sealed)
    }

    private val example = Settings("https://relay.example.com", "abc.access", "s3cret")

    @Test
    fun `settings round trip`() {
        SettingsStore(prefs, xor).save(example)

        assertEquals(example, SettingsStore(prefs, xor).load())
    }

    @Test
    fun `nothing is stored in clear`() {
        SettingsStore(prefs, xor).save(example)

        val stored = prefs.all.values.joinToString("\n") { it.toString() }
        assertFalse(stored.contains("relay.example.com"))
        assertFalse(stored.contains("abc.access"))
        assertFalse(stored.contains("s3cret"))
    }

    @Test
    fun `an unreadable store loads as not configured and is cleared`() {
        SettingsStore(prefs, xor).save(example)
        val broken = object : SecretBox {
            override fun seal(plain: ByteArray) = plain
            override fun open(sealed: ByteArray): ByteArray = throw GeneralSecurityException("key gone")
        }

        assertNull(SettingsStore(prefs, broken).load())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun `a keystore fault loads as not configured without wiping the settings`() {
        SettingsStore(prefs, xor).save(example)
        val faulty = object : SecretBox {
            override fun seal(plain: ByteArray) = plain
            override fun open(sealed: ByteArray): ByteArray = throw java.security.ProviderException("keystore busy")
        }

        assertNull(SettingsStore(prefs, faulty).load())
        assertEquals(example, SettingsStore(prefs, xor).load())
    }

    @Test
    fun `clear forgets everything`() {
        val store = SettingsStore(prefs, xor)
        store.save(example)

        store.clear()

        assertNull(store.load())
        assertFalse(store.hasSecret())
    }
}
