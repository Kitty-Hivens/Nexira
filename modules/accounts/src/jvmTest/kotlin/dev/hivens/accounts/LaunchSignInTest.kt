package dev.hivens.accounts

import dev.hivens.accounts.api.SecondFactorQuestion
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.sessions.api.SignInFailure
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
import kotlinx.coroutines.CompletableDeferred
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
    private val renewing = RenewingProvider("renewing")
    private var signedIn: SessionStore.Signed? = null
    private var reuses = false
    private var offline = false
    private val handedOn = CopyOnWriteArrayList<SessionData>()
    private val registry = AuthProviderRegistry(listOf(provider, DeviceCode, renewing))
    private val signIn = LaunchSignIn(
        store, registry, SessionRenewals(registry) { NOW },
        signedIn = { asked -> signedIn?.takeIf { it.provider == asked } },
        reuses = { reuses },
        offline = { offline },
        renewed = { _, session -> handedOn += session },
    )

    private val stored = SessionData(playerName = "Steve", uuid = "u", accessToken = "old-token", cachedPassword = "secret")
    private val fresh = SessionData(playerName = "Steve", uuid = "u", accessToken = "new-token")
    private val demand get() = TwoFactorRequiredException("uid-7", "Steve")

    private fun opening(): Deferred<SessionAnswer> = scope.async { signIn.open("smartycraft", "Some pack") }

    private fun Deferred<SessionAnswer>.answer(): SessionAnswer = runBlocking { withTimeout(5.seconds) { await() } }

    private fun asked(what: String, matches: (SecondFactorQuestion) -> Boolean = { !it.checking && it.error == null }): SecondFactorQuestion = runBlocking {
        try {
            withTimeout(5.seconds) { checkNotNull(signIn.question.first { it != null && matches(it) }) }
        } catch (e: Exception) {
            throw AssertionError("$what never came: last was ${signIn.question.value}", e)
        }
    }

    @Test
    fun `an account is signed in for the launch, and what is stored follows`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += fresh
        assertEquals(SessionAnswer.Ready(fresh), opening().answer())
        assertEquals("new-token", store.accountFor("smartycraft")?.accessToken)
        assertEquals(listOf(fresh), handedOn.toList(), "and so does who the launcher is signed in as")
        assertEquals(listOf("login Steve"), provider.asked.toList())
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
        asked("the wrong code") { it.error == SignInError(SignInError.WRONG_CODE, "wrong code") && !it.checking }
        signIn.answer("123456")

        assertEquals(SessionAnswer.Ready(unlocked), opening.answer())
        assertNull(signIn.question.value)
        assertEquals(listOf("Steve"), store.marked.toList(), "the account answers to a second factor from here")
        assertEquals(listOf("login Steve", "code 000000 for uid-7", "code 123456 for uid-7"), provider.asked.toList())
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
        asked("the second question") { it.error == SignInError(SignInError.SECOND_FACTOR_EXPIRED, "too late") && !it.checking }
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

    /** A provider asked about a code does not have to notice that nobody waits for it any more. */
    @Test
    fun `a wrong code that is answered after the launch was stopped asks nothing`() {
        store.byProvider["smartycraft"] = stored
        provider.logins += demand
        provider.codes += AuthException(AuthStatus.WRONG_CODE, "wrong code")
        val reached = CountDownLatch(1)
        val release = CountDownLatch(1)
        provider.onCode = {
            reached.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
        val stopped = opening()
        asked("the question")
        signIn.answer("000000")
        assertTrue(reached.await(5, TimeUnit.SECONDS), "the code is with the provider")
        stopped.cancel()
        Thread.sleep(100)
        release.countDown()
        runBlocking { withTimeout(5.seconds) { stopped.join() } }
        assertNull(signIn.question.value)
    }

    @Test
    fun `nobody signed in, nothing to sign in with and no such provider are answers of their own`() {
        assertEquals(SessionAnswer.NoAccount("smartycraft"), opening().answer())
        store.byProvider["smartycraft"] = stored.copy(cachedPassword = null)
        assertEquals(SessionAnswer.NoAccount("smartycraft"), opening().answer())
        assertEquals(SessionAnswer.NoProvider, runBlocking { signIn.open("elyby", "Some pack") })
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `who is signed in and was not kept is played as, and stays unkept`() {
        signedIn = SessionStore.Signed(stored, "smartycraft", kept = false)
        provider.logins += fresh
        assertEquals(SessionAnswer.Ready(fresh), opening().answer())
        assertTrue(store.byProvider.isEmpty())
    }

    @Test
    fun `who is signed in and was not kept is played as before the stored account of the same provider`() {
        val alex = SessionData(playerName = "Alex", uuid = "a", accessToken = "alex-token", cachedPassword = "secret")
        store.byProvider["smartycraft"] = stored
        signedIn = SessionStore.Signed(alex, "smartycraft", kept = false)
        provider.logins += alex.copy(accessToken = "alex-fresh")
        assertEquals("Alex", assertIs<SessionAnswer.Ready>(opening().answer()).session.playerName)
        assertEquals(listOf("login Alex"), provider.asked.toList())
        assertEquals(stored, store.accountFor("smartycraft"), "the stored account is left as it was")
    }

    @Test
    fun `who is signed in with another provider is not played as, whatever their name is`() {
        signedIn = SessionStore.Signed(stored, "microsoft", kept = false)
        assertEquals(SessionAnswer.NoAccount("smartycraft"), opening().answer())
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `the session there is goes to the game, where the person chose so, second factor or not`() {
        reuses = true
        store.byProvider["smartycraft"] = stored.copy(twoFactor = true)
        assertEquals(SessionAnswer.Ready(stored.copy(twoFactor = true)), opening().answer())
        assertTrue(provider.asked.isEmpty())
    }

    @Test
    fun `an account with no password is given as it is stored`() {
        val licensed = SessionData(playerName = "Alex", uuid = "m", accessToken = "licence", refreshToken = "r")
        store.byProvider["microsoft"] = licensed
        assertEquals(SessionAnswer.Ready(licensed.copy(gameUserType = "msa")), runBlocking { signIn.open("microsoft", "Some pack") }, "told as what its provider calls it")
        assertEquals(SessionAnswer.Ready(licensed.copy(gameUserType = "msa")), runBlocking { signIn.open(null, "A pack that names nobody") }, "a licence is asked for by no name")
    }

    private fun licence(runsOutIn: Long, refreshToken: String? = "r") =
        SessionData(playerName = "Alex", uuid = "m", accessToken = "${NOW + runsOutIn}", refreshToken = refreshToken)

    private fun openingLicence(): Deferred<SessionAnswer> = scope.async { signIn.open("renewing", "Some pack") }

    @Test
    fun `a token that lasts the game is given as it is, and one about to run out is renewed and kept`() {
        store.byProvider["renewing"] = licence(DAY)
        assertEquals(SessionAnswer.Ready(licence(DAY)), openingLicence().answer())
        assertTrue(renewing.asked.isEmpty())

        store.byProvider["renewing"] = licence(HOUR)
        renewing.answers += licence(DAY, refreshToken = "r+")
        assertEquals(SessionAnswer.Ready(licence(DAY, refreshToken = "r+")), openingLicence().answer())
        assertEquals(licence(DAY, refreshToken = "r+"), store.accountFor("renewing"))
        assertEquals(licence(DAY, refreshToken = "r+"), handedOn.last())
    }

    @Test
    fun `a renewal that is refused half way keeps the new refresh token, and a token that has run out goes to no game`() {
        val refused = AuthException(AuthStatus.RENEWAL_REFUSED, "invalid_grant")
        store.byProvider["renewing"] = licence(-HOUR)
        renewing.answers += refused
        assertEquals(SessionAnswer.Failed("Alex", SignInFailure.Rejected, refused.message), openingLicence().answer())
        assertEquals(licence(-HOUR, refreshToken = "r+"), store.accountFor("renewing"))
    }

    @Test
    fun `with no network a licence is played as itself, on the token it has`() {
        store.byProvider["renewing"] = licence(-HOUR)
        renewing.answers += AuthException(AuthStatus.INTERNAL_ERROR, "no route", isNetworkError = true)
        assertEquals("m", assertIs<SessionAnswer.Ready>(openingLicence().answer()).session.uuid)
        assertEquals(licence(-HOUR, refreshToken = "r+"), store.accountFor("renewing"))
    }

    @Test
    fun `a renewal that fails leaves the game a token that is still good`() {
        store.byProvider["renewing"] = licence(HOUR)
        renewing.answers += AuthException(AuthStatus.INTERNAL_ERROR, "no route", isNetworkError = true)
        assertEquals(licence(HOUR).accessToken, assertIs<SessionAnswer.Ready>(openingLicence().answer()).session.accessToken)
    }

    @Test
    fun `a session that has run out with nothing to renew it is no session`() {
        store.byProvider["renewing"] = licence(-HOUR, refreshToken = null)
        assertEquals(SessionAnswer.Failed("Alex", SignInFailure.Rejected, null), openingLicence().answer())
    }

    @Test
    fun `two that need a renewal at once share one`() {
        store.byProvider["renewing"] = licence(-HOUR)
        renewing.held = CompletableDeferred()
        renewing.answers += licence(DAY, refreshToken = "r+")
        val both = listOf(openingLicence(), openingLicence())
        Thread.sleep(100)
        renewing.held?.complete(Unit)
        for (one in both) assertEquals(SessionAnswer.Ready(licence(DAY, refreshToken = "r+")), one.answer())
        assertEquals(listOf("r"), renewing.asked.toList())
    }

    @Test
    fun `offline mode renews nothing`() {
        offline = true
        store.byProvider["renewing"] = licence(-HOUR)
        assertEquals(SessionAnswer.Ready(licence(-HOUR)), openingLicence().answer())
        assertTrue(renewing.asked.isEmpty())
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val HOUR = 60 * 60 * 1000L
        const val DAY = 24 * HOUR
    }

    private object DeviceCode : AuthProvider {
        override val id = "microsoft"
        override val displayName = "Microsoft"
        override val gameUserType = "msa"
        override val licensed = true
        override val capabilities = AuthCapabilities(supports2FA = false, supportsDeviceCode = true)
        override suspend fun login(username: String, password: String): SessionData = error("it takes no password")
        override suspend fun completeTwoFactor(username: String, password: String, continuation: String, code: String): SessionData =
            error("it has no code")
    }
}
