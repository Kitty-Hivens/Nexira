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
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftKeys
import dev.hivens.smartycraft.api.SmartyCraftStanding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.path.readText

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
    override val uses: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        NewsApi.ID to NewsApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(SmartyCraftKeysContribution, SmartyCraftAccounts, SmartyCraftNewsSource)
}

/**
 * What every account stood at as it was last signed in. The bridge says it with a sign-in and nowhere else, so it is kept
 * from there rather than asked for: another sign-in would end the session in hand. Kept over a restart too, since a start
 * that goes on with the session there is signs nobody in.
 */
class SmartyCraftStandings(
    /** What an earlier start kept, null where there is nothing. */
    kept: String? = null,
    private val keep: (content: String) -> Unit = {},
) {
    private val _all = MutableStateFlow(kept?.let(::read).orEmpty())

    /** By the player's uuid without dashes. */
    val all: StateFlow<Map<String, SmartyCraftStanding>> = _all.asStateFlow()

    /** [standing] of the player [uuid], signed in just now. Of the others only those [stored] says are still accounts here stay. */
    internal fun learned(uuid: String, standing: SmartyCraftStanding, stored: (uuid: String) -> Boolean) {
        val now = _all.updateAndGet { before -> before.filterKeys(stored) + (uuid to standing) }
        keep(json.encodeToString(now.mapValues { (_, it) -> Kept(it.balance, it.clan) }))
    }

    @Serializable
    private data class Kept(val balance: Int, val clan: String? = null)

    internal companion object {
        const val FILE_NAME = "standings.json"
        private val json = Json { ignoreUnknownKeys = true }

        /** Nothing where [content] cannot be read: the next sign-in says it anew. */
        private fun read(content: String): Map<String, SmartyCraftStanding> =
            runCatching { json.decodeFromString<Map<String, Kept>>(content) }.getOrNull().orEmpty().mapValues { (_, it) -> SmartyCraftStanding(it.balance, it.clan) }
    }
}

private fun standingsIn(files: HostFiles?): SmartyCraftStandings {
    val file = files?.own?.resolve(SmartyCraftStandings.FILE_NAME) ?: return SmartyCraftStandings()
    return SmartyCraftStandings(runCatching { file.readText() }.getOrNull()) { content ->
        files.write("the balance of the SmartyCraft accounts") { files.publish(file, content) }
    }
}

internal object SmartyCraftKeysContribution : KeyContribution {
    override val id: String = "smartycraft.keys"
    override val label: String = "SmartyCraft"

    override fun declare(keys: ModuleKeys) {
        // Where the bridge answers, which a build from before the module reads out of the same file.
        keys.files(BridgeConfig.CONFIG_FILE_NAME)
        keys.service(ScopeLevel.App) { context ->
            BridgeConfigLoader(Json { ignoreUnknownKeys = true; isLenient = true }).load(context.services.find<HostFiles>()?.claimed(BridgeConfig.CONFIG_FILE_NAME))
        }
        keys.service(ScopeLevel.App) { context -> standingsIn(context.services.find<HostFiles>()) }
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
        return AccountProvider(
            auth = SmartyCraftAuthProvider(http, config, registerUrl = SmartyCraftSite.REGISTER, standings = services.get(), kept = kept),
            appearances = SmartyCraftAppearances(http, config),
            skins = SmartyCraftSkinUpload(http, config),
        )
    }
}
