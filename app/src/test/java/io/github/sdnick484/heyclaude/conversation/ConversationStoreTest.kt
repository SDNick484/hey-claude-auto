package io.github.sdnick484.heyclaude.conversation

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConversationStoreTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("conversation-test", Context.MODE_PRIVATE)

    @Test
    fun `expect secret survives a new conversation store`() {
        ConversationStore(prefs, clock = { 0L }).onReply("c1", expectSecret = true)

        val later = ConversationStore(prefs, clock = { 60_000L })

        assertTrue(later.expectsSecret())
        assertEquals("c1", later.conversationId())
    }

    @Test
    fun `expect secret holds until the relay answers`() {
        ConversationStore(prefs, clock = { 0L }).onReply("c1", expectSecret = true)

        val muchLater = ConversationStore(prefs, clock = { 10 * 60 * 60 * 1000L })
        assertTrue(muchLater.expectsSecret())

        muchLater.onReply("c1", expectSecret = false)
        assertFalse(muchLater.expectsSecret())
    }
}
