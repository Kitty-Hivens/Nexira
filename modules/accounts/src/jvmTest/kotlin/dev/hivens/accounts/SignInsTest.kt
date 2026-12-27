package dev.hivens.accounts

import dev.hivens.accounts.api.AccountRef
import dev.hivens.accounts.api.AccountRemoval
import dev.hivens.accounts.api.DeviceCodeSignIn
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.RemovalOutcome
import dev.hivens.accounts.api.RemovalView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SignInCode
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.core.data.SettingsData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * Signing in by hand, through what the accounts module offers a widget: the flow says
 * where a sign-in stands and why it failed, and nothing else leaves the module.
 */
class SignInsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private inner class Accounts(settings: SettingsData = SettingsData()) {
        val store = MemoryAccounts()
        val settings = MemorySettings(settings)
        val troubles = RecordingTroubles()
        val provider = ScriptedProvider()
        val registry = AuthProviderRegistry(listOf(provider, RenewingProvider(), NameOnly()))
        val directory = AccountDirectory(store, this.settings, { _, write -> write() }, scope)
        val session = SessionStore(
            store, this.settings, registry, SessionRenewals(registry), troubles, scope, directory::refresh,
        )
        val signIns = SignIns(
            registry  = registry,
            accounts  = store,
            settings  = this.settings,
            session   = session,
            directory = directory,
            scope     = scope,
        )

        init {
            await(session.state, "the startup sign-in") { it !is SessionState.Resolving }
        }

        fun password(login: String, password: String, remember: Boolean = true) =
            signIns.password(PasswordSignIn("smartycraft", login, password, remember))
    }

    private fun <T> await(flow: StateFlow<T>, what: String, predicate: (T) -> Boolean): T = runBlocking {
        try {
            withTimeout(5.seconds) { flow.first(predicate) }
        } catch (e: Exception) {
            throw AssertionError("$what never came: last was ${flow.value}", e)
        }
    }

    private fun SessionState.name(): String? = (this as? SessionState.SignedIn)?.session?.name

    private val steve = SessionData(playerName = "Steve", uuid = "", accessToken = "token-token-token")

    @Test
    fun `a name and a password sign in, keep the account when asked, and leave no flow behind`() {
        val accounts = Accounts()
        accounts.provider.logins += steve
        accounts.password("Steve", "secret")
        await(accounts.session.state, "the sign-in") { it.name() == "Steve" }
        assertEquals(steve, accounts.store.accountFor("smartycraft"), "kept")
        // Waited for, not read: the sign-in signs the launcher in first and clears the form after, so a reader that
        // woke on the session alone can be standing in the gap between the two.
        await(accounts.signIns.flows, "the form to clear") { it.isEmpty() }
        assertEquals(listOf("login Steve"), accounts.provider.asked.toList())
        await(accounts.directory.list, "the list read again") { it?.map { a -> a.name } == listOf("Steve") }
    }

    @Test
    fun `a sign-in not kept still signs the launcher in`() {
        val accounts = Accounts()
        accounts.provider.logins += steve
        accounts.password("Steve", "secret", remember = false)
        await(accounts.session.state, "the sign-in") { it.name() == "Steve" }
        assertNull(accounts.store.accountFor("smartycraft"), "not kept")
    }

    @Test
    fun `a sign-in not kept is who the launcher is signed in as, whatever accounts are stored`() {
        val accounts = Accounts(SettingsData(preferredFaceProvider = "microsoft"))
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.provider.logins += steve
        accounts.password("Steve", "secret", remember = false)
        await(accounts.session.state, "the sign-in") { it is SessionState.SignedIn }
        assertEquals("Steve", accounts.session.state.value.name())
        assertNull(accounts.store.accountFor("smartycraft"), "not kept")
    }

    @Test
    fun `a sign-in not kept is of the provider it was made with, though another has an account of that name`() {
        val accounts = Accounts()
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Steve", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.provider.logins += steve
        accounts.password("Steve", "secret", remember = false)
        await(accounts.session.state, "the sign-in") { it is SessionState.SignedIn }
        assertEquals(false, accounts.session.signedIn("smartycraft")?.kept)
        assertNull(accounts.session.signedIn("microsoft"))
        assertEquals("smartycraft", accounts.session.providerOf(steve), "a name alone is no match")
    }

    @Test
    fun `a session got since is what the signed-in account goes on with, and nobody else's`() {
        val accounts = Accounts()
        accounts.session.signIn(steve.copy(cachedPassword = "secret"), "smartycraft", kept = false)
        accounts.session.renewed("microsoft", steve.copy(accessToken = "of-another-provider"))
        accounts.session.renewed("smartycraft", steve.copy(playerName = "Alex", accessToken = "of-another-account"))
        assertEquals("token-token-token", accounts.session.session?.accessToken)
        accounts.session.renewed("smartycraft", steve.copy(accessToken = "fresh"))
        assertEquals(steve.copy(accessToken = "fresh", cachedPassword = "secret"), accounts.session.session)
        assertEquals(false, accounts.session.signedIn("smartycraft")?.kept)
    }

    @Test
    fun `the start renews the stored account over itself, with the new refresh token`() {
        val store = MemoryAccounts()
        val renewing = RenewingProvider()
        val stored = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", accessToken = "old", refreshToken = "r")
        store.byProvider["microsoft"] = stored
        renewing.answers += stored.copy(accessToken = "fresh", refreshToken = "r+")
        val registry = AuthProviderRegistry(listOf(ScriptedProvider(), renewing))
        val session = SessionStore(
            store, MemorySettings(), registry, SessionRenewals(registry), RecordingTroubles(), scope,
        )
        await(session.state, "the start") { it is SessionState.SignedIn }
        assertEquals("fresh", session.signedIn("microsoft")?.session?.accessToken)
        assertEquals(stored.copy(accessToken = "fresh", refreshToken = "r+"), store.accountFor("microsoft"))
    }

    /** It was signed out, and Play asked for a sign-in that needs the same network. */
    @Test
    fun `with no network the start is signed in as the stored account, and a sign-out then stays`() {
        val store = MemoryAccounts()
        val provider = ScriptedProvider()
        store.byProvider["smartycraft"] = steve.copy(cachedPassword = "secret")
        provider.logins += AuthException(AuthStatus.OTHER, "no route", isNetworkError = true)
        val registry = AuthProviderRegistry(listOf(provider))
        val session = SessionStore(store, MemorySettings(), registry, SessionRenewals(registry), RecordingTroubles(), scope)
        await(session.state, "the start") { it !is SessionState.Resolving }
        assertEquals("Steve", session.state.value.name())
        assertEquals(true, session.signedIn("smartycraft")?.kept)

        runBlocking { session.signOut().join() }
        assertEquals(SessionState.SignedOut, session.state.value)
    }

    /** Every pack asked for a sign-in, though the account it is played as was kept and good. */
    @Test
    fun `a stored account that is refused leaves the start to the account of another provider`() {
        val store = MemoryAccounts()
        val refusing = ScriptedProvider()
        val renewing = RenewingProvider()
        val alex = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", accessToken = "old", refreshToken = "r")
        store.byProvider["smartycraft"] = steve.copy(cachedPassword = "changed-since")
        store.byProvider["microsoft"] = alex
        refusing.logins += AuthException(AuthStatus.WRONG_PASSWORD, "Wrong password")
        renewing.answers += alex.copy(accessToken = "fresh", refreshToken = "r+")
        val settings = MemorySettings(SettingsData(preferredFaceProvider = "smartycraft"))
        val registry = AuthProviderRegistry(listOf(refusing, renewing, NameOnly()))
        val session = SessionStore(store, settings, registry, SessionRenewals(registry), RecordingTroubles(), scope)
        await(session.state, "the start") { it !is SessionState.Resolving }
        assertEquals("fresh", session.signedIn("microsoft")?.session?.accessToken)
        assertEquals(listOf("login Steve"), refusing.asked.toList(), "asked once")
        assertEquals("changed-since", store.accountFor("smartycraft")?.cachedPassword, "the refused account stays stored")
        assertEquals("smartycraft", settings.current.preferredFaceProvider, "and stays the one the person chose")
    }

    @Test
    fun `with every stored account refused the start is signed out`() {
        val store = MemoryAccounts()
        val providers = listOf("first", "second").map { id ->
            store.byProvider[id] = steve.copy(playerName = id, cachedPassword = "changed-since")
            ScriptedProvider(id).apply { logins += AuthException(AuthStatus.WRONG_PASSWORD, "Wrong password") }
        }
        val registry = AuthProviderRegistry(providers)
        val settings = MemorySettings(SettingsData(preferredFaceProvider = "second"))
        val session = SessionStore(store, settings, registry, SessionRenewals(registry), RecordingTroubles(), scope)
        await(session.state, "the start") { it !is SessionState.Resolving }
        assertEquals(SessionState.SignedOut, session.state.value)
        assertEquals(listOf("login first", "login second"), providers.flatMap { it.asked })
    }

    @Test
    fun `a sign-in lands on the face the person chose, not on the account just added`() {
        val accounts = Accounts(SettingsData(preferredFaceProvider = "microsoft"))
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.provider.logins += steve
        accounts.password("Steve", "secret")
        await(accounts.session.state, "the sign-in") { it is SessionState.SignedIn }
        val signed = assertIs<SessionState.SignedIn>(accounts.session.state.value).session
        assertEquals("Alex", signed.name)
        assertEquals("microsoft", signed.providerKey)
    }

    @Test
    fun `a blank field fails as empty and asks the provider nothing`() {
        val accounts = Accounts()
        accounts.password("Steve", " ")
        assertEquals(SignInFlow.Failed(SignInError(SignInError.EMPTY)), accounts.signIns.flows.value["smartycraft"])
        assertTrue(accounts.provider.asked.isEmpty())
    }

    @Test
    fun `a provider this build does not carry fails as unavailable`() {
        val accounts = Accounts()
        accounts.signIns.password(PasswordSignIn("elsewhere", "Steve", "secret", remember = true))
        assertEquals(SignInFlow.Failed(SignInError(SignInError.UNAVAILABLE)), accounts.signIns.flows.value["elsewhere"])
        assertTrue(accounts.provider.asked.isEmpty())
    }

    @Test
    fun `a refusal says why in a word, with the provider's own words beside it`() {
        val refusals = listOf(
            AuthException(AuthStatus.WRONG_PASSWORD, "API: Wrong password") to SignInError(SignInError.WRONG_PASSWORD, "Wrong password"),
            AuthException(AuthStatus.UNKNOWN_LOGIN, "User not found") to SignInError(SignInError.UNKNOWN_LOGIN, "User not found"),
            AuthException(AuthStatus.NOT_ACTIVATED, "Not activated") to SignInError(SignInError.NOT_ACTIVATED, "Not activated"),
            AuthException(AuthStatus.OTHER, "Virtual account") to SignInError(SignInError.REJECTED, "Virtual account"),
            AuthException(AuthStatus.OTHER, "no route", isNetworkError = true) to SignInError(SignInError.UNREACHABLE, "no route"),
            IllegalStateException("boom") to SignInError(SignInError.FAILED, "boom"),
        )
        for ((failure, error) in refusals) {
            val accounts = Accounts()
            accounts.provider.logins += failure
            accounts.password("Steve", "secret")
            val flow = await(accounts.signIns.flows, "the refusal") { it["smartycraft"] is SignInFlow.Failed }["smartycraft"]
            assertEquals(SignInFlow.Failed(error), flow)
            assertIs<SessionState.SignedOut>(accounts.session.state.value)
        }
    }

    @Test
    fun `a line for the log carries a refusal's words and none of a failure nobody foresaw`() {
        assertEquals("WRONG_PASSWORD (Invalid password)", signInLineOf(AuthException(AuthStatus.WRONG_PASSWORD, "Invalid password")))
        assertEquals("IllegalStateException", signInLineOf(IllegalStateException("JSON input: {token: abc}")))
    }

    @Test
    fun `a second factor is asked for, a wrong code says so, and the right one signs in`() {
        val accounts = Accounts()
        accounts.provider.logins += TwoFactorRequiredException("uid-1")
        accounts.provider.codes += AuthException(AuthStatus.WRONG_CODE, "wrong")
        accounts.provider.codes += steve.copy(twoFactor = true)
        accounts.password("Steve", "secret")
        await(accounts.signIns.flows, "the question") { it["smartycraft"] == SignInFlow.SecondFactor() }

        accounts.signIns.code(SignInCode("smartycraft", "000000"))
        await(accounts.signIns.flows, "the wrong code") {
            it["smartycraft"] == SignInFlow.SecondFactor(error = SignInError(SignInError.WRONG_CODE, "wrong"))
        }
        accounts.signIns.code(SignInCode("smartycraft", "123456"))
        await(accounts.session.state, "the sign-in") { it.name() == "Steve" }
        assertEquals(listOf("login Steve", "code 000000 for uid-1", "code 123456 for uid-1"), accounts.provider.asked.toList())
        await(accounts.signIns.flows, "the form to clear") { it.isEmpty() }
        accounts.signIns.code(SignInCode("smartycraft", "123456"))
        assertEquals(3, accounts.provider.asked.size, "a sign-in that ended holds nothing a code could finish")
    }

    @Test
    fun `a second factor the provider let lapse sends the form back to the start`() {
        val accounts = Accounts()
        accounts.provider.logins += TwoFactorRequiredException("uid-1")
        accounts.provider.codes += AuthException(AuthStatus.TWO_FACTOR_EXPIRED, "expired")
        accounts.password("Steve", "secret")
        await(accounts.signIns.flows, "the question") { it["smartycraft"] is SignInFlow.SecondFactor }
        accounts.signIns.code(SignInCode("smartycraft", "123456"))
        await(accounts.signIns.flows, "the lapse") {
            it["smartycraft"] == SignInFlow.Failed(SignInError(SignInError.SECOND_FACTOR_EXPIRED, "expired"))
        }
        accounts.signIns.code(SignInCode("smartycraft", "123456"))
        assertEquals(2, accounts.provider.asked.size, "a code with no sign-in waiting for it asks nothing")
    }

    @Test
    fun `a provider that cannot answer a second factor says so instead of asking`() {
        val accounts = Accounts()
        val plain = ScriptedProvider(secondFactor = false)
        plain.logins += TwoFactorRequiredException("uid-1")
        val signIns = SignIns(
            AuthProviderRegistry(listOf(plain)), accounts.store, accounts.settings,
            accounts.session, accounts.directory, scope,
        )
        signIns.password(PasswordSignIn("smartycraft", "Steve", "secret", remember = true))
        await(signIns.flows, "the refusal") {
            it["smartycraft"] == SignInFlow.Failed(SignInError(SignInError.SECOND_FACTOR_UNSUPPORTED))
        }
    }

    @Test
    fun `cancelling a sign-in forgets how it ended`() {
        val accounts = Accounts()
        accounts.provider.logins += TwoFactorRequiredException("uid-1")
        accounts.password("Steve", "secret")
        await(accounts.signIns.flows, "the question") { it["smartycraft"] is SignInFlow.SecondFactor }
        accounts.signIns.cancel("smartycraft")
        assertTrue(accounts.signIns.flows.value.isEmpty())
        accounts.signIns.code(SignInCode("smartycraft", "123456"))
        assertEquals(1, accounts.provider.asked.size, "the cancelled sign-in takes no code")
    }

    @Test
    fun `a device-code sign-in in a build with no such provider fails as unavailable`() {
        val accounts = Accounts()
        accounts.signIns.deviceCode(DeviceCodeSignIn("elsewhere"))
        assertEquals(SignInFlow.Failed(SignInError(SignInError.UNAVAILABLE)), accounts.signIns.flows.value["elsewhere"])
    }

    @Test
    fun `removing one of two accounts moves the launcher to the other`() {
        val accounts = Accounts()
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.store.byProvider["smartycraft"] = steve
        accounts.directory.playAs(AccountRef("microsoft", "0123456789abcdef0123456789abcdef"), accounts.session)
        await(accounts.session.state, "the choice made") { it.name() == "Alex" }
        assertEquals("microsoft", accounts.settings.current.preferredFaceProvider)

        accounts.directory.remove(AccountRemoval("microsoft", "t1"), accounts.session)
        await(accounts.directory.removals, "the removal") { it["microsoft"] == RemovalView("t1", RemovalOutcome.Moved) }
        assertEquals("Steve", accounts.session.state.value.name())
        assertNull(accounts.settings.current.preferredFaceProvider, "the choice went with the account it named")
        await(accounts.directory.list, "the list read again") { it?.map { a -> a.providerKey } == listOf("smartycraft") }
    }

    /** Its provider fronts nothing, so there is no face to move to, and asking to sign out of everything would be wrong. */
    @Test
    fun `an account of a provider this build does not carry is removed and nobody else is touched`() {
        val accounts = Accounts()
        accounts.store.byProvider["elsewhere"] = SessionData(playerName = "Far", accessToken = "token-token-token")
        accounts.directory.remove(AccountRemoval("elsewhere", "t4"), accounts.session)
        await(accounts.directory.removals, "the removal") { it["elsewhere"] == RemovalView("t4", RemovalOutcome.Moved) }
        assertTrue(accounts.store.byProvider.isEmpty())
        assertIs<SessionState.SignedOut>(accounts.session.state.value)

        accounts.store.byProvider["elsewhere"] = SessionData(playerName = "Far", accessToken = "token-token-token")
        accounts.session.signIn(steve, "smartycraft", kept = false)
        accounts.directory.remove(AccountRemoval("elsewhere", "t5"), accounts.session)
        await(accounts.directory.removals, "the removal") { it["elsewhere"] == RemovalView("t5", RemovalOutcome.Moved) }
        assertEquals("Steve", accounts.session.state.value.name(), "who is signed in stays, kept or not")
    }

    @Test
    fun `a read of the accounts that began before a choice does not take it back`() {
        val accounts = Accounts()
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        await(accounts.directory.list, "the first read") { it != null }
        val read = CountDownLatch(1)
        val chosen = CountDownLatch(1)
        accounts.settings.onRead = {
            accounts.settings.onRead = {}
            read.countDown()
            chosen.await(5, TimeUnit.SECONDS)
        }
        accounts.directory.refresh()
        assertTrue(read.await(5, TimeUnit.SECONDS), "the read has the settings of before")
        accounts.directory.playAs(AccountRef("microsoft", "0123456789abcdef0123456789abcdef"), accounts.session)
        accounts.directory.setRemember(false)
        await(accounts.session.state, "the choice made") { it.name() == "Alex" }
        chosen.countDown()
        runBlocking { delay(300) }
        assertEquals("microsoft", accounts.settings.current.preferredFaceProvider)
        assertEquals("Alex", accounts.session.state.value.name())
        assertEquals(false, accounts.directory.remember.value)
    }

    @Test
    fun `a removal asked right behind a choice of who plays lands after it`() {
        val accounts = Accounts()
        val alex = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.store.byProvider["microsoft"] = alex
        accounts.store.byProvider["smartycraft"] = steve
        accounts.session.signIn(alex, "microsoft")
        // The choice finds its face and is held there, so a removal that does not wait for it signs
        // in first and the choice's sign-in lands on top.
        val held = CountDownLatch(1)
        accounts.store.onFace = { if (it?.playerName == "Alex" && held.count > 0) { Thread.sleep(300); held.countDown() } }

        accounts.directory.playAs(AccountRef("microsoft", alex.uuid), accounts.session)
        accounts.directory.remove(AccountRemoval("microsoft", "t3"), accounts.session)
        await(accounts.directory.removals, "the removal") { it["microsoft"] == RemovalView("t3", RemovalOutcome.Moved) }
        assertTrue(held.await(5, TimeUnit.SECONDS), "the choice found its face")
        Thread.sleep(100)
        assertEquals("Steve", accounts.session.state.value.name())
        assertNull(accounts.settings.current.preferredFaceProvider, "the choice went with the account it named")
    }

    // A keyring that fails half way lists two accounts and gives no face for them. The
    // removal must not take the account that is left, or the names, without asking.
    @Test
    fun `a removal that leaves no face clears nothing else and says so, for the sign-out question`() {
        val accounts = Accounts(SettingsData(offlinePlayerName = "Steve"))
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.store.byProvider["smartycraft"] = steve
        accounts.session.signIn(accounts.store.byProvider.getValue("microsoft"), "microsoft")
        accounts.store.noFace = true

        accounts.directory.remove(AccountRemoval("microsoft", "t2"), accounts.session)
        await(accounts.directory.removals, "the removal") { it["microsoft"] == RemovalView("t2", RemovalOutcome.NoFaceLeft) }
        assertEquals(steve, accounts.store.accountFor("smartycraft"), "the account that is left stays")
        assertEquals("Steve", accounts.settings.current.offlinePlayerName, "and so does the offline name")
        assertEquals("Alex", accounts.session.state.value.name(), "the launcher stays as it was until the person answers")
    }

    @Test
    fun `a sign-out takes who fronted the launcher with the accounts`() {
        val accounts = Accounts(SettingsData(preferredFaceProvider = "microsoft"))
        accounts.store.byProvider["microsoft"] = SessionData(playerName = "Alex", uuid = "0123456789abcdef0123456789abcdef", refreshToken = "r")
        accounts.directory.refresh()
        await(accounts.directory.list, "the account read") { it?.size == 1 }
        runBlocking { withTimeout(5.seconds) { accounts.session.signOut().join() } }
        assertNull(accounts.settings.current.preferredFaceProvider)
        await(accounts.directory.list, "the accounts gone") { it?.isEmpty() == true }
    }

    @Test
    fun `a keyring that will not open still lists the accounts by name`() {
        val accounts = Accounts()
        accounts.store.byProvider["smartycraft"] = steve.copy(accessToken = "a-token-long-enough")
        accounts.store.lockedSecrets = true
        accounts.directory.refresh()
        val listed = await(accounts.directory.list, "the list") { it?.size == 1 }.orEmpty().single()
        assertEquals("Steve", listed.name)
        assertEquals(false, listed.online, "what only the session knows is left out")
    }
}
