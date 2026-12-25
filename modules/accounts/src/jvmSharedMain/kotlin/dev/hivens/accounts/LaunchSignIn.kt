package dev.hivens.accounts

import dev.hivens.accounts.api.SecondFactorQuestion
import dev.hivens.actions.ActionRing
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthException
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.AuthStatus
import dev.hivens.auth.GameSessions
import dev.hivens.auth.NameAuthProvider
import dev.hivens.auth.SessionAnswer
import dev.hivens.auth.SessionData
import dev.hivens.auth.SignInFailure
import dev.hivens.auth.TwoFactorRequiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory

/**
 * Signs the account a game is played as in for that game, and asks the person for a code where the provider wants one.
 *
 * An account with a password is signed in anew for every launch. What is stored cannot be vouched for: on SmartyCraft any
 * later login, from anywhere, retires it, and the player would learn that only as the server refuses the join. One login is
 * made for a launch and never two side by side, since the second would retire what the first got.
 *
 * What a widget sees is [question], which carries no secret: what is launched, and where the code stands.
 */
class LaunchSignIn(
    private val accounts: AccountStore,
    private val registry: AuthProviderRegistry,
    /** Who is signed in with a provider and was not kept as an account, or null. */
    private val signedIn: (provider: String) -> SessionData?,
    /** Whether a launch goes with the session there is. See `SettingsData.experimentalReuseSession`. */
    private val reuses: () -> Boolean,
    private val accountsChanged: () -> Unit = {},
) : GameSessions {
    private val _question = MutableStateFlow<SecondFactorQuestion?>(null)

    /** The code the person is asked for, or null while nothing is asked. */
    val question: StateFlow<SecondFactorQuestion?> = _question.asStateFlow()

    private val oneAtATime = Mutex()

    /** The sign-in that asks, for [dismiss], and where its answer goes. */
    @Volatile private var asking: Deferred<SessionAnswer>? = null
    @Volatile private var code: CompletableDeferred<String>? = null

    override suspend fun open(provider: String, server: String?, label: String): SessionAnswer {
        val auth = registry[provider] ?: return SessionAnswer.NoProvider
        val account = withContext(Dispatchers.IO) { accounts.accountFor(provider) ?: signedIn(provider) } ?: return SessionAnswer.NoAccount
        if (auth.capabilities.supportsDeviceCode || auth is NameAuthProvider) return SessionAnswer.Ready(account)
        if (reuses() && account.accessToken.isNotBlank() && account.playerName.isNotBlank()) {
            ActionRing.record("Launch of $label: going with the session there is (experimental)")
            return SessionAnswer.Ready(account.copy(serverId = server))
        }
        if (account.playerName.isBlank() || account.cachedPassword.isNullOrEmpty()) {
            ActionRing.record("Launch of $label: nothing is kept to sign in to $provider with")
            return SessionAnswer.NoAccount
        }
        return oneAtATime.withLock {
            coroutineScope {
                val work = async(start = CoroutineStart.LAZY) { SignIn(auth, account, server ?: auth.defaultServerId, label).run() }
                asking = work
                try {
                    work.await()
                } catch (_: CancellationException) {
                    // The launch was stopped, or the person gave up the code, and only the second is an answer.
                    currentCoroutineContext().ensureActive()
                    SessionAnswer.GivenUp
                } finally {
                    asking = null
                    _question.value = null
                }
            }
        }
    }

    /** Answers the asked question with [given]. Nothing happens while nothing is asked or a code is with the provider. */
    fun answer(given: String) {
        val waiting = code ?: return
        if (_question.value?.checking != false) return
        _question.update { it?.copy(checking = true, error = null) }
        waiting.complete(given)
    }

    /** Gives the launch that asks up. */
    fun dismiss() {
        if (_question.value != null) asking?.cancel()
    }

    private inner class SignIn(val auth: AuthProvider, val account: SessionData, val server: String, val label: String) {
        private val password = account.cachedPassword.orEmpty()

        suspend fun run(): SessionAnswer = try {
            val session = withContext(Dispatchers.IO) { signIn() }
            // The login retired the session the store holds, and a skin put on later is signed with that one.
            keep { accounts.refreshStored(auth.id, session) }
            accountsChanged()
            SessionAnswer.Ready(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionRing.record("Launch of $label: no session from ${auth.id}: ${e.message?.take(60)}")
            SessionAnswer.Failed(account.playerName, SignInFailure.of(e), e.message)
        }

        private suspend fun signIn(): SessionData {
            var ranOut: String? = null
            while (true) {
                val continuation = try {
                    val session = auth.login(account.playerName, password, server)
                    if (session.provesNoSecondFactor()) keep { accounts.clearTwoFactor(auth.id, account) }
                    return session
                } catch (e: TwoFactorRequiredException) {
                    e.continuation.orEmpty()
                }
                keep { accounts.markTwoFactor(auth.id, account) }
                try {
                    return byCode(continuation, ranOut)
                } catch (e: AuthException) {
                    // The provider no longer waits for this code, so it is asked for another by signing in again.
                    if (e.status != AuthStatus.TWO_FACTOR_EXPIRED) throw e
                    ActionRing.record("Launch of $label: the code came too late, asking for another")
                    ranOut = e.message
                }
            }
        }

        /** The session a code unlocks. A code that is refused is asked for again, with what the provider said of it. */
        private suspend fun byCode(continuation: String, said: String?): SessionData {
            var error = said
            while (true) {
                val waiting = CompletableDeferred<String>()
                code = waiting
                _question.value = SecondFactorQuestion(label, auth.id, error = error)
                val given = waiting.await()
                try {
                    return auth.completeTwoFactor(account.playerName, password, server, continuation, given)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is AuthException && e.status == AuthStatus.TWO_FACTOR_EXPIRED) throw e
                    error = e.message
                }
            }
        }

        /** Writes what the sign-in learned. A vault that will not take it is no reason to lose the session in hand. */
        private suspend fun keep(write: () -> Unit) = withContext(Dispatchers.IO) {
            runCatching(write).onFailure { log.warn("Launch of {}: the account of {} could not be written", label, auth.id, it) }
            Unit
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(LaunchSignIn::class.java)
    }
}
