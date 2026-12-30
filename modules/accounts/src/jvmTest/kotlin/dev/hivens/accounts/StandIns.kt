package dev.hivens.accounts

import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.RefreshableAuthProvider
import dev.hivens.accounts.provider.api.SessionCheck
import dev.hivens.accounts.provider.api.SessionData
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStore

/** An account store that keeps what it is told, one account per provider. */
internal class MemoryAccounts : AccountStore {
    val byProvider = LinkedHashMap<String, SessionData>()
    var preferredFallback: List<String> = listOf("microsoft", "smartycraft")

    /** A keyring that will not open: every session read throws, the metadata stays readable. */
    @Volatile var lockedSecrets = false
    /** A store that lists accounts but gives no face for them, as a keyring that fails half way does. */
    @Volatile var noFace = false

    @Synchronized override fun load(): SessionData? = byProvider.values.firstOrNull()
    @Synchronized override fun accountFor(providerId: String): SessionData? = byProvider[providerId]
    @Synchronized override fun refreshStored(providerId: String, session: SessionData) {
        val _ = byProvider.computeIfPresent(providerId) { _, kept ->
            if (kept.accountId != session.accountId) kept
            else session.copy(cachedPassword = session.cachedPassword ?: kept.cachedPassword, refreshToken = session.refreshToken ?: kept.refreshToken)
        }
    }
    @Synchronized override fun saveAccount(session: SessionData, providerId: String, makeActive: Boolean) {
        byProvider[providerId] = session
    }
    /** The names of the accounts marked and cleared. */
    val marked = CopyOnWriteArrayList<String>()
    val cleared = CopyOnWriteArrayList<String>()
    override fun markTwoFactor(providerId: String, session: SessionData) {
        marked += session.playerName
    }
    override fun clearTwoFactor(providerId: String, session: SessionData) {
        cleared += session.playerName
    }
    @Synchronized override fun listAccounts(): List<StoredAccount> =
        byProvider.map { (provider, s) -> StoredAccount(provider, s.uuid.ifBlank { s.playerName }, s.playerName, s.uuid, s.playerName) }
    override fun activeAccountId(): String? = null
    /** Called with every face the store gives, outside the store's lock, before the caller gets it. */
    @Volatile var onFace: (SessionData?) -> Unit = {}

    override fun primarySession(preferredProviderId: String?): SessionData? = face(preferredProviderId).also(onFace)
    @Synchronized private fun face(preferredProviderId: String?): SessionData? =
        if (noFace) null else preferredProviderId?.let { byProvider[it] } ?: preferredFallback.firstNotNullOfOrNull { byProvider[it] }
    @Synchronized override fun loadSession(providerId: String, accountId: String): SessionData? {
        if (lockedSecrets) error("the keyring is locked")
        return byProvider[providerId]
    }
    override fun setActive(providerId: String, accountId: String) = Unit
    @Synchronized override fun removeAccount(providerId: String, accountId: String) {
        byProvider.remove(providerId)
    }
    @Synchronized override fun clear() = byProvider.clear()
}

/** What the person chose about their accounts, in memory. */
internal class MemorySettings(initial: AccountSettings = AccountSettings()) : SettingsStore<AccountSettings> {
    private val kept = MutableStateFlow(initial)
    override val value: StateFlow<AccountSettings> = kept.asStateFlow()
    override val readOnly: Boolean = false
    override fun update(change: SettingsChange<AccountSettings>) = kept.update(change::apply)
}

/** Keeps what it was told and was not taken back. */
internal class RecordingTroubles : AccountTroubles {
    val failed = CopyOnWriteArrayList<AccountTrouble>()
    override fun failed(trouble: AccountTrouble, cause: Throwable) {
        failed += trouble
    }
    override fun cleared(trouble: AccountTrouble) {
        failed -= trouble
    }
}

/**
 * A password provider that answers each login with what [logins] says next and each
 * second factor with what [codes] says next: a session, or an exception to throw. A check of a session is answered with
 * what [checks] says next, and as by a provider that has no answer where it says nothing.
 */
internal class ScriptedProvider(
    override val id: String = "smartycraft",
    secondFactor: Boolean = true,
) : AuthProvider {
    override val displayName: String = "SmartyCraft"
    override val capabilities = AuthCapabilities(supports2FA = secondFactor)
    val logins = ArrayDeque<Any>()
    val codes = ArrayDeque<Any>()
    val checks = ArrayDeque<Any>()

    /** The tokens of the sessions checked. */
    val checked = CopyOnWriteArrayList<String>()

    /** Runs while the provider has a code, before it answers. */
    @Volatile var onCode: () -> Unit = {}
    val asked = CopyOnWriteArrayList<String>()

    override suspend fun check(session: SessionData): SessionCheck {
        checked += session.accessToken
        return when (val next = checks.removeFirstOrNull()) {
            null -> super.check(session)
            is SessionCheck -> next
            is Exception -> throw next
            else -> error("not an answer: $next")
        }
    }

    override suspend fun login(username: String, password: String): SessionData {
        asked += "login $username"
        return answer(logins.removeFirstOrNull() ?: error("no login scripted"))
    }

    override suspend fun completeTwoFactor(username: String, password: String, continuation: String, code: String): SessionData {
        asked += "code $code for $continuation"
        onCode()
        return answer(codes.removeFirstOrNull() ?: error("no code scripted"))
    }

    private fun answer(next: Any): SessionData = when (next) {
        is SessionData -> next
        is Exception -> throw next
        else -> error("not an answer: $next")
    }
}

/**
 * A provider that signs in with a code and renews a session without asking, answering each renewal with what [answers]
 * says next. The refresh token it gives instead of `r` is `r+`, and an access token that is a number runs out at it.
 */
internal class RenewingProvider(override val id: String = "microsoft") : AuthProvider, RefreshableAuthProvider {
    override val displayName: String = "Microsoft"
    override val capabilities = AuthCapabilities(supports2FA = false, supportsDeviceCode = true)
    val answers = ArrayDeque<Any>()
    val asked = CopyOnWriteArrayList<String>()

    /** What a renewal waits for between the new refresh token and its answer, or null where it does not. */
    @Volatile var held: CompletableDeferred<Unit>? = null

    override suspend fun login(username: String, password: String): SessionData = error("it takes no password")

    override suspend fun completeTwoFactor(username: String, password: String, continuation: String, code: String): SessionData =
        error("it has no code")

    override fun expiresAt(session: SessionData): Long? = session.accessToken.toLongOrNull()

    override suspend fun refresh(refreshToken: String, rotated: (String) -> Unit): SessionData {
        asked += refreshToken
        rotated("$refreshToken+")
        held?.await()
        return when (val next = answers.removeFirstOrNull() ?: error("no renewal scripted")) {
            is SessionData -> next
            is Exception -> throw next
            else -> error("not an answer: $next")
        }
    }
}
