package dev.hivens.ui.accounts

import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthCapabilities
import dev.hivens.auth.AuthStatus
import dev.hivens.auth.NameUuid
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.NameAuthProvider
import dev.hivens.auth.StoredAccount
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.auth.SessionData
import dev.hivens.core.data.SettingsData
import dev.hivens.core.security.SslBypassEntry
import dev.hivens.core.security.SslBypassStore
import kotlinx.coroutines.flow.MutableStateFlow
import dev.hivens.services.Declarations
import java.time.Instant

/** An account store holding [saved] as its one account, or nothing. */
internal class MemoryAccounts(private val saved: SessionData? = null) : AccountStore {
    override fun load(): SessionData? = saved
    override fun accountFor(providerId: String): SessionData? = saved
    override fun refreshStored(providerId: String, session: SessionData) = Unit
    override fun saveAccount(session: SessionData, providerId: String, makeActive: Boolean) = Unit
    override fun markTwoFactor(providerId: String) = Unit
    override fun clearTwoFactor(providerId: String) = Unit
    override fun listAccounts(): List<StoredAccount> = emptyList()
    override fun activeAccountId(): String? = null
    override fun primarySession(preferredProviderId: String?): SessionData? = saved
    override fun loadSession(providerId: String, accountId: String): SessionData? = saved
    override fun setActive(providerId: String, accountId: String) = Unit
    override fun removeAccount(providerId: String, accountId: String) = Unit
    override fun clear() = Unit
}

/** A provider a name is enough for, giving the session the game derives from the name and no token. */
internal class NameOnly : NameAuthProvider {
    override val id: String = "offline"
    override val displayName: String = "Offline"
    override val capabilities: AuthCapabilities = AuthCapabilities(supports2FA = false)
    override fun named(name: String): SessionData =
        SessionData(status = AuthStatus.OK, playerName = name.trim(), uuid = NameUuid.dashlessUuidFor(name.trim()), accessToken = "", offline = true)
}

internal class MemorySettings(initial: SettingsData = SettingsData()) : ISettingsService {
    @Volatile var current: SettingsData = initial
    override fun getSettings(): SettingsData = current
    override fun saveSettings(settings: SettingsData) {
        current = settings
    }
}

internal class NoGrants : SslBypassStore {
    override val bypasses = MutableStateFlow<List<SslBypassEntry>>(emptyList())
    override fun isBypassed(host: String): Boolean = false
    override fun grant(host: String, until: Instant) = Unit
    override fun revoke(host: String) = Unit
}

/**
 * The engine services the accounts module reads from the host, as stand-ins with
 * nobody stored, for a test that brings the module in and is not about signing in.
 */
internal fun Declarations.accountsEngineStandIns(accounts: AccountStore = MemoryAccounts()) {
    single { accounts }
    single<ISettingsService> { MemorySettings() }
    single<AuthProvider> { NameOnly() }
    single<NameAuthProvider> { NameOnly() }
    single { AuthProviderRegistry(listOf(get<NameAuthProvider>())) }
    single<SslBypassStore> { NoGrants() }
}
