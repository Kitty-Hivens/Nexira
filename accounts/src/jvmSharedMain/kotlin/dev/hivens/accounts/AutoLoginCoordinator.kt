package dev.hivens.accounts

import dev.hivens.auth.AuthException
import dev.hivens.auth.TwoFactorRequiredException
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.RefreshableAuthProvider
import dev.hivens.auth.AuthStatus
import dev.hivens.auth.OfflineIdentity
import dev.hivens.auth.SessionData
import dev.hivens.core.data.SettingsData
import dev.hivens.core.diag.ActionRing
import org.slf4j.LoggerFactory

/**
 * Resolves the launcher's initial auth state from cached credentials.
 *
 * Three input cases the coordinator unifies:
 *
 * - **Offline mode is on.** Synthesize an offline-identity session (vanilla
 *   offline UUID, blank token) from the chosen offline name, else the last
 *   signed-in name; null when neither exists. No network call.
 * - **No saved account, but an offline name was chosen.** The same offline
 *   identity. It is never stored as an account, having no secret, so without
 *   this a player who signed in offline was signed out by every restart.
 * - **Microsoft account active.** The session carries a refresh token (SC
 *   sessions never do). Silent-refresh it for a fresh Minecraft token; on any
 *   failure (or no configured client id) trust the cached token -- the MC
 *   token lives ~24h, and a stale one is rejected at launch, the same recovery
 *   as a stale SC token.
 * - **Two-factor account.** Go with the stored session and make no request at
 *   all: a login mints a new uid and invalidates the previous one, so asking
 *   would revoke the session the player unlocked with a code. Checked before
 *   the password, since the token is what this branch trusts.
 * - **Cached password present.** Attempt a real login. On
 *   [TwoFactorRequiredException], trust the cached accessToken in `saved` and
 *   return it marked, so the caller can arm the guard above. On
 *   [AuthException] with `isSslError`, stop at [Resolution.CertificateUntrusted]
 *   and leave the decision to the user.
 *   On any other failure, return null and let the user re-enter manually.
 * - **No cached password, or nothing saved at all.** Return [Resolution.NoCredentials].
 *
 * Returns a [Resolution]: [Resolution.Success] carries the session;
 * [Resolution.NetworkDown] means nothing reached the server (the caller may
 * retry when connectivity returns); [Resolution.Rejected] and
 * [Resolution.NoCredentials] are terminal -- retrying rejected credentials
 * only hammers the upstream, and there is nothing to retry without any.
 * The caller translates the resolution into its own UI state machine; the
 * Compose-side `Loading` placeholder applies while this coroutine runs.
 *
 * Pure suspend fun, no Compose state, no UI types -- the auto-login
 * decision is business logic and shouldn't live inside a Composable
 * (where it previously sat as a 78-line LaunchedEffect in AppRoot).
 */
object AutoLoginCoordinator {

    private val log = LoggerFactory.getLogger(AutoLoginCoordinator::class.java)

    sealed interface Resolution {
        /**
         * [signedIn] says the session came from a sign-in made here rather than from
         * the store. A SmartyCraft login retires the uid the store holds, so the
         * caller writes the fresh one back, the same as a launch that signs in.
         */
        data class Success(val session: SessionData, val signedIn: Boolean = false) : Resolution

        /** No saved account, password, or offline name -- nothing to attempt. */
        data object NoCredentials : Resolution

        /** The server answered and said no (or the failure is unclassifiable). */
        data object Rejected : Resolution

        /** Network-shaped failure: the server was never reached. Retryable. */
        data object NetworkDown : Resolution

        /**
         * The host presented a certificate we do not trust. Terminal here on
         * purpose: disabling certificate verification is the user's call, taken
         * at the explicit prompt in the login panel, and an attacker who can
         * present a bad certificate is exactly who benefits from the launcher
         * making that call on its own.
         */
        data object CertificateUntrusted : Resolution
    }

    suspend fun resolveSession(
        settings: SettingsData,
        saved: SessionData?,
        authService: AuthProvider,
        msaProvider: RefreshableAuthProvider? = null,
    ): Resolution {
        if (settings.isOfflineMode) {
            // Offline identity: the chosen offline name, else the last signed-in
            // name. Real vanilla offline UUID + blank token (so it never persists
            // as a real session); matches OfflineAuthProvider's output.
            val name = settings.offlinePlayerName?.takeIf { it.isNotBlank() }
                ?: saved?.playerName?.takeIf { it.isNotBlank() }
                ?: return Resolution.NoCredentials
            return Resolution.Success(offlineSession(name))
        }

        if (saved == null) {
            val name = settings.offlinePlayerName?.takeIf { it.isNotBlank() } ?: return Resolution.NoCredentials
            return Resolution.Success(offlineSession(name))
        }

        // Experimental single-session: trust the saved SmartyCraft token and make no
        // request. The re-login below is destructive on SmartyCraft -- it mints a new
        // uid and invalidates the token in hand -- so for a 2FA account whose flag is
        // not set yet it signs in only to kill the session it was about to open on,
        // then returns that now-dead session as a success. With reuse on, the token
        // is used until the server actually refuses it. Microsoft (a refresh token)
        // keeps its own silent-refresh path; this is for the SC shape only.
        if (settings.experimentalReuseSession &&
            saved.refreshToken == null &&
            !saved.offline &&
            saved.accessToken.isNotBlank()
        ) {
            ActionRing.record("Auto-login: reusing the saved session, no sign-in (experimental)")
            return Resolution.Success(saved)
        }

        // Microsoft account: silent-refresh the stored token, falling back to the
        // cached Minecraft token on any failure (or no configured client id).
        // Only Microsoft sessions carry a refresh token, so this never shadows SC.
        saved.refreshToken?.let { refreshToken ->
            val refreshed = runCatching { msaProvider?.refresh(refreshToken) }
                .getOrElse {
                    log.warn("MSA silent refresh failed -- trusting the cached Microsoft token", it)
                    null
                }
            return Resolution.Success(refreshed ?: saved)
        }

        // A known two-factor account is never signed in from here. The damage is
        // the REQUEST, not its refusal: SmartyCraft mints a uid per login and
        // invalidates the previous one, so this call revokes the session the
        // player unlocked with a code, and a game already running is dropped with
        // a username verification error moments after the launcher window opens.
        // Nothing on screen connects the two.
        //
        // Ahead of the cached-password read, because the token is what this branch
        // goes with and an account that never saved a password still has one.
        if (saved.twoFactor) {
            ActionRing.record("Auto-login: two-factor account, going with the session in hand")
            return Resolution.Success(saved)
        }

        val cachedPass = saved.cachedPassword ?: return Resolution.NoCredentials
        val server = authService.defaultServerId

        return try {
            Resolution.Success(authService.login(saved.playerName, cachedPass, server), signedIn = true)
        } catch (e: TwoFactorRequiredException) {
            // First contact with the gate: the flag is set by whoever meets it, and
            // an account restored from a build that predates the flag meets it here.
            // The demand itself is the evidence, so the session comes back marked and
            // the caller persists it -- otherwise the guard above stays unarmed and
            // every launch spends another login.
            //
            // The cached accessToken is what the shell opens on. A 2FA account already
            // paid for it, and a launch demands a session minted for that launch
            // regardless, so a stale one costs a code at launch rather than a sign-in
            // on every start.
            ActionRing.record(
                "Auto-login: 2FA account, trusting cached accessToken (continuation ${if (e.continuation.isNullOrBlank()) "<missing>" else "answered"})"
            )
            Resolution.Success(saved.copy(twoFactor = true))
        } catch (e: AuthException) {
            when {
                e.isSslError -> {
                    log.warn("Cached-credential auto-login hit a certificate error -- the bypass is the user's to grant")
                    ActionRing.record("Auto-login stopped: certificate not trusted, awaiting an explicit decision")
                    Resolution.CertificateUntrusted
                }
                e.isNetworkError -> {
                    log.warn("Cached-credential auto-login failed (network down): {}", e.message)
                    Resolution.NetworkDown
                }
                else -> {
                    log.warn("Cached-credential auto-login rejected", e)
                    Resolution.Rejected
                }
            }
        } catch (e: Exception) {
            // Raw I/O that escaped the provider's funnel is still network-shaped;
            // anything else is unclassifiable and treated as terminal.
            if (e is java.io.IOException) {
                log.warn("Cached-credential auto-login failed (raw I/O): {}", e.message)
                Resolution.NetworkDown
            } else {
                log.warn("Cached-credential auto-login failed with non-Auth exception", e)
                Resolution.Rejected
            }
        }
    }

    private fun offlineSession(name: String) = SessionData(
        status      = AuthStatus.OK,
        playerName  = name,
        uuid        = OfflineIdentity.dashlessUuidFor(name),
        accessToken = "",
        offline     = true,
    )

    /**
     * Backoff ladder for [Resolution.NetworkDown] retries: quick first
     * retries for a blip, then a flat five-minute cadence forever -- a
     * launcher left open overnight signs itself in when the network
     * returns without ever hammering the upstream. [attempt] counts
     * completed failures (0-based).
     */
    fun retryDelayMs(attempt: Int): Long {
        val ladder = longArrayOf(15_000, 30_000, 60_000, 120_000)
        return ladder.getOrNull(attempt) ?: 300_000L
    }

}
