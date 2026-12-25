package dev.hivens.accounts

import dev.hivens.accounts.api.SecondFactorQuestion
import dev.hivens.auth.AuthCapabilities
import dev.hivens.auth.AuthException
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.AuthStatus
import dev.hivens.auth.SessionAnswer
import dev.hivens.auth.SessionData
import dev.hivens.auth.SignInFailure
import dev.hivens.auth.TwoFactorRequiredException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** A launch asks once who plays, and the accounts answer it: by the store, by a login, by a code the person gives. */
class LaunchSignInTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private val store = MemoryAccounts()
    private val provider = ScriptedProvider()
    private var signedIn: SessionData? = null
    private var reuses = false
    private val signIn = LaunchSignIn(store, AuthProviderRegistry(listOf(provider, DeviceCode)), { signedIn }, { reuses })

    private val stored = SessionData(playerName = "Steve", uuid = "u", accessToken = "old-token", cachedPassword = "secret")
    private val fresh = SessionData(playerName = "Steve", uuid = "u", accessToken = "new-token")
    private val demand get() = TwoFactorRequiredException("uid-7", "Steve")

    private fun opening(): Deferred<SessionAnswer> = scope.async { signIn.open("smartycraft", "Industrial", "Some pack") }

    private fun Deferred<SessionAnswer>.answer(): SessionAnswer = runBlocking { withTimeout(5.seconds) { await() } }

    private fun asked(what: String, matches: (SecondFactorQuestion) -> Boolean = { !it.checking && it.error == null }): SecondFactorQuestion = runBlocking {
        try {
            withTimeout(5.seconds) { checkNotNull(signIn.question.first { it != null && matches(it) }) }
        } catch (e: Exception) {
            throw AssertionError("$what never came: last was ${signIn.question.value}", e)
        }
    }

    @Test
    fun `an account is signed in for the server, and what is stored follows`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += fresh
        assertEquals(SessionAnswer.Ready(fresh), opening().answer())
        assertEquals("new-token", store.accountFor("smartycraft")?.accessToken)
        assertEquals(listOf("login Steve@Industrial"), provider.asked.toList())
    }

    @Test
    fun `a wrong code is asked for again, and the right one is the session`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += demand
        provider.codes += AuthException(AuthStatus.WRONG_CODE, "wrong code")
        val unlocked = fresh.copy(twoFactor = true)
        provider.codes += unlocked
        val opening = opening()

        assertEquals(SecondFactorQuestion("Some pack", "smartycraft"), asked("the question"))
        signIn.answer("000000")
        asked("the wrong code") { it.error == "wrong code" && !it.checking }
        signIn.answer("123456")

        assertEquals(SessionAnswer.Ready(unlocked), opening.answer())
        assertNull(signIn.question.value)
        assertEquals(listOf("Steve"), store.marked.toList(), "the account answers to a second factor from here")
        assertEquals(listOf("login Steve@Industrial", "code 000000 for uid-7", "code 123456 for uid-7"), provider.asked.toList())
    }

    /** It used to fail the same way for every code after it, until the dialog was closed. */
    @Test
    fun `a code that came too late is asked for anew after another login`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += demand
        provider.codes += AuthException(AuthStatus.TWO_FACTOR_EXPIRED, "too late")
        provider.logins += TwoFactorRequiredException("uid-8", "Steve")
        provider.codes += fresh.copy(twoFactor = true)
        val opening = opening()

        asked("the question")
        signIn.answer("111111")
        asked("the second question") { it.error == "too late" && !it.checking }
        signIn.answer("222222")

        assertIs<SessionAnswer.Ready>(opening.answer())
        assertEquals("code 222222 for uid-8", provider.asked.last())
    }

    @Test
    fun `an account that no longer asks is released, and one answered from the provider's own cache is not`() {
        store.byProvider["smartycraft"] = stored.copy(twoFactor = true)
        provider.logins += fresh.copy(twoFactor = true)
        assertIs<SessionAnswer.Ready>(opening().answer())
        assertTrue(store.cleared.isEmpty())

        provider.logins += fresh
        assertIs<SessionAnswer.Ready>(opening().answer())
        assertEquals(listOf("Steve"), store.cleared.toList())
    }

    /** A guarded account with no network did nothing at all: the launch was given up in silence. */
    @Test
    fun `why there is no session is told apart, for a guarded account too`() {
        store.byProvider["smartycraft"] = stored.copy(twoFactor = true)
        val network = AuthException(AuthStatus.INTERNAL_ERROR, "no route", isNetworkError = true)
        val causes = listOf(
            network to SignInFailure.Unreachable,
            AuthException(AuthStatus.PASSWORD, "wrong password") to SignInFailure.Rejected,
            AuthException(AuthStatus.INTERNAL_ERROR, "boom") to SignInFailure.Unknown,
            IOException("disk") to SignInFailure.Unknown,
        )
        for ((failure, cause) in causes) {
            provider.logins += failure
            assertEquals(SessionAnswer.Failed("Steve", cause, failure.message), opening().answer())
        }
    }

    @Test
    fun `giving the code up is an answer, and a stopped launch takes its question away`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += demand
        val givenUp = opening()
        asked("the question")
        signIn.dismiss()
        assertEquals(SessionAnswer.GivenUp, givenUp.answer())
        assertNull(signIn.question.value)

        provider.logins += demand
        val stopped = opening()
        asked("the next question")
        runBlocking { withTimeout(5.seconds) { stopped.cancelAndJoin() } }
        assertNull(signIn.question.value)
    }

    @Test
    fun `nobody signed in, nothing to sign in with and no such provider are answers of their own`() {
        assertEquals(SessionAnswer.NoAccount, opening().answer())
        store.byProvider["smartycraft"] = stored.copy(cachedPassword = null)
        assertEquals(SessionAnswer.NoAccount, opening().answer())
        assertEquals(SessionAnswer.NoProvider, runBlocking { signIn.open("elyby", null, "Some pack") })
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `who is signed in and was not kept is played as, and stays unkept`() {
        signedIn = stored
        provider.logins += fresh
        assertEquals(SessionAnswer.Ready(fresh), opening().answer())
        assertTrue(store.byProvider.isEmpty())
    }

    @Test
    fun `the session there is goes for the server asked, where the person chose so, second factor or not`() {
        reuses = true
        store.byProvider["smartycraft"] = stored.copy(twoFactor = true)
        assertEquals(SessionAnswer.Ready(stored.copy(twoFactor = true, serverId = "Industrial")), opening().answer())
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `an account with no password is given as it is stored`() {
        val licensed = SessionData(playerName = "Alex", uuid = "m", accessToken = "licence", refreshToken = "r")
        store.byProvider["microsoft"] = licensed
        assertEquals(SessionAnswer.Ready(licensed), runBlocking { signIn.open("microsoft", null, "Some pack") })
    }

    private object DeviceCode : AuthProvider {
        override val id = "microsoft"
        override val displayName = "Microsoft"
        override val capabilities = AuthCapabilities(supports2FA = false, supportsDeviceCode = true)
        override suspend fun login(username: String, password: String, serverId: String): SessionData = error("it takes no password")
        override suspend fun completeTwoFactor(username: String, password: String, serverId: String, continuation: String, code: String): SessionData =
            error("it has no code")
    }
}
