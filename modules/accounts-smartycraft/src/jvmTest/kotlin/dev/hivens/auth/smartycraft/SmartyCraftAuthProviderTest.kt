package dev.hivens.auth.smartycraft

import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.accounts.provider.api.SessionCheck
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
import dev.hivens.http.HttpClientProvider
import dev.hivens.smartycraft.api.SmartyCraftStanding
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Signing in through the bridge: what each answer of the surface means to the launcher, and what a
 * failure of the service itself does.
 *
 * The protocol SmartyCraft speaks is not tested here because it is not here. There is no form to
 * build, no hash to compare, no signature and no session to decrypt, so what is left to hold is the
 * reading of four answers and the second-factor flow between two of them.
 */
class SmartyCraftAuthProviderTest {

    private val calls = AtomicInteger(0)
    private val standings = SmartyCraftStandings()

    /** A provider over a bridge that answers [body] with [status] to everything. */
    private fun provider(status: HttpStatusCode = HttpStatusCode.OK, body: String): SmartyCraftAuthProvider =
        provider { _ -> status to body }

    /** A provider over a bridge whose answer is decided per request path. */
    private fun provider(answer: (String) -> Pair<HttpStatusCode, String>): SmartyCraftAuthProvider {
        val engine = MockEngine { request ->
            calls.incrementAndGet()
            val (status, body) = answer(request.url.encodedPath)
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine)
        return SmartyCraftAuthProvider(BridgeClient(HttpClientProvider { client }, BridgeConfig()), standings = standings)
    }

    /** A provider over a bridge that throws [failure] every time it is asked. */
    private fun failing(failure: () -> Throwable): SmartyCraftAuthProvider {
        val engine = MockEngine {
            calls.incrementAndGet()
            throw failure()
        }
        return SmartyCraftAuthProvider(BridgeClient(HttpClientProvider { HttpClient(engine) }, BridgeConfig()))
    }

    private fun signedIn(
        playerName: String = "Steve",
        uuid: String = "1e86dc3a-d14d-c24f-4706-915bb7d8593a",
        clan: String? = null,
        money: Int = 0,
    ) = """
        {"state":"signed-in","session":{"playerName":"$playerName","uuid":"$uuid","token":"game-token",
         "ticket":"ticket-1","hd":true,"money":$money,"clan":${clan?.let { "\"$it\"" } ?: "null"},
         "skinChangedAt":1641472084,"files":{"directories":{},"files":{}}}}
    """.trimIndent()

    private suspend fun SmartyCraftAuthProvider.signIn(
        name: String = "Steve",
        password: String = "secret",
    ): SessionData = login(name, password)

    @Test
    fun `a signed-in answer becomes the session the launcher runs on`() = runTest {
        val session = provider(body = signedIn(money = 42, clan = "Wolves")).signIn()

        assertEquals("Steve", session.playerName)
        assertEquals("game-token", session.accessToken)
        assertEquals("ticket-1", session.uid, "the ticket is what a later call on this account carries")
        assertEquals("1e86dc3ad14dc24f4706915bb7d8593a", session.uuid, "the uuid is carried without its dashes")
    }

    @Test
    fun `the balance and the clan of a sign-in are kept by the player, and nothing is known before one`() = runTest {
        assertEquals(emptyMap(), standings.all.value)
        val signed = provider(body = signedIn(money = 42, clan = "Wolves")).signIn()
        assertEquals(mapOf(signed.uuid to SmartyCraftStanding(42, "Wolves")), standings.all.value)
    }

    @Test
    fun `the balance outlives a restart, and that of an account taken away does not outlive the next sign-in`() = runTest {
        var file: String? = null
        fun started() = SmartyCraftStandings(file) { file = it }
        suspend fun signIn(standings: SmartyCraftStandings, body: String, vararg stored: String) {
            val client = HttpClient(MockEngine { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) })
            val kept = KeptSessions { id -> held.takeIf { id in stored } }
            val _ = SmartyCraftAuthProvider(BridgeClient(HttpClientProvider { client }, BridgeConfig()), standings = standings, kept = kept).signIn()
        }
        val steve = "1e86dc3ad14dc24f4706915bb7d8593a"
        val alex = "00000000000000000000000000000001"

        signIn(started(), signedIn(money = 42, clan = "Wolves"))
        assertEquals(mapOf(steve to SmartyCraftStanding(42, "Wolves")), started().all.value)

        signIn(started(), signedIn(playerName = "Alex", uuid = alex, money = 7), steve)
        assertEquals(mapOf(steve to SmartyCraftStanding(42, "Wolves"), alex to SmartyCraftStanding(7)), started().all.value)

        signIn(started(), signedIn(playerName = "Alex", uuid = alex, money = 8), alex)
        assertEquals(mapOf(alex to SmartyCraftStanding(8)), started().all.value)

        file = "not a file of ours"
        assertEquals(emptyMap(), started().all.value)
    }

    @Test
    fun `each refusal means what the launcher already meant by it`() = runTest {
        suspend fun refusedWith(reason: String): AuthStatus = assertFailsWith<AuthException> {
            provider(body = """{"state":"refused","reason":"$reason"}""").signIn()
        }.status

        assertEquals(AuthStatus.UNKNOWN_LOGIN, refusedWith("login"))
        assertEquals(AuthStatus.WRONG_PASSWORD, refusedWith("password"))
        assertEquals(AuthStatus.NOT_ACTIVATED, refusedWith("not-activated"))
        assertEquals(AuthStatus.OTHER, refusedWith("virtual"))
        assertEquals(AuthStatus.OTHER, refusedWith("server"))
    }

    @Test
    fun `a refusal with no reason still says something a person can read`() = runTest {
        val failure = assertFailsWith<AuthException> { provider(body = """{"state":"refused"}""").signIn() }
        assertEquals(AuthStatus.OTHER, failure.status)
        assertTrue(failure.message!!.contains("no reason given"), failure.message!!)
    }

    @Test
    fun `a state this launcher does not know is a failure rather than a guess`() = runTest {
        val failure = assertFailsWith<AuthException> { provider(body = """{"state":"deliberating"}""").signIn() }
        assertEquals(AuthStatus.OTHER, failure.status)
        assertTrue(failure.message!!.contains("deliberating"), failure.message!!)
    }

    @Test
    fun `a second factor is asked for with the continuation the code call carries back`() = runTest {
        val demand = assertFailsWith<TwoFactorRequiredException> {
            provider(body = """{"state":"needs-code","continuation":"carry-me"}""").signIn()
        }
        assertEquals("carry-me", demand.continuation)
    }

    @Test
    fun `a second factor asked for with no continuation says to start again`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(body = """{"state":"needs-code"}""").signIn()
        }
        assertEquals(AuthStatus.TWO_FACTOR_EXPIRED, failure.status)
    }

    @Test
    fun `a code that is taken answers the session and marks it so nothing refreshes it`() = runTest {
        val session = provider(body = signedIn())
            .completeTwoFactor("Steve", "secret", continuation = "carry-me", code = "123456")

        assertEquals("game-token", session.accessToken)
        assertTrue(session.twoFactor, "the account has answered a second factor")
    }

    @Test
    fun `a wrong code is a wrong code and not an expired flow`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(body = """{"state":"refused","reason":"code"}""")
                .completeTwoFactor("Steve", "secret", "carry-me", "000000")
        }
        assertEquals(AuthStatus.WRONG_CODE, failure.status)
    }

    @Test
    fun `any other refusal of a code sends the person back to signing in`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(body = """{"state":"refused","reason":"login"}""")
                .completeTwoFactor("Steve", "secret", "carry-me", "000000")
        }
        assertEquals(AuthStatus.TWO_FACTOR_EXPIRED, failure.status)
    }

    @Test
    fun `a code call with no continuation is refused without asking the bridge`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(body = signedIn()).completeTwoFactor("Steve", "secret", "", "123456")
        }
        assertEquals(AuthStatus.TWO_FACTOR_EXPIRED, failure.status)
        assertEquals(0, calls.get(), "nothing was asked")
    }

    @Test
    fun `a signed-in answer with no session in it is a failure and not an empty account`() = runTest {
        val failure = assertFailsWith<AuthException> { provider(body = """{"state":"signed-in"}""").signIn() }
        assertEquals(AuthStatus.OTHER, failure.status)
    }

    @Test
    fun `a session missing the name or the uuid is incomplete rather than usable`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(body = signedIn(playerName = "", uuid = "")).signIn()
        }
        assertEquals(AuthStatus.OTHER, failure.status)
        assertTrue(failure.message!!.contains("Incomplete"), failure.message!!)
    }

    @Test
    fun `an answer the bridge cannot read out of SmartyCraft says so and is not a refusal`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(HttpStatusCode.ServiceUnavailable, """{"state":"upstream-unreadable","detail":"the sign-in"}""")
                .signIn()
        }
        assertEquals(AuthStatus.OTHER, failure.status)
        assertTrue(failure.message!!.contains("the sign-in"), "the call is named: ${failure.message}")
    }

    @Test
    fun `a server error from the bridge's own front is a failure and not a refusal`() = runTest {
        val failure = assertFailsWith<AuthException> {
            provider(HttpStatusCode.InternalServerError, "<html><body><h1>500 Internal Server Error</h1></body></html>").signIn()
        }
        assertEquals(AuthStatus.OTHER, failure.status)
    }

    @Test
    fun `an answer in a shape this launcher cannot read is a failure of its own`() = runTest {
        val failure = assertFailsWith<AuthException> { provider(body = "not json at all").signIn() }
        assertEquals(AuthStatus.OTHER, failure.status)
    }

    /** The decoder quotes the answer it could not read, and a log prints a cause with its message. */
    @Test
    fun `an answer that cannot be read is not quoted by the failure`() = runTest {
        val engine = MockEngine { respond("""{"state":"signed-in","session":{"token":"game-token","ticket":["ticket-1"]}}""", HttpStatusCode.OK) }
        val bridge = BridgeClient(HttpClientProvider { HttpClient(engine) }, BridgeConfig())
        val failure = assertFailsWith<BridgeAnswerUnreadable> { bridge.signIn("Steve", "secret") }
        val printed = failure.stackTraceToString()
        assertFalse("game-token" in printed || "ticket-1" in printed, printed)
    }

    @Test
    fun `a sign-in that never connected is sent again`() = runTest {
        assertFailsWith<AuthException> { failing { ConnectException("refused") }.signIn() }
        assertTrue(calls.get() > 1, "a connection that was never made is worth asking again: ${calls.get()}")
    }

    @Test
    fun `a sign-in whose answer timed out is NOT sent again`() = runTest {
        assertFailsWith<AuthException> { failing { SocketTimeoutException("Read timed out") }.signIn() }
        assertEquals(1, calls.get(), "a request that may have been processed must not be repeated")
    }

    @Test
    fun `a refused certificate is a server that was not reached, asked once`() = runTest {
        val failure = assertFailsWith<AuthException> { failing { SSLHandshakeException("PKIX path building failed") }.signIn() }
        assertTrue(failure.isNetworkError, "nobody judged the credentials, so a later try is safe")
        assertEquals(1, calls.get(), "and one right behind it would be refused for the same certificate")
    }

    @Test
    fun `a call waits as long as the bridge's configuration says`() = runTest {
        val waits = mutableListOf<HttpTimeoutConfig?>()
        val engine = MockEngine { request ->
            waits += request.getCapabilityOrNull(HttpTimeoutCapability)
            respond(signedIn(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val config = BridgeConfig(connectTimeoutMs = 1_000, readTimeoutMs = 2_000)
        SmartyCraftAuthProvider(BridgeClient(HttpClientProvider { HttpClient(engine) { install(HttpTimeout) { socketTimeoutMillis = 600_000 } } }, config)).signIn()
        assertEquals(listOf(1_000L to 2_000L), waits.map { it?.connectTimeoutMillis to it?.socketTimeoutMillis })
    }

    @Test
    fun `a second sign-in with the same credentials is answered without asking again`() = runTest {
        val provider = provider(body = signedIn())
        provider.signIn()
        val asked = calls.get()
        provider.signIn()
        assertEquals(asked, calls.get(), "the cache answered")
    }

    @Test
    fun `a sign-in with a different password is not answered from the cache`() = runTest {
        val provider = provider(body = signedIn())
        provider.signIn(password = "right")
        val asked = calls.get()
        provider.signIn(password = "wrong")
        assertTrue(calls.get() > asked, "a wrong password must reach the bridge")
    }

    // ── whether a session stands ─────────────────────────────────────────────

    private val held = SessionData(playerName = "Steve", uuid = "1e86dc3ad14dc24f4706915bb7d8593a", accessToken = "game-token")

    @Test
    fun `the bridge says whether the session stands, and what it does not say is not guessed`() = runTest {
        val answers = mapOf(
            """{"state":"stands"}""" to SessionCheck.STANDS,
            """{"state":"over"}""" to SessionCheck.IS_OVER,
            """{"state":"something new"}""" to SessionCheck.CANNOT_TELL,
            // A bridge from before the call, and one that could not read what it was told.
            """{"state":"refused","reason":"no such call"}""" to SessionCheck.CANNOT_TELL,
            "<html></html>" to SessionCheck.CANNOT_TELL,
        )
        for ((body, means) in answers) assertEquals(means, provider(body = body).check(held), body)
        val unreadable = provider(HttpStatusCode.ServiceUnavailable, """{"state":"upstream-unreadable","detail":"the check of a session"}""")
        assertEquals(SessionCheck.CANNOT_TELL, unreadable.check(held))
    }

    @Test
    fun `a service that is not reached says nothing of the session, and is asked once`() = runTest {
        assertEquals(SessionCheck.CANNOT_TELL, failing { ConnectException("refused") }.check(held))
        assertEquals(1, calls.get())
    }

    @Test
    fun `it is asked of the bridge with the token and the player and nothing else`() = runTest {
        var asked: Pair<String, String>? = null
        val engine = MockEngine { request ->
            asked = request.url.toString() to (request.body as TextContent).text
            respond("""{"state":"stands"}""", HttpStatusCode.OK)
        }
        val provider = SmartyCraftAuthProvider(BridgeClient(HttpClientProvider { HttpClient(engine) }, BridgeConfig(baseUrl = "https://bridge.example")))
        assertEquals(SessionCheck.STANDS, provider.check(held))
        assertEquals("https://bridge.example/v1/session/check" to """{"token":"game-token","uuid":"${held.uuid}"}""", asked)
    }

    /** The sign-in after it was answered out of the cache with the session that is over. */
    @Test
    fun `a session that is over is not what the next sign-in is answered with`() = runTest {
        val provider = provider { path -> HttpStatusCode.OK to if (path.endsWith("/check")) """{"state":"over"}""" else signedIn() }
        val session = provider.signIn()
        assertEquals(SessionCheck.IS_OVER, provider.check(session))
        val asked = calls.get()
        val _ = provider.signIn()
        assertEquals(asked + 1, calls.get(), "the bridge was asked for a new one")
    }
}
