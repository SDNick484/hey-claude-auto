package io.github.sdnick484.heyclaude.relay

import io.github.sdnick484.heyclaude.settings.Settings
import java.util.concurrent.TimeUnit
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The relay's contract as the phone sees it (hey-claude-relay README, "API" and "Errors").
 * Robolectric supplies the real org.json; the relay is a local MockWebServer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RelayClientTest {
    private val server = MockWebServer()

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun settings(url: String = server.url("/").toString().trimEnd('/')) =
        Settings(url, "phone-id.access", "phone-secret")

    private fun client(readTimeoutMs: Int = 65_000) =
        RelayClient(settings(), readTimeoutMs = readTimeoutMs)

    private fun json(code: Int, body: String) = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private fun html(code: Int) = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "text/html")
        .body("<html>Forbidden</html>")
        .build()

    private fun request(text: String = "two plus two", conversationId: String? = null) =
        TurnRequest("t1", text, conversationId, secret = false)

    private fun RecordedRequest.json(): JSONObject = JSONObject(body!!.utf8())

    @Test
    fun `a turn posts the contract body with both access headers`() {
        server.enqueue(
            json(200, """{"conversation_id":"c1","reply":"Four.","expect_secret":false,"tools_used":[]}"""),
        )

        val outcome = client().turn(request())

        val sent = server.takeRequest()
        assertEquals("/v1/turn", sent.url.encodedPath)
        assertEquals("POST", sent.method)
        assertEquals("phone-id.access", sent.headers["CF-Access-Client-Id"])
        assertEquals("phone-secret", sent.headers["CF-Access-Client-Secret"])
        assertTrue(sent.headers["Content-Type"]!!.startsWith("application/json"))
        val body = sent.json()
        assertEquals("t1", body.getString("turn_id"))
        assertEquals("two plus two", body.getString("text"))
        assertEquals("android-auto", body.getString("client"))
        assertFalse(body.getBoolean("secret"))
        assertFalse(body.has("conversation_id"))
        assertFalse(body.has("profile"))
        assertEquals(TurnOutcome.Reply("c1", "Four.", false), outcome)
    }

    @Test
    fun `a known conversation id is sent`() {
        server.enqueue(json(200, """{"conversation_id":"c1","reply":"Yes."}"""))

        client().turn(request(conversationId = "c1"))

        assertEquals("c1", server.takeRequest().json().getString("conversation_id"))
    }

    @Test
    fun `expect secret is read from the reply`() {
        server.enqueue(
            json(200, """{"conversation_id":"c1","reply":"Say your passphrase.","expect_secret":true}"""),
        )

        assertEquals(TurnOutcome.Reply("c1", "Say your passphrase.", true), client().turn(request()))
    }

    @Test
    fun `a relay error is read by code with its spoken line`() {
        server.enqueue(
            json(
                504,
                """{"error":{"code":"upstream_timeout","spoken":"Claude took too long to answer. Try again in a moment."}}""",
            ),
        )

        assertEquals(
            TurnOutcome.Failure(
                FailureKind.RELAY_ERROR,
                "upstream_timeout",
                "Claude took too long to answer. Try again in a moment.",
            ),
            client().turn(request()),
        )
    }

    @Test
    fun `the code decides, not the status`() {
        server.enqueue(json(404, """{"error":{"code":"bad_request","spoken":"I didn't catch that."}}"""))

        assertEquals(
            TurnOutcome.Failure(FailureKind.RELAY_ERROR, "bad_request", "I didn't catch that."),
            client().turn(request()),
        )
    }

    @Test
    fun `a redirect means Access rejected the credentials`() {
        server.enqueue(
            MockResponse.Builder()
                .code(302)
                .addHeader("Location", "https://example.cloudflareaccess.com/cdn-cgi/access/login")
                .build(),
        )

        assertEquals(TurnOutcome.Failure(FailureKind.ACCESS_REJECTED), client().turn(request()))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `an html 403 means Access rejected the credentials`() {
        server.enqueue(html(403))

        assertEquals(TurnOutcome.Failure(FailureKind.ACCESS_REJECTED), client().turn(request()))
    }

    @Test
    fun `a non json 5xx is treated as the relay being unreachable`() {
        server.enqueue(html(502))
        server.enqueue(html(530))

        assertEquals(TurnOutcome.Failure(FailureKind.CONNECT), client().turn(request()))
        assertEquals(TurnOutcome.Failure(FailureKind.CONNECT), client().turn(request()))
    }

    @Test
    fun `a 200 that is not the contract is unreadable`() {
        server.enqueue(json(200, """{"hello":1}"""))
        server.enqueue(json(200, "not json"))

        assertEquals(TurnOutcome.Failure(FailureKind.UNREADABLE), client().turn(request()))
        assertEquals(TurnOutcome.Failure(FailureKind.UNREADABLE), client().turn(request()))
    }

    @Test
    fun `a slow relay is a timeout`() {
        server.enqueue(
            MockResponse.Builder()
                .headersDelay(2, TimeUnit.SECONDS)
                .body("""{"conversation_id":"c1","reply":"Late."}""")
                .build(),
        )

        assertEquals(
            TurnOutcome.Failure(FailureKind.TIMEOUT),
            client(readTimeoutMs = 500).turn(request()),
        )
    }

    @Test
    fun `nothing listening is a connect failure`() {
        val gone = settings()
        server.close()

        assertEquals(TurnOutcome.Failure(FailureKind.CONNECT), RelayClient(gone).turn(request()))
    }

    @Test
    fun `a relay url that does not parse is a connect failure`() {
        val broken = Settings("https://relay.example.com:44x", "phone-id.access", "phone-secret")

        assertEquals(TurnOutcome.Failure(FailureKind.CONNECT), RelayClient(broken).turn(request()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a token it cannot put in a header is a connect failure`() {
        val broken = Settings(server.url("/").toString(), "phone-id.access", "phone\nsecret")

        assertEquals(TurnOutcome.Failure(FailureKind.CONNECT), RelayClient(broken).turn(request()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `end conversation posts to the end path`() {
        server.enqueue(MockResponse.Builder().code(204).build())

        assertTrue(client().endConversation("c1"))

        val sent = server.takeRequest()
        assertEquals("/v1/conversations/c1/end", sent.url.encodedPath)
        assertEquals("POST", sent.method)
        assertEquals("phone-id.access", sent.headers["CF-Access-Client-Id"])
        assertEquals("phone-secret", sent.headers["CF-Access-Client-Secret"])
    }

    @Test
    fun `a trailing slash on the relay url is not doubled`() {
        server.enqueue(json(200, """{"conversation_id":"c1","reply":"Four."}"""))

        RelayClient(settings(server.url("/").toString())).turn(request())

        assertEquals("/v1/turn", server.takeRequest().url.encodedPath)
    }
}
