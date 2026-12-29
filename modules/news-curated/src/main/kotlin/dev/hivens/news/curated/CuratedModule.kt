package dev.hivens.news.curated

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsSource
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.services.LevelServices
import dev.hivens.services.find
import kotlin.time.Duration

/** The curated news channel, a pool of lines that needs neither the network nor an address. */
object CuratedModule : CompiledModule {
    const val ID: String = "nexira.news.curated"

    /** The pool a person keeps in place of the one that ships, under the data directory. */
    const val POOL_FILE: String = "news-curated.txt"

    override val id: String = ID
    override val name: String = "news.curated.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CuratedModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(CuratedKeys, CuratedSource)
}

internal object CuratedKeys : KeyContribution {
    override val id: String = "news.curated.keys"
    override val label: String = "Curated news"

    override fun declare(keys: ModuleKeys) = keys.files(CuratedModule.POOL_FILE)
}

internal object CuratedSource : NewsSource {
    override val id: String = "curated"
    override val label: String = "news.curated.channel"
    override val order: NewsOrder = NewsOrder.Sample

    // A pool edited by hand while the launcher runs shows on the next look.
    override val recentFor: Duration = Duration.ZERO

    override fun open(services: LevelServices): NewsFeed = CuratedFeed(services.find<HostFiles>()?.claimed(CuratedModule.POOL_FILE))
}
