package dev.hivens.accounts

import dev.hivens.accounts.sessions.api.LaunchIdentity
import dev.hivens.accounts.sessions.api.LaunchSessions
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.provider.api.NameAuthProvider
import dev.hivens.accounts.provider.api.RefreshableAuthProvider
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.actions.ActionRing
import dev.hivens.core.data.SettingsData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.milliseconds

/**
 * Who the launcher is signed in as, and every way that changes: the sign-in it
 * makes on its own at startup, a sign-in made by hand, and a sign-out.
 *
 * One for the app, because the accounts are the app's. Every window and every
 * composition reads the same session, so a second composition neither signs in
 * again, which for an account with a password is a login that may invalidate the
 * first one's session, nor stays signed in after another signed out.
 *
 * It holds the session with its tokens, so it is a host service: the host and the
 * modules compiled into it reach it, a widget and a jar module read [state], which
 * carries none of them.
 *
 * The startup sign-in is [AutoLoginCoordinator]'s decision, applied here when the
 * store is made: with no network the launcher is signed in as the stored account, whose
 * session a launch looks at by itself, and goes on trying on its backoff until the
 * service has answered. A rejection or missing credentials pass it on to the account of
 * another provider, and stop it where none is left. A sign-in made by hand always wins
 * over one the store makes: every write the startup sign-in makes leaves any state but
 * its own alone, in one atomic step, whichever thread it lands on.
 *
 * Nothing here fails quietly. A startup sign-in that throws leaves the launcher
 * signed out rather than loading for ever, and a sign-out that throws leaves it as
 * it was. Either is logged and told to [troubles].
 *
 * Asking whether to sign out is not this store's business: the command signs out,
 * and whatever offers it asks first.
 */
class SessionStore(
    private val accounts: AccountStore,
    private val settings: ISettingsService,
    private val registry: AuthProviderRegistry,
    private val renewals: SessionRenewals,
    private val troubles: AccountTroubles,
    parent: CoroutineScope,
    /** Told whenever the stored accounts may have changed, so a list of them reads the store again. */
    private val accountsChanged: () -> Unit = {},
    private val checks: SessionChecks = SessionChecks(),
) : LaunchSessions, AutoCloseable {

    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))

    /**
     * A session in full, with the provider that gave it. [kept] is whether its account is a stored one: a sign-in the
     * person chose not to keep is in no store and is held here alone.
     */
    class Signed(val session: SessionData, val provider: String, val kept: Boolean = true)

    private val lock = Any()

    // Both written under [lock] in one step, so a reader of either never sees the other behind.
    private var current: Signed? = null
    private var resolving = true
    private val _state = MutableStateFlow<SessionState>(SessionState.Resolving)

    /** Who the launcher is signed in as, that nobody is, or that startup is still finding out. Nothing secret. */
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** The signed-in session with its tokens, or null when nobody is signed in or startup is still finding out. */
    val session: SessionData? get() = synchronized(lock) { current?.session }

    /** Who the launcher is signed in as where that is an account of [provider], or null. */
    fun signedIn(provider: String): Signed? = synchronized(lock) { current?.takeIf { it.provider == provider } }

    override val identity: LaunchIdentity
        get() = synchronized(lock) {
            when {
                current != null -> LaunchIdentity.SignedIn(checkNotNull(current).session)
                resolving -> LaunchIdentity.Resolving
                else -> LaunchIdentity.Nobody
            }
        }

    init {
        scope.launch { signInFromStore() }
    }

    /**
     * Makes [session] the one the launcher is signed in as, as an account of
     * [provider], [kept] or not. Wins over anything the startup sign-in finds.
     */
    fun signIn(session: SessionData, provider: String = providerGuess(session), kept: Boolean = true) {
        set(Signed(session, provider, kept), resolved = true)
        troubles.cleared(AccountTrouble.SignIn)
    }

    /**
     * Takes [fresh], got since for an account of [provider], where the launcher is signed in as that account. The
     * session before it may be retired by it, and what is done as the signed-in account is signed with this one.
     */
    fun renewed(provider: String, fresh: SessionData) {
        synchronized(lock) {
            val signed = current ?: return
            if (signed.provider != provider || signed.session.accountId != fresh.accountId) return
            val whole = fresh.copy(
                cachedPassword = fresh.cachedPassword ?: signed.session.cachedPassword,
                refreshToken = fresh.refreshToken ?: signed.session.refreshToken,
            )
            set(Signed(whole, provider, signed.kept), resolved = true)
        }
    }

    /**
     * Signs out of everything: clears every stored account, the face choice and the
     * offline name, then leaves the launcher signed out.
     *
     * The face choice names a provider that no longer has an account, and nothing
     * shows the setting again until two accounts are back, so it would decide the
     * face of a session set up long after. The offline name goes too, whichever
     * identity was in front: it is the only record of the offline identity, and
     * startup signs that identity back in from it when no account is stored, so
     * keeping it had the next start sign straight back in under a name the person
     * had just signed out of. The offline mode switch stays, since it says how to
     * play rather than who plays.
     *
     * Off the calling thread, since every secret the store deletes is a keyring
     * call, and the returned job is that work. When the accounts cannot be cleared
     * the launcher stays signed in, which is true, and says so. When they are gone
     * and only the names stayed, it signs out, since the accounts are what a session
     * stands on, and says what is left: the offline name the next start may sign in
     * under. Each attempt says its own outcome: one that clears what an earlier one
     * could not takes that one's notice back.
     */
    fun signOut(): Job =
        scope.launch {
            try {
                withContext(Dispatchers.IO) { accounts.clear() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Signing out failed: the stored accounts could not be cleared", e)
                troubles.failed(AccountTrouble.SignOut, e)
                // Some may have gone before the failure, so the list is read again.
                accountsChanged()
                return@launch
            }
            troubles.cleared(AccountTrouble.SignOut)
            try {
                withContext(Dispatchers.IO) {
                    settings.updateSettings { it.copy(preferredFaceProvider = null, offlinePlayerName = null) }
                }
                troubles.cleared(AccountTrouble.NameKept)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Signed out, but the face choice and the offline name could not be cleared", e)
                troubles.failed(AccountTrouble.NameKept, e)
            }
            set(null, resolved = true)
            accountsChanged()
        }

    /**
     * The provider [session] most likely came from, by its shape alone: an offline
     * identity is offline's, a session that carries a refresh token is of a provider that
     * renews, and any other of one that does not. For a caller that cannot
     * ask the store, [providerOf] asks it.
     */
    fun providerGuess(session: SessionData): String {
        if (session.offline) return AccountKeys.OFFLINE
        val accounts = registry.all.filter { it !is NameAuthProvider }
        return (accounts.firstOrNull { (it is RefreshableAuthProvider) == (session.refreshToken != null) } ?: accounts.firstOrNull())?.id ?: AccountKeys.OFFLINE
    }

    /** The provider whose stored account [session] is, or [providerGuess] where none matches. Reads the store. */
    fun providerOf(session: SessionData): String = providerOf(session, accounts, ::providerGuess)

    /** Stops the startup sign-in and a sign-out still under way. */
    override fun close() {
        scope.cancel()
    }

    private fun set(signed: Signed?, resolved: Boolean) = synchronized(lock) {
        current = signed
        if (resolved) resolving = false
        _state.value = viewOf(signed)
    }

    private fun viewOf(signed: Signed?): SessionState = when {
        signed != null -> SessionState.SignedIn(signed.session.toView(signed.provider))
        resolving -> SessionState.Resolving
        else -> SessionState.SignedOut
    }

    private suspend fun signInFromStore() {
        var attempt = 0
        // Who this sign-in has made the launcher so far: nobody, or the stored account while its service is not reached.
        var held: Signed? = null
        val refused = HashSet<String>()
        while (stillIs(held)) {
            val resolution = try {
                checks.turn.withLock { if (stillIs(held)) resolve(refused) else return }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("The startup sign-in failed, the launcher stays signed out", e)
                troubles.failed(AccountTrouble.SignIn, e)
                settleSignedOut(held)
                return
            }
            when (resolution) {
                is Resolved.Success -> {
                    // The form stays usable while a pass is in flight, so the person may
                    // have signed in by hand while this one waited on the network.
                    val taken = synchronized(lock) {
                        (current === held).also { if (it) set(Signed(resolution.session, resolution.provider), resolved = true) }
                    }
                    if (taken) troubles.cleared(AccountTrouble.SignIn) else ActionRing.record("Auto-login answered after a manual sign-in; the manual one stays")
                    return
                }
                Resolved.Stop -> {
                    settleSignedOut(held)
                    return
                }
                is Resolved.NetworkDown -> {
                    // Once: the account is the launcher's while the retries go on quietly, and a sign-in made by hand
                    // or a sign-out meanwhile stays.
                    synchronized(lock) {
                        if (held == null && current == null) held = Signed(resolution.session, resolution.provider).also { set(it, resolved = true) }
                    }
                    val delayMs = AutoLoginCoordinator.retryDelayMs(attempt)
                    attempt += 1
                    ActionRing.record("Auto-login: network down, retry #$attempt in ${delayMs / 1000}s")
                    delay(delayMs.milliseconds)
                }
            }
        }
    }

    private fun stillIs(held: Signed?): Boolean = synchronized(lock) { current === held }

    // Signed out, unless somebody signed in by hand meanwhile.
    private fun settleSignedOut(held: Signed?) {
        val kept = synchronized(lock) {
            (current !== held).also { if (!it) set(null, resolved = true) }
        }
        if (kept) ActionRing.record("Auto-login found no session after a manual sign-in; the manual one stays")
    }

    private sealed interface Resolved {
        class Success(val session: SessionData, val provider: String) : Resolved

        /** The service of the stored account was not reached. */
        class NetworkDown(val session: SessionData, val provider: String) : Resolved
        data object Stop : Resolved
    }

    /**
     * One pass: the stored account that fronts the launcher, and where it cannot go on, the one of each other provider,
     * in the order they would front it. A password changed with one service leaves the accounts of the others as good as
     * they were.
     *
     * [refused] holds the providers whose account did not go on, over every pass, so that none is asked twice with what
     * it has refused.
     */
    private suspend fun resolve(refused: MutableSet<String>): Resolved {
        val current = withContext(Dispatchers.IO) { settings.getSettings() }
        val face = withContext(Dispatchers.IO) { accounts.primarySession(current.preferredFaceProvider) }
        val fronts = withContext(Dispatchers.IO) { face?.let { providerOf(it) } } ?: return resolveAs(current, face, null)
        val others = registry.all.filter { it !is NameAuthProvider && it.id != fronts }.map { it.id }.sortedBy(registry::faceOrderOf)
        for (provider in (listOf(fronts) + others).filter { it !in refused }) {
            val account = (if (provider == fronts) face else withContext(Dispatchers.IO) { accounts.accountFor(provider) }) ?: continue
            val resolved = resolveAs(current, account, provider)
            if (resolved != Resolved.Stop) return resolved
            refused += provider
            log.info("The stored account of {} does not go on, the next one is tried", provider)
            ActionRing.record("Auto-login: the account of $provider does not go on")
        }
        return Resolved.Stop
    }

    /** What the account [saved] of [from] and the settings say, with the store told what that changed. */
    private suspend fun resolveAs(current: SettingsData, saved: SessionData?, from: String?): Resolved {
        val resolution = withContext(Dispatchers.IO) {
            AutoLoginCoordinator.resolveSession(
                settings    = current,
                saved       = saved,
                authService = from?.let(registry::get),
                renew       = from?.takeIf(renewals::renews)?.let(::renewing),
                byName      = registry.byName,
                check       = { auth, session -> checks.check(auth, session, launching = false) },
            )
        }
        return when (resolution) {
            is AutoLoginCoordinator.Resolution.Success -> {
                // A session made from a name alone is no account's, whatever was stored.
                val provider = from?.takeIf { !resolution.session.offline } ?: providerGuess(resolution.session)
                keep(resolution, saved, provider)
                Resolved.Success(resolution.session, provider)
            }
            AutoLoginCoordinator.Resolution.NetworkDown ->
                if (saved == null || from == null) Resolved.Stop else Resolved.NetworkDown(saved, from)
            AutoLoginCoordinator.Resolution.NoCredentials,
            AutoLoginCoordinator.Resolution.Rejected -> Resolved.Stop
        }
    }

    /**
     * Renews the stored account of [provider] the pass goes with, unless a launch has done so while this one waited.
     * What it gets is written over that account and never makes it the active one: a renewal is no choice of account.
     */
    private fun renewing(provider: String): suspend (SessionData) -> SessionData = { account ->
        renewals.renew(
            provider,
            read = { accounts.loadSession(provider, account.accountId) ?: account },
            due = { it.accessToken == account.accessToken },
            keep = { fresh ->
                val _ = runCatching { accounts.refreshStored(provider, fresh) }
                    .onFailure { log.warn("Auto-login could not record the renewed session", it) }
            },
        )
    }

    /** Writes back to the account store what a successful startup sign-in changed in it. */
    private suspend fun keep(resolution: AutoLoginCoordinator.Resolution.Success, saved: SessionData?, provider: String) {
        val session = resolution.session
        // A renewal has written its session already, and the list only has to be read again.
        var changed = session.refreshToken != null && session.refreshToken != saved?.refreshToken
        // The sign-in retired the uid the store holds, and whatever is signed later
        // from the stored account, a skin upload among them, needs the one it minted.
        if (resolution.signedIn) {
            withContext(Dispatchers.IO) {
                runCatching {
                    accounts.refreshStored(provider, session)
                }.onFailure {
                    log.warn("Auto-login could not record the refreshed session", it)
                }
            }
            changed = true
        }
        // The sign-in that just ran met the second factor, and it is the only thing
        // that could have said so. Unrecorded, the next start would spend another
        // login, and each one invalidates the session the player has in hand.
        if (session.twoFactor && saved?.twoFactor != true) {
            withContext(Dispatchers.IO) { accounts.markTwoFactor(provider, session) }
            ActionRing.record("Auto-login met the second factor: the account is marked")
            changed = true
        }
        if (changed) accountsChanged()
    }

    private companion object {
        val log = LoggerFactory.getLogger(SessionStore::class.java)
    }
}
