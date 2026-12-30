package dev.hivens.ui.accounts

import dev.hivens.accounts.AccountStore
import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.StoredAccount
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.services.Declarations
import dev.hivens.services.SettingsStores
import dev.hivens.settings.files.LegacySettings
import dev.hivens.settings.files.SettingsDomainFiles
import java.nio.file.Path

/** An account store holding [saved] as its one account, or nothing. */
internal class MemoryAccounts(private val saved: SessionData? = null) : AccountStore {
    override fun load(): SessionData? = saved
    override fun accountFor(providerId: String): SessionData? = saved
    override fun refreshStored(providerId: String, session: SessionData) = Unit
    override fun saveAccount(session: SessionData, providerId: String, makeActive: Boolean) = Unit
    override fun markTwoFactor(providerId: String, session: SessionData) = Unit
    override fun clearTwoFactor(providerId: String, session: SessionData) = Unit
    override fun listAccounts(): List<StoredAccount> = emptyList()
    override fun activeAccountId(): String? = null
    override fun primarySession(preferredProviderId: String?): SessionData? = saved
    override fun loadSession(providerId: String, accountId: String): SessionData? = saved
    override fun setActive(providerId: String, accountId: String) = Unit
    override fun removeAccount(providerId: String, accountId: String) = Unit
    override fun clear() = Unit
}

/** A provider that is asked nothing by an account with a second factor, which goes on as it is stored. */
internal class QuietProvider : AuthProvider {
    override val id: String = "service"
    override val displayName: String = "Service"
    override val capabilities: AuthCapabilities = AuthCapabilities(supports2FA = true)
    override suspend fun login(username: String, password: String): SessionData = error("nobody is signed in here")
}

/** What the accounts module reads from the host, for a test that brings the module in and is not about signing in. */
internal fun Declarations.accountsEngineStandIns(dir: Path) {
    single<SettingsStores> { SettingsDomainFiles(dir.resolve(SettingsDomainFiles.DIRECTORY), LegacySettings.None) }
}
