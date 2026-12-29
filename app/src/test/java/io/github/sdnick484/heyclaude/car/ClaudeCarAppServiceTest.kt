package io.github.sdnick484.heyclaude.car

import androidx.car.app.validation.HostValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClaudeCarAppServiceTest {
    @Test
    fun `the host validator is not allow all`() {
        val validator = Robolectric.buildService(ClaudeCarAppService::class.java).create().get().createHostValidator()

        assertNotSame(HostValidator.ALLOW_ALL_HOSTS_VALIDATOR, validator)
        assertFalse(validator.allowedHosts.isEmpty())
    }

    @Test
    fun `only Android Auto may host the car screen`() {
        val validator = Robolectric.buildService(ClaudeCarAppService::class.java).create().get().createHostValidator()

        assertEquals(setOf("com.google.android.projection.gearhead"), validator.allowedHosts.keys)
        assertEquals(3, validator.allowedHosts.getValue("com.google.android.projection.gearhead").size)
    }
}
