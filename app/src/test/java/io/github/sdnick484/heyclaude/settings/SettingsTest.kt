package io.github.sdnick484.heyclaude.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private fun problems(url: String = "https://relay.example.com", id: String = "abc.access", secret: String = "s3cret") =
        Settings.from(url, id, secret).second

    @Test
    fun `valid settings are trimmed`() {
        val (settings, problems) = Settings.from(" https://relay.example.com/ ", " abc.access ", " s3cret\n")

        assertEquals(Settings("https://relay.example.com/", "abc.access", "s3cret"), settings)
        assertTrue(problems.isEmpty())
    }

    @Test
    fun `http is refused`() {
        val (settings, problems) = Settings.from("http://relay.example.com", "abc.access", "s3cret")

        assertNull(settings)
        assertTrue(SettingsProblem.URL_NOT_HTTPS in problems)
    }

    @Test
    fun `a url with a query or fragment is refused`() {
        assertTrue(SettingsProblem.URL_HAS_QUERY_OR_FRAGMENT in problems(url = "https://relay.example.com/?x=1"))
        assertTrue(SettingsProblem.URL_HAS_QUERY_OR_FRAGMENT in problems(url = "https://relay.example.com/#a"))
    }

    @Test
    fun `a client id must end in dot access`() {
        assertTrue(SettingsProblem.CLIENT_ID_FORMAT in problems(id = "abc"))
        assertFalse(SettingsProblem.CLIENT_ID_FORMAT in problems(id = "abc.access"))
    }

    @Test
    fun `a url that does not parse or has no host is refused`() {
        assertTrue(SettingsProblem.URL_INVALID in problems(url = "https://relay.example.com:44x"))
        assertTrue(SettingsProblem.URL_INVALID in problems(url = "https://"))
        assertFalse(SettingsProblem.URL_INVALID in problems(url = "https://relay.example.com/"))
    }

    @Test
    fun `the client id and secret must be printable ascii`() {
        assertTrue(SettingsProblem.CLIENT_ID_FORMAT in problems(id = "abcé.access"))
        assertTrue(SettingsProblem.SECRET_FORMAT in problems(secret = "sécret"))
        assertTrue(SettingsProblem.SECRET_FORMAT in problems(secret = "sec ret"))
        assertFalse(SettingsProblem.SECRET_FORMAT in problems(secret = "Ab1-_~!x"))
    }

    @Test
    fun `an empty secret is refused`() {
        assertTrue(SettingsProblem.SECRET_EMPTY in problems(secret = "  "))
    }
}
