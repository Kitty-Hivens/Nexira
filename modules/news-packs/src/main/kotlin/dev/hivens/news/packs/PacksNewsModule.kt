package dev.hivens.news.packs

import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.PackSources
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsSource
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PacksApi
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** What came out for the packs a person has. */
object PacksNewsModule : CompiledModule {
    const val ID: String = "nexira.news.packs"

    override val id: String = ID
    override val name: String = "news.packs.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PacksNewsModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION, PacksApi.ID to PacksApi.VERSION, CatalogueApi.ID to CatalogueApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(PacksSource)
}

internal object PacksSource : NewsSource {
    override val id: String = "packs"
    override val label: String = "news.packs.channel"

    // A question to a source for every pack, so not on every look.
    override val recentFor: Duration = 1.hours

    override fun open(services: LevelServices): NewsFeed = PacksFeed(services.get<PackRepository>(), services.get<PackSources>())
}
