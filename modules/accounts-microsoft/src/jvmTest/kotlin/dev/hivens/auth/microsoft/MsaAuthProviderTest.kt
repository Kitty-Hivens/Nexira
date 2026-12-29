package dev.hivens.auth.microsoft

import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MsaAuthProviderTest {

    private val deviceJson =
        """{"device_code":"DEV","user_code":"ABCD-EFGH","verification_uri":"https://microsoft.com/link","expires_in":900,"interval":1}"""
    private val tokenJson =
        """{"access_token":"MSA_AT","refresh_token":"MSA_RT","expires_in":3600}"""
    private val xblJson = """{"Token":"XBL_TOK","DisplayClaims":{"xui":[{"uhs":"USERHASH"}]}}"""
    private val xstsJson = """{"Token":"XSTS_TOK","DisplayClaims":{"xui":[{"uhs":"USERHASH"}]}}"""
    private val mcJson = """{"access_token":"MC_TOKEN","token_type":"Bearer","expires_in":86400}"""
    private val profileJson = """{"id":"11112222333344445555666677778888","name":"TestGamer"}"""

    private fun json(body: String, status: HttpStatusCode) =
        Pair(ByteReadChannel(body.toByteArray()), status)

    private fun provider(engine: MockEngine) =
        MsaAuthProvider(HttpClientProvider { HttpClient(engine) }, clientId = "test-client")

    /** Routes every MSA endpoint to a happy response; [tokenError] (if set) is returned
     *  for the FIRST token poll, success afterward. */
    private fun happyEngine(tokenError: String? = null): MockEngine {
        var tokenPolls = 0
        return MockEngine { req ->
            val (channel, status) = when (req.url.encodedPath) {
                "/consumers/oauth2/v2.0/devicecode" -> json(deviceJson, HttpStatusCode.OK)
                "/consumers/oauth2/v2.0/token" -> {
                    tokenPolls++
                    if (tokenError != null && tokenPolls == 1) json("""{"error":"$tokenError"}""", HttpStatusCode.BadRequest)
                    else json(tokenJson, HttpStatusCode.OK)
                }
                "/user/authenticate" -> json(xblJson, HttpStatusCode.OK)
                "/xsts/authorize" -> json(xstsJson, HttpStatusCode.OK)
                "/authentication/login_with_xbox" -> json(mcJson, HttpStatusCode.OK)
                "/minecraft/profile" -> json(profileJson, HttpStatusCode.OK)
                else -> json("not found", HttpStatusCode.NotFound)
            }
            respond(channel, status, headersOf("Content-Type", "application/json"))
        }
    }

    /** A provider over services that answer [answers] by path and nothing else. */
    private fun answering(vararg answers: Pair<String, Pair<ByteReadChannel, HttpStatusCode>>): MsaAuthProvider {
        val byPath = answers.toMap()
        return provider(MockEngine { req ->
            val (channel, status) = byPath[req.url.encodedPath] ?: json("nf", HttpStatusCode.NotFound)
            respond(channel, status, headersOf("Content-Type", "application/json"))
        })
    }

    @Test
    fun `the game is told a Microsoft account is one`() = assertEquals("msa", provider(happyEngine()).gameUserType)

    @Test
    fun `device code request returns the user code and verification url`() = runTest {
        val challenge = provider(happyEngine()).requestDeviceCode()
        assertEquals("ABCD-EFGH", challenge.userCode)
        assertEquals("https://microsoft.com/link", challenge.verificationUri)
        assertEquals("DEV", challenge.deviceCode)
        assertEquals(1, challenge.intervalSeconds)
    }

    @Test
    fun `happy path yields a Minecraft session with refresh token`() = runTest {
        val p = provider(happyEngine())
        val session = p.awaitToken(p.requestDeviceCode())
        assertEquals("TestGamer", session.playerName)
        assertEquals("11112222333344445555666677778888", session.uuid)
        assertEquals("MC_TOKEN", session.accessToken)
        assertEquals("MSA_RT", session.refreshToken)
        assertFalse(session.offline)
    }

    /** What each request carried, by its address, for an application of [clientId]. */
    private fun asked(clientId: String): Pair<MsaAuthProvider, Map<String, String>> {
        val bodies = LinkedHashMap<String, String>()
        val engine = MockEngine { req ->
            bodies[req.url.host + req.url.encodedPath] = (req.body as? TextContent)?.text.orEmpty()
            val body = when (req.url.encodedPath) {
                "/oauth20_connect.srf", "/consumers/oauth2/v2.0/devicecode" -> deviceJson
                "/oauth20_token.srf", "/consumers/oauth2/v2.0/token" -> tokenJson
                "/user/authenticate" -> xblJson
                "/xsts/authorize" -> xstsJson
                "/authentication/login_with_xbox" -> mcJson
                else -> profileJson
            }
            respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
        }
        return MsaAuthProvider(HttpClientProvider { HttpClient(engine) }, clientId) to bodies
    }

    @Test
    fun `an application from before Azure signs in where it is known`() = runTest {
        val (p, bodies) = asked(MsaConfig.MINECRAFT_CLIENT_ID)
        val session = p.awaitToken(p.requestDeviceCode())
        val renewed = p.refresh(checkNotNull(session.refreshToken)) {}

        assertEquals("TestGamer", renewed.playerName)
        assertEquals(emptyList(), bodies.keys.filter { "microsoftonline" in it }, "Azure has never heard of such an id")
        val code = checkNotNull(bodies["login.live.com/oauth20_connect.srf"])
        assertTrue("response_type=device_code" in code && "MBI_SSL" in code, code)
        assertTrue("grant_type=refresh_token" in checkNotNull(bodies["login.live.com/oauth20_token.srf"]))
        assertTrue("\"RpsTicket\":\"t=MSA_AT\"" in checkNotNull(bodies["user.auth.xboxlive.com/user/authenticate"]))
    }

    @Test
    fun `an application of Azure signs in there as it did`() = runTest {
        val (p, bodies) = asked("00000000-0000-0000-0000-00000000000a")
        val _ = p.awaitToken(p.requestDeviceCode())

        assertEquals(emptyList(), bodies.keys.filter { "login.live.com" in it })
        assertFalse("response_type" in checkNotNull(bodies["login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"]))
        assertTrue("\"RpsTicket\":\"d=MSA_AT\"" in checkNotNull(bodies["user.auth.xboxlive.com/user/authenticate"]))
    }

    @Test
    fun `authorization_pending is polled through to success`() = runTest {
        val p = provider(happyEngine(tokenError = "authorization_pending"))
        assertEquals("TestGamer", p.awaitToken(p.requestDeviceCode()).playerName)
    }

    /** A phone takes the network from the launcher while the person types the code in the browser, and the sign-in ended there. */
    @Test
    fun `a network that goes away while the code is typed, or as it is answered, does not lose the sign-in`() = runTest {
        val happy = happyEngine(tokenError = "authorization_pending")
        val away = ArrayDeque(listOf("/consumers/oauth2/v2.0/token", "/consumers/oauth2/v2.0/token", "/user/authenticate", "/minecraft/profile"))
        val p = provider(MockEngine { req ->
            if (away.firstOrNull() == req.url.encodedPath) {
                val _ = away.removeFirst()
                throw IOException("Unable to resolve host")
            }
            happy.config.requestHandlers.single()(this, req)
        })
        assertEquals("TestGamer", p.awaitToken(p.requestDeviceCode()).playerName)
        assertTrue(away.isEmpty(), "still to fail: $away")
    }

    @Test
    fun `a service that is down while the code is typed is asked again`() = runTest {
        var polls = 0
        val happy = happyEngine()
        val p = provider(MockEngine { req ->
            if (req.url.encodedPath == "/consumers/oauth2/v2.0/token" && polls++ < 2) respond("busy", HttpStatusCode.ServiceUnavailable)
            else happy.config.requestHandlers.single()(this, req)
        })
        assertEquals("TestGamer", p.awaitToken(p.requestDeviceCode()).playerName)
    }

    @Test
    fun `slow_down is honored then completes`() = runTest {
        val p = provider(happyEngine(tokenError = "slow_down"))
        assertEquals("TestGamer", p.awaitToken(p.requestDeviceCode()).playerName)
    }

    @Test
    fun `expired token fails`() = runTest {
        val engine = MockEngine { req ->
            val (channel, status) = when (req.url.encodedPath) {
                "/consumers/oauth2/v2.0/devicecode" -> json(deviceJson, HttpStatusCode.OK)
                "/consumers/oauth2/v2.0/token" -> json("""{"error":"expired_token"}""", HttpStatusCode.BadRequest)
                else -> json("nf", HttpStatusCode.NotFound)
            }
            respond(channel, status, headersOf("Content-Type", "application/json"))
        }
        val p = provider(engine)
        assertFailsWith<AuthException> { p.awaitToken(p.requestDeviceCode()) }
    }

    @Test
    fun `XSTS no-Xbox-account fails with a clear message`() = runTest {
        val engine = MockEngine { req ->
            val (channel, status) = when (req.url.encodedPath) {
                "/consumers/oauth2/v2.0/devicecode" -> json(deviceJson, HttpStatusCode.OK)
                "/consumers/oauth2/v2.0/token" -> json(tokenJson, HttpStatusCode.OK)
                "/user/authenticate" -> json(xblJson, HttpStatusCode.OK)
                "/xsts/authorize" -> json("""{"XErr":2148916233}""", HttpStatusCode.Unauthorized)
                else -> json("nf", HttpStatusCode.NotFound)
            }
            respond(channel, status, headersOf("Content-Type", "application/json"))
        }
        val p = provider(engine)
        val ex = assertFailsWith<AuthException> { p.awaitToken(p.requestDeviceCode()) }
        assertEquals(true, ex.message?.contains("Xbox", ignoreCase = true))
        assertEquals(AuthStatus.NO_PROFILE to "https://www.xbox.com", ex.status to ex.page, "and where to make one")
    }

    @Test
    fun `no Minecraft entitlement fails`() = runTest {
        val engine = MockEngine { req ->
            val (channel, status) = when (req.url.encodedPath) {
                "/consumers/oauth2/v2.0/devicecode" -> json(deviceJson, HttpStatusCode.OK)
                "/consumers/oauth2/v2.0/token" -> json(tokenJson, HttpStatusCode.OK)
                "/user/authenticate" -> json(xblJson, HttpStatusCode.OK)
                "/xsts/authorize" -> json(xstsJson, HttpStatusCode.OK)
                "/authentication/login_with_xbox" -> json(mcJson, HttpStatusCode.OK)
                "/minecraft/profile" -> json("", HttpStatusCode.NotFound)
                else -> json("nf", HttpStatusCode.NotFound)
            }
            respond(channel, status, headersOf("Content-Type", "application/json"))
        }
        val p = provider(engine)
        assertEquals(AuthStatus.NO_GAME, assertFailsWith<AuthException> { p.awaitToken(p.requestDeviceCode()) }.status)
    }

    @Test
    fun `refresh re-runs the exchange and returns a session`() = runTest {
        val rotated = mutableListOf<String>()
        val session = provider(happyEngine()).refresh("OLD_RT") { rotated += it }
        assertEquals("TestGamer", session.playerName)
        assertEquals("MC_TOKEN", session.accessToken)
        assertEquals("MSA_RT", session.refreshToken)
        assertEquals(listOf("MSA_RT"), rotated)
    }

    @Test
    fun `the rotated refresh token is told before the exchange that fails after it`() = runTest {
        val rotated = mutableListOf<String>()
        val p = answering("/consumers/oauth2/v2.0/token" to json(tokenJson, HttpStatusCode.OK))
        assertFailsWith<AuthException> { p.refresh("OLD_RT") { rotated += it } }
        assertEquals(listOf("MSA_RT"), rotated)
    }

    @Test
    fun `a refresh that was refused, one that failed and one that reached nobody are told apart`() = runTest {
        suspend fun failing(p: MsaAuthProvider) = assertFailsWith<AuthException> { p.refresh("OLD_RT") {} }
        val token = "/consumers/oauth2/v2.0/token"
        assertEquals(AuthStatus.RENEWAL_REFUSED, failing(answering(token to json("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest))).status)
        val down = failing(answering(token to json("<html>", HttpStatusCode.ServiceUnavailable)))
        assertEquals(AuthStatus.OTHER to false, down.status to down.isNetworkError)
        assertTrue(failing(provider(MockEngine { throw IOException("no route") })).isNetworkError)
    }

    /** The decoder quotes the answer it could not read, and these answers are tokens. */
    @Test
    fun `an answer that cannot be read is not quoted by the failure`() = runTest {
        val p = answering("/consumers/oauth2/v2.0/token" to json("""{"refresh_token":"MSA_RT","access_token":["MSA_AT"]}""", HttpStatusCode.OK))
        val printed = assertFailsWith<AuthException> { p.refresh("OLD_RT") {} }.stackTraceToString()
        assertFalse("MSA_" in printed, printed)
    }

    @Test
    fun `when a token runs out is read off the token, and one that does not say answers nothing`() {
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"x","exp":1700000000}""".toByteArray())
        val p = provider(happyEngine())
        assertEquals(1_700_000_000_000L, p.expiresAt(SessionData(accessToken = "head.$claims.sign")))
        assertNull(p.expiresAt(SessionData(accessToken = "opaque")))
    }

    @Test
    fun `login and completeTwoFactor are unsupported`() = runTest {
        val p = provider(happyEngine())
        assertFailsWith<UnsupportedOperationException> { p.login("u", "p") }
        assertFailsWith<UnsupportedOperationException> { p.completeTwoFactor("u", "p", "uid", "000000") }
    }
}
