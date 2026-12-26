package dev.hivens.accounts

import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.RefreshableAuthProvider
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.SessionCheck
import dev.hivens.accounts.provider.api.NameUuid
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.core.data.SettingsData
import dev.hivens.accounts.AutoLoginCoordinator.Resolution
import dev.hivens.launch.api.LaunchView
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AutoLoginCoordinatorTest {

    // The offline branch returns before touching the network deps, so a strict
    // mock here also asserts it is never called.
    private val authService: AuthProvider = mockk<AuthProvider> {
        every { id } returns "smartycraft"
        coEvery { check(any()) } returns SessionCheck.CANNOT_TELL
    }
    private var launch: LaunchView? = LaunchView.Idle
    private val checks = SessionChecks { launch }

    private suspend fun resolve(settings: SettingsData, saved: SessionData?, msa: RefreshableAuthProvider? = null) =
        AutoLoginCoordinator.resolveSession(
            settings = settings,
            saved = saved,
            authService = authService,
            renew = msa?.let(::renewingBy),
            byName = NameOnly(),
            check = { auth, session -> checks.check(auth, session, launching = false) },
        )

    private fun renewingBy(msa: RefreshableAuthProvider): suspend (SessionData) -> SessionData = { saved -> msa.refresh(saved.refreshToken.orEmpty()) {} }

    private fun session(resolution: Resolution): SessionData {
        assertIs<Resolution.Success>(resolution)
        return resolution.session
    }

    // A Microsoft account is the only session shape carrying a refresh token.
    private val msSaved = SessionData(
        playerName = "MsUser",
        uuid = "0123456789abcdef0123456789abcdef",
        accessToken = "old-mc-token",
        refreshToken = "rt-old",
    )

    // An SC-shaped account: cached password, no refresh token.
    private val scSaved = SessionData(
        playerName = "ScUser",
        uuid = "fedcba9876543210fedcba9876543210",
        accessToken = "sc-token",
        cachedPassword = "hunter2",
    )

    @Test
    fun `offline mode uses the chosen offline name with a real offline UUID`() = runTest {
        val session = session(resolve(SettingsData(isOfflineMode = true, offlinePlayerName = "Steve"), saved = null))
        assertTrue(session.offline)
        assertEquals("Steve", session.playerName)
        assertEquals(NameUuid.dashlessUuidFor("Steve"), session.uuid)
        assertEquals("", session.accessToken)
    }

    @Test
    fun `offline mode leaves the stored account as it is where nobody plays under a name alone`() = runTest {
        suspend fun without(saved: SessionData?) =
            AutoLoginCoordinator.resolveSession(SettingsData(isOfflineMode = true, offlinePlayerName = "Steve"), saved, authService)
        assertEquals(scSaved, session(without(scSaved)))
        assertIs<Resolution.NoCredentials>(without(null))
    }

    @Test
    fun `offline mode falls back to the last signed-in name`() = runTest {
        val session = session(
            resolve(
                SettingsData(isOfflineMode = true),
                saved = SessionData(playerName = "OldName", accessToken = "tok"),
            ),
        )
        assertTrue(session.offline)
        assertEquals("OldName", session.playerName)
        assertEquals(NameUuid.dashlessUuidFor("OldName"), session.uuid)
    }

    @Test
    fun `offline mode with no chosen and no saved name has no credentials`() = runTest {
        assertIs<Resolution.NoCredentials>(resolve(SettingsData(isOfflineMode = true), saved = null))
    }

    @Test
    fun `no saved session has no credentials`() = runTest {
        assertIs<Resolution.NoCredentials>(resolve(SettingsData(), saved = null))
    }

    /**
     * An offline identity is not an account in the store, since it has no secret. So
     * the chosen name is the only record of it, and without reading it here a player
     * who signed in offline was signed out by every restart.
     */
    @Test
    fun `a chosen offline name comes back with no saved account and offline mode off`() = runTest {
        val session = session(resolve(SettingsData(offlinePlayerName = "Steve"), saved = null))
        assertTrue(session.offline)
        assertEquals("Steve", session.playerName)
        assertEquals(NameUuid.dashlessUuidFor("Steve"), session.uuid)
        assertEquals("", session.accessToken)
    }

    @Test
    fun `an account whose provider the build does not carry is not signed in`() = runTest {
        assertIs<Resolution.NoCredentials>(AutoLoginCoordinator.resolveSession(SettingsData(), scSaved, authService = null))
    }

    @Test
    fun `a saved account still wins over a remembered offline name`() = runTest {
        coEvery { authService.login("ScUser", "hunter2") } returns scSaved.copy(accessToken = "fresh-token")
        val session = session(resolve(SettingsData(offlinePlayerName = "Steve"), saved = scSaved))
        assertEquals("ScUser", session.playerName)
        assertEquals("fresh-token", session.accessToken)
    }

    @Test
    fun `active Microsoft account silent-refreshes to a fresh token`() = runTest {
        val msa: RefreshableAuthProvider = mockk()
        coEvery { msa.refresh("rt-old", any()) } returns msSaved.copy(accessToken = "new-mc-token", refreshToken = "rt-new")

        val session = session(resolve(SettingsData(), saved = msSaved, msa = msa))

        assertEquals("new-mc-token", session.accessToken)
        assertEquals("rt-new", session.refreshToken)
    }

    @Test
    fun `Microsoft refresh failure falls back to the cached token`() = runTest {
        val msa: RefreshableAuthProvider = mockk()
        coEvery { msa.refresh(any(), any()) } throws RuntimeException("network down")

        val session = session(resolve(SettingsData(), saved = msSaved, msa = msa))

        assertEquals("old-mc-token", session.accessToken)
        assertEquals("rt-old", session.refreshToken)
    }

    @Test
    fun `Microsoft account with no configured provider uses the cached token`() = runTest {
        val session = session(resolve(SettingsData(), saved = msSaved, msa = null))

        assertEquals("old-mc-token", session.accessToken)
        assertEquals("rt-old", session.refreshToken)
    }

    // ── the session is asked about before it is replaced ─────────────────────

    @Test
    fun `a session that still stands is gone with, and no sign-in ends it`() = runTest {
        coEvery { authService.check(any()) } returns SessionCheck.STANDS
        for (saved in listOf(scSaved, scSaved.copy(cachedPassword = null))) {
            val resolution = resolve(SettingsData(), saved)
            assertEquals(saved, session(resolution))
            assertFalse(assertIs<Resolution.Success>(resolution).signedIn, "there is nothing new to keep")
        }
        coVerify(exactly = 0) { authService.login(any(), any()) }
    }

    @Test
    fun `a session that is over, or that nothing is known of, is signed in anew`() = runTest {
        coEvery { authService.login("ScUser", "hunter2") } returns scSaved.copy(accessToken = "fresh-token")
        coEvery { authService.check(any()) } returnsMany listOf(SessionCheck.IS_OVER, SessionCheck.CANNOT_TELL)
        repeat(2) { assertEquals("fresh-token", session(resolve(SettingsData(), scSaved)).accessToken) }

        coEvery { authService.check(any()) } throws java.io.IOException("no route")
        assertEquals("fresh-token", session(resolve(SettingsData(), scSaved)).accessToken)
        coVerify(exactly = 3) { authService.login("ScUser", "hunter2") }
    }

    @Test
    fun `a session that is over with no password kept has no credentials`() = runTest {
        coEvery { authService.check(any()) } returns SessionCheck.IS_OVER
        assertIs<Resolution.NoCredentials>(resolve(SettingsData(), scSaved.copy(cachedPassword = null)))
        coEvery { authService.check(any()) } throws java.io.IOException("no route")
        assertIs<Resolution.NetworkDown>(resolve(SettingsData(), scSaved.copy(cachedPassword = null)), "nobody said it is over")
    }

    /** The launcher is opened again beside a game it left running, or a launch began while the network was away. */
    @Test
    fun `while a game is running or starting the session is gone with and nobody is asked`() = runTest {
        for (up in listOf(LaunchView.Preparing("jvm", 0.7f), LaunchView.Running, LaunchView.Stopping)) {
            launch = up
            assertEquals("sc-token", session(resolve(SettingsData(), scSaved)).accessToken, "$up")
        }
        coVerify(exactly = 0) { authService.check(any()) }
        coVerify(exactly = 0) { authService.login(any(), any()) }
    }

    @Test
    fun `an answer that does not come is waited for no longer than the person would`() = runTest {
        coEvery { authService.check(any()) } coAnswers { awaitCancellation() }
        coEvery { authService.login("ScUser", "hunter2") } returns scSaved.copy(accessToken = "fresh-token")
        assertEquals("fresh-token", session(resolve(SettingsData(), scSaved)).accessToken)
    }

    // ── the two-factor guard ─────────────────────────────────────────────────

    @Test
    fun `an ordinary account is still signed in`() = runTest {
        coEvery { authService.login("ScUser", "hunter2") } returns scSaved.copy(accessToken = "fresh-token")
        assertEquals("fresh-token", session(resolve(SettingsData(), saved = scSaved)).accessToken)
    }

    @Test
    fun `only a session minted by a sign-in here is marked for the store`() = runTest {
        coEvery { authService.login("ScUser", "hunter2") } returns scSaved.copy(accessToken = "fresh-token")
        val signedIn = resolve(SettingsData(), saved = scSaved)
        assertIs<Resolution.Success>(signedIn)
        assertTrue(signedIn.signedIn, "the caller writes the minted uid back only when told")

        val carried = resolve(SettingsData(), saved = scSaved.copy(twoFactor = true))
        assertIs<Resolution.Success>(carried)
        assertFalse(carried.signedIn, "the stored session is not a fresh one")
    }

    @Test
    fun `a marked two-factor account is never signed in again`() = runTest {
        // Not "the login is harmless because it fails": SmartyCraft mints a uid per
        // login and invalidates the previous one, so the REQUEST is what revokes the
        // session the player unlocked with a code. It must not be made at all.
        coEvery { authService.login(any(), any()) } throws
            AssertionError("auto-login signed a two-factor account in")

        val session = session(resolve(SettingsData(), saved = scSaved.copy(twoFactor = true)))

        assertEquals("sc-token", session.accessToken)
        assertTrue(session.twoFactor)
        coVerify(exactly = 0) { authService.login(any(), any()) }
    }

    @Test
    fun `a two-factor account with no saved password still opens on its token`() = runTest {
        // The guard sits ahead of the password read on purpose: the token is what
        // this branch goes with, and declining to save a password is not a reason to
        // drop the account to the login form on every start.
        coEvery { authService.login(any(), any()) } throws
            AssertionError("auto-login signed a two-factor account in")

        val session = session(
            resolve(SettingsData(), saved = scSaved.copy(twoFactor = true, cachedPassword = null)),
        )

        assertEquals("sc-token", session.accessToken)
    }

    @Test
    fun `first contact with the gate comes back marked so the caller can arm it`() = runTest {
        // An account saved before the flag existed reaches the gate here, and the
        // demand is the only evidence there is. Unmarked, the next start spends
        // another login and kills another session.
        coEvery { authService.login(any(), any()) } throws
            TwoFactorRequiredException(continuation = "a921e0baf5d4c445")

        val session = session(resolve(SettingsData(), saved = scSaved))

        assertTrue(session.twoFactor, "the caller persists this; without it the guard stays unarmed")
        assertEquals("sc-token", session.accessToken)
    }

    // ── failure classification ───────────────────────────────────────────────

    @Test
    fun `a network-shaped auth failure resolves to NetworkDown`() = runTest {
        // The provider funnel wraps DNS/connect failures with isNetworkError
        // (the exact shape of the reported DNS-down startup).
        coEvery { authService.login(any(), any()) } throws
            AuthException(AuthStatus.OTHER, "Network Error: www.smartycraft.ru", isNetworkError = true)
        assertIs<Resolution.NetworkDown>(resolve(SettingsData(), saved = scSaved))
    }

    @Test
    fun `raw IO that escaped the funnel resolves to NetworkDown`() = runTest {
        coEvery { authService.login(any(), any()) } throws
            java.net.UnknownHostException("www.smartycraft.ru")
        assertIs<Resolution.NetworkDown>(resolve(SettingsData(), saved = scSaved))
    }

    @Test
    fun `a credential rejection resolves to Rejected -- never retried`() = runTest {
        coEvery { authService.login(any(), any()) } throws
            AuthException(AuthStatus.WRONG_PASSWORD, "Invalid password")
        assertIs<Resolution.Rejected>(resolve(SettingsData(), saved = scSaved))
    }

    @Test
    fun `an unclassifiable failure resolves to Rejected`() = runTest {
        coEvery { authService.login(any(), any()) } throws IllegalStateException("boom")
        assertIs<Resolution.Rejected>(resolve(SettingsData(), saved = scSaved))
    }

    // ── backoff policy ───────────────────────────────────────────────────────

    @Test
    fun `retry delays climb the ladder and cap at five minutes`() {
        assertEquals(15_000, AutoLoginCoordinator.retryDelayMs(0))
        assertEquals(30_000, AutoLoginCoordinator.retryDelayMs(1))
        assertEquals(60_000, AutoLoginCoordinator.retryDelayMs(2))
        assertEquals(120_000, AutoLoginCoordinator.retryDelayMs(3))
        assertEquals(300_000, AutoLoginCoordinator.retryDelayMs(4))
        assertEquals(300_000, AutoLoginCoordinator.retryDelayMs(50))
    }
}
