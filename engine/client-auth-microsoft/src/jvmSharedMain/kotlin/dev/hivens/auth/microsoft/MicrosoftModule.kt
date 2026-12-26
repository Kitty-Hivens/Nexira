package dev.hivens.auth.microsoft

import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.http.HttpClientProvider
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.services.LevelServices
import dev.hivens.services.find
import dev.hivens.services.get
import kotlinx.serialization.json.Json

/** Accounts of Microsoft, which are licences of the game, as the application carries them: compiled in. */
object MicrosoftModule : CompiledModule {
    const val ID: String = "nexira.microsoft"

    /** The file under the data directory that names another application to sign in as. */
    const val CONFIG_FILE: String = "msa-config.json"

    override val id: String = ID
    override val name: String = "microsoft.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MicrosoftModule::class.java, ID)

    // The contract its accounts are brought by.
    override val requires: Map<String, ApiVersion> = mapOf(AccountProviderApi.ID to AccountProviderApi.VERSION)

    // How an account looks and how a skin put on it ended is said in the accounts' words.
    override val uses: Map<String, ApiVersion> = mapOf(AccountsApi.ID to AccountsApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(MicrosoftKeys, MicrosoftAccounts)
}

/** Claims the file, which a build from before the module reads as well. */
internal object MicrosoftKeys : KeyContribution {
    override val id: String = "microsoft.keys"
    override val label: String = "Microsoft"

    override fun declare(keys: ModuleKeys) = keys.files(MicrosoftModule.CONFIG_FILE)
}

internal object MicrosoftAccounts : AccountProviderContribution {
    override val id: String = "microsoft.accounts"
    override val label: String = "microsoft.name"
    override val provider: String = MsaAuthProvider.PROVIDER_KEY
    override val rank: Int = 10

    override fun open(services: LevelServices, kept: KeptSessions): AccountProvider? {
        val config = MsaConfigLoader(Json { ignoreUnknownKeys = true; isLenient = true }).load(services.find<HostFiles>()?.claimed(MicrosoftModule.CONFIG_FILE))
        if (!config.enabled) return null
        val http = services.get<HttpClientProvider>()
        val wardrobe = MsaWardrobe(http, kept::of)
        return AccountProvider(MsaAuthProvider(http, config.clientId), appearances = wardrobe, skins = wardrobe)
    }
}
