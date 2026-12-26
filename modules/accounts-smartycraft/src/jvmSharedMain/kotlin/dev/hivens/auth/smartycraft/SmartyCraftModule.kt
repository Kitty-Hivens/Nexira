package dev.hivens.auth.smartycraft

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
import dev.hivens.news.api.NewsApi
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftKeys
import dev.hivens.smartycraft.api.SmartyCraftStanding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

/**
 * SmartyCraft as the application carries it, compiled in: its accounts, what they alone have, and the news of its site.
 * Everything it asks goes to the bridge ([BridgeConfig]).
 */
object SmartyCraftModule : CompiledModule {
    override val id: String = SmartyCraftApi.ID
    override val name: String = "smartycraft.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SmartyCraftModule::class.java, SmartyCraftApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SmartyCraftApi.ID to SmartyCraftApi.VERSION)

    // The contract its accounts are brought by.
    override val requires: Map<String, ApiVersion> = mapOf(AccountProviderApi.ID to AccountProviderApi.VERSION)

    // How an account looks and how a skin or a cape put on it ended is said in the accounts' words, and the site's news is a channel.
    // What the person can adjust of it has a section in the launcher's settings, where there is such a page.
    override val uses: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        NewsApi.ID to NewsApi.VERSION,
        SettingsPageApi.ID to SettingsPageApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(SmartyCraftKeysContribution, SmartyCraftAccounts, SmartyCraftNewsSource, SmartyCraftSection)
}

/**
 * What every account stood at as it was last signed in, in memory. The bridge says it with a sign-in and nowhere else,
 * so it is kept from there rather than asked for: another sign-in would end the session in hand.
 */
class SmartyCraftStandings {
    private val _all = MutableStateFlow<Map<String, SmartyCraftStanding>>(emptyMap())

    /** By the player's uuid without dashes. */
    val all: StateFlow<Map<String, SmartyCraftStanding>> = _all.asStateFlow()

    internal fun learned(uuid: String, standing: SmartyCraftStanding) = _all.update { it + (uuid to standing) }
}

internal object SmartyCraftKeysContribution : KeyContribution {
    private val Settings: SourceKey<SmartyCraftSettings> = SourceKey("smartycraft.settings")
    private val UpdateSettings: CommandKey<SettingsChange<SmartyCraftSettings>> = CommandKey("smartycraft.settings.update")

    override val id: String = "smartycraft.keys"
    override val label: String = "SmartyCraft"

    override fun declare(keys: ModuleKeys) {
        keys.settings(SmartyCraftSettingsDomain, Settings, UpdateSettings)
        keys.source(SmartyCraftSection.values, sample = { SmartyCraftSection.valuesOf(SmartyCraftSettings()) }) { app ->
            val kept = app.services.get<SettingsStores>().of(SmartyCraftSettingsDomain).value
            flowSource(kept.map(SmartyCraftSection::valuesOf).stateIn(app.coroutineScope, SharingStarted.Eagerly, SmartyCraftSection.valuesOf(kept.value)))
        }
        keys.command(SmartyCraftSection.change) { app ->
            val store = app.services.get<SettingsStores>().of(SmartyCraftSettingsDomain)
            command { set -> store.update(SmartyCraftSection.changeOf(set)) }
        }
        // Where the bridge answers, which a build from before the module reads out of the same file.
        keys.files(BridgeConfig.CONFIG_FILE_NAME)
        keys.service(ScopeLevel.App) { context ->
            BridgeConfigLoader(Json { ignoreUnknownKeys = true; isLenient = true }).load(context.services.find<HostFiles>()?.claimed(BridgeConfig.CONFIG_FILE_NAME))
        }
        keys.service(ScopeLevel.App) { SmartyCraftStandings() }
        keys.source(SmartyCraftKeys.Standings, sample = { emptyMap() }) { app -> flowSource(app.services.get<SmartyCraftStandings>().all) }
    }
}

internal object SmartyCraftAccounts : AccountProviderContribution {
    override val id: String = "smartycraft.accounts"
    override val label: String = "smartycraft.name"
    override val provider: String = SmartyCraftAuthProvider.PROVIDER_KEY
    override val rank: Int = 10

    override fun open(services: LevelServices, kept: KeptSessions): AccountProvider {
        val http = services.get<HttpClientProvider>()
        val config = services.get<BridgeConfig>()
        val settings = services.get<SettingsStores>().of(SmartyCraftSettingsDomain).value
        return AccountProvider(
            auth = SmartyCraftAuthProvider(http, config, registerUrl = SmartyCraftSite.REGISTER, standings = services.get()) { settings.value },
            appearances = SmartyCraftAppearances(http, config),
            skins = SmartyCraftSkinUpload(http, config),
        )
    }
}
