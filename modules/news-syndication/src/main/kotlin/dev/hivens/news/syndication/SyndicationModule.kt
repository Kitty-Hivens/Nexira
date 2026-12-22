package dev.hivens.news.syndication

import dev.hivens.http.HttpClientProvider
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.news.api.NewsAddress
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsSource
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.service
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStore
import dev.hivens.services.SettingsStores
import dev.hivens.services.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The news channel of an RSS or Atom address the person names. No address ships with it. */
object SyndicationModule : CompiledModule {
    const val ID: String = "nexira.news.syndication"

    override val id: String = ID
    override val name: String = "news.syndication.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SyndicationModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(SyndicationKeys, SyndicationSource)
}

/** The address, empty while the person named none. */
@Serializable
data class SyndicationSettings(val address: String = "")

/**
 * The address, in `news.syndication.json`. The launcher kept it in its one settings file as `altNewsFeedUrl`, where a
 * build from before the module still reads it.
 */
object SyndicationSettingsDomain : SettingsDomain<SyndicationSettings>("news.syndication", SyndicationSettings.serializer()) {
    private const val FORMER = "altNewsFeedUrl"

    override fun defaults(): SyndicationSettings = SyndicationSettings()

    override fun imported(legacy: JsonObject, current: SyndicationSettings?): SyndicationSettings? =
        (legacy[FORMER] as? JsonPrimitive)?.let { SyndicationSettings(it.contentOrNull.orEmpty().trim()) }

    override fun mirrored(value: SyndicationSettings): Map<String, JsonElement> =
        mapOf(FORMER to if (value.address.isBlank()) JsonNull else JsonPrimitive(value.address))
}

/** The domain's keys. They stay in here: the address is read and named through the news API. */
internal object SyndicationKeys : KeyContribution {
    override val id: String = "news.syndication.keys"
    override val label: String = "News by RSS and Atom"

    override fun declare(keys: ModuleKeys) {
        keys.settings(SyndicationSettingsDomain, SourceKey("news.syndication.settings"), CommandKey("news.syndication.settings.update"))
        keys.service(ScopeLevel.App) { context ->
            KeptAddress(context.services.get<SettingsStores>().of(SyndicationSettingsDomain), context.coroutineScope)
        }
    }
}

internal class KeptAddress(private val store: SettingsStore<SyndicationSettings>, scope: CoroutineScope) : NewsAddress {
    override val value: StateFlow<String> =
        store.value.map { it.address }.stateIn(scope, SharingStarted.Eagerly, store.value.value.address)

    override fun set(address: String) = store.update(SettingsChange { it.copy(address = address) })
}

internal object SyndicationSource : NewsSource {
    override val id: String = "syndication"
    override val label: String = "news.syndication.channel"
    override val order: NewsOrder = NewsOrder.Sample

    override fun open(services: LevelServices): NewsFeed = SyndicationFeed(services.get<HttpClientProvider>(), services.get<KeptAddress>())
}
