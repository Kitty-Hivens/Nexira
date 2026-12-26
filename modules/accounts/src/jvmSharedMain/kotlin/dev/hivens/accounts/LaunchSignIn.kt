package dev.hivens.accounts

import dev.hivens.accounts.api.SecondFactorQuestion
import dev.hivens.accounts.api.SignInError
import dev.hivens.actions.ActionRing
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.sessions.api.GameSessions
import dev.hivens.accounts.provider.api.NameAuthProvider
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.sessions.api.SignInFailure
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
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
 * An account with a password goes on with its session where that still stands ([SessionChecks]) and is signed in anew
 * otherwise. What is stored cannot be vouched for unasked: a later login, from anywhere, may have retired it, and the player
 * would learn that only as the server refuses the join. One login is made for a launch and never two side by side, since the
 * second would retire what the first got.
 *
 * An account whose provider renews its session without asking is renewed instead, and only where the token would not last
 * the game.
 *
 * What a widget sees is [question], which carries no secret: what is launched, and where the code stands.
 */
class LaunchSignIn(
    private val accounts: AccountStore,
    private val registry: AuthProviderRegistry,
    private val renewals: SessionRenewals,
    /** Who the launcher is signed in as where that is an account of the provider, or null. */
    private val signedIn: (provider: String) -> SessionStore.Signed?,
    /** Whether games are played offline, where the token is taken off whatever the answer is. */
    private val offline: () -> Boolean = { false },
    /** Told the session got for an account of the provider, which retires the one before it. */
    private val renewed: (provider: String, session: SessionData) -> Unit = { _, _ -> },
    private val accountsChanged: () -> Unit = {},
    private val checks: SessionChecks = SessionChecks(),
) : GameSessions {
    private val _question = MutableStateFlow<SecondFactorQuestion?>(null)

    /** The code the person is asked for, or null while nothing is asked. */
    val question: StateFlow<SecondFactorQuestion?> = _question.asStateFlow()

    private val oneAtATime = Mutex()

    /** The sign-in that asks, for [dismiss], and where its answer goes. */
    @Volatile private var asking: Deferred<SessionAnswer>? = null
    @Volatile private var code: CompletableDeferred<String>? = null

    override suspend fun open(provider: String?, label: String): SessionAnswer {
        val auth = (if (provider == null) registry.licensed else registry[provider]) ?: return SessionAnswer.NoProvider
        val answer = sessionOf(auth, label)
        if (answer !is SessionAnswer.Ready) return answer
        return SessionAnswer.Ready(answer.session.copy(gameUserType = auth.gameUserType), auth.gameTerms())
    }

    override suspend fun known(provider: String?): SessionAnswer {
        val auth = (if (provider == null) registry.licensed else registry[provider]) ?: return SessionAnswer.NoProvider
        if (auth is NameAuthProvider) return auth.noAccount()
        return withContext(Dispatchers.IO) { whoPlays(auth.id) }?.let { SessionAnswer.Ready(it) } ?: auth.noAccount()
    }

    private suspend fun sessionOf(auth: AuthProvider, label: String): SessionAnswer {
        val provider = auth.id
        val known = withContext(Dispatchers.IO) { whoPlays(provider) } ?: return auth.noAccount()
        if (renewals.renews(provider)) return renewedFor(provider, known, label)
        if (auth.capabilities.supportsDeviceCode || auth is NameAuthProvider) return SessionAnswer.Ready(known)
        return oneAtATime.withLock {
            // Read again once it is this launch's turn, for the session the one before it may have got.
            val account = withContext(Dispatchers.IO) { whoPlays(provider) } ?: known
            if (checks.goesOn(auth, account, launching = true)) {
                log.info("Launch of {}: no sign-in to {}, the session there is goes on", label, provider)
                ActionRing.record("Launch of $label: no sign-in to $provider, the session there is goes on")
                return@withLock SessionAnswer.Ready(account)
            }
            if (account.playerName.isBlank() || account.cachedPassword.isNullOrEmpty()) {
                ActionRing.record("Launch of $label: nothing is kept to sign in to $provider with")
                return@withLock auth.noAccount(signedInBefore = true)
            }
            try {
                coroutineScope {
                    val work = async(start = CoroutineStart.LAZY) { SignIn(auth, account, label).run() }
                    asking = work
                    try {
                        work.await()
                    } catch (_: CancellationException) {
                        _question.value = null
                        // The launch was stopped, or the person gave up the code, and only the second is an answer.
                        currentCoroutineContext().ensureActive()
                        SessionAnswer.GivenUp
                    }
                }
            } finally {
                // Once the scope has ended and not before: a sign-in still on its way out of a call can ask again.
                asking = null
                code = null
                _question.value = null
            }
        }
    }

    private fun AuthProvider.noAccount(signedInBefore: Boolean = false) = SessionAnswer.NoAccount(id, displayName, licensed, signedInBefore)

    /** Whose games of [provider] these are: who is signed in and was not kept, or the active account of the store. */
    private fun whoPlays(provider: String): SessionData? {
        val signed = signedIn(provider)
        return signed?.session?.takeIf { !signed.kept } ?: accounts.accountFor(provider) ?: signed?.session
    }

    /**
     * The session of [account], renewed where its token would not last a game. A token that is still good goes to the game
     * even where the renewal failed, and one that has run out goes to one only where the provider was not reached.
     */
    private suspend fun renewedFor(provider: String, account: SessionData, label: String): SessionAnswer {
        if (offline()) return SessionAnswer.Ready(account)
        fun left(session: SessionData): Long? = renewals.leftOf(provider, session)
        return try {
            val session = renewals.renew(
                provider,
                read = { whoPlays(provider) ?: account },
                due = { (left(it) ?: 0L) < A_GAME },
                keep = { took(provider, it, label) },
            )
            if ((left(session) ?: 1L) > 0L) {
                SessionAnswer.Ready(session)
            } else {
                log.info("Launch of {}: the session of {} has run out and nothing is kept to renew it with", label, provider)
                SessionAnswer.Failed(session.playerName, SignInFailure.Rejected, null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.info("Launch of {}: the session of {} was not renewed: {}", label, provider, signInLineOf(e))
            ActionRing.record("Launch of $label: $provider did not renew the session: ${signInLineOf(e).take(60)}")
            val cause = signInFailureOf(e)
            // With no network the token opens nothing whether it is good or not, and the account's own uuid is what the statistics of a world are kept under.
            if ((left(account) ?: 0L) > 0L || cause == SignInFailure.Unreachable) SessionAnswer.Ready(account) else SessionAnswer.Failed(account.playerName, cause, e.message)
        }
    }

    /** Writes [session], got for an account of [provider], wherever that account is held. */
    private fun took(provider: String, session: SessionData, label: String) {
        keep(provider, label) { accounts.refreshStored(provider, session) }
        renewed(provider, session)
        accountsChanged()
    }

    /** Writes what a sign-in learned. A vault that will not take it is no reason to lose the session in hand. */
    private fun keep(provider: String, label: String, write: () -> Unit) {
        val _ = runCatching(write).onFailure { log.warn("Launch of {}: the account of {} could not be written", label, provider, it) }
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

    private inner class SignIn(val auth: AuthProvider, val account: SessionData, val label: String) {
        private val password = account.cachedPassword.orEmpty()

        suspend fun run(): SessionAnswer = try {
            // Written before anything can stop it: the login has retired the session held until now, and a skin put on
            // later is signed with what is held.
            val session = withContext(Dispatchers.IO) { signIn().also { took(auth.id, it, label) } }
            log.info("Launch of {}: signed in to {}", label, auth.id)
            SessionAnswer.Ready(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.info("Launch of {}: {} gave no session: {}", label, auth.id, signInLineOf(e))
            ActionRing.record("Launch of $label: no session from ${auth.id}: ${signInLineOf(e).take(60)}")
            SessionAnswer.Failed(account.playerName, signInFailureOf(e), e.message)
        }

        private suspend fun signIn(): SessionData {
            var ranOut: SignInError? = null
            while (true) {
                val continuation = try {
                    val session = auth.login(account.playerName, password)
                    if (session.provesNoSecondFactor()) keep(auth.id, label) { accounts.clearTwoFactor(auth.id, account) }
                    return session
                } catch (e: TwoFactorRequiredException) {
                    e.continuation.orEmpty()
                }
                log.info("Launch of {}: {} asks for a second factor", label, auth.id)
                keep(auth.id, label) { accounts.markTwoFactor(auth.id, account) }
                try {
                    return byCode(continuation, ranOut)
                } catch (e: AuthException) {
                    // The provider no longer waits for this code, so it is asked for another by signing in again.
                    if (e.status != AuthStatus.TWO_FACTOR_EXPIRED) throw e
                    ActionRing.record("Launch of $label: the code came too late, asking for another")
                    ranOut = signInErrorOf(e)
                }
            }
        }

        /** The session a code unlocks. A code that is refused is asked for again, with why. */
        private suspend fun byCode(continuation: String, before: SignInError?): SessionData {
            var error = before
            while (true) {
                currentCoroutineContext().ensureActive()
                val waiting = CompletableDeferred<String>()
                code = waiting
                _question.value = SecondFactorQuestion(label, auth.id, error = error)
                val given = waiting.await()
                try {
                    return auth.completeTwoFactor(account.playerName, password, continuation, given)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is AuthException && e.status == AuthStatus.TWO_FACTOR_EXPIRED) throw e
                    log.info("Launch of {}: {} did not take the code: {}", label, auth.id, signInLineOf(e))
                    error = signInErrorOf(e)
                }
            }
        }
    }

    private companion object {
        /** What a token has to be good for as a game starts, in milliseconds: nothing renews the one a running game was given. */
        const val A_GAME = 4 * 60 * 60 * 1000L

        val log = LoggerFactory.getLogger(LaunchSignIn::class.java)
    }
}
