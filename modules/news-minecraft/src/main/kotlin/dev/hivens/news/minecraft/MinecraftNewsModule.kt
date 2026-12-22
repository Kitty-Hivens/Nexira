package dev.hivens.news.minecraft

import dev.hivens.http.HttpClientProvider
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsSource
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** What comes out for the game itself: its releases and the news of the Java edition. */
object MinecraftNewsModule : CompiledModule {
    const val ID: String = "nexira.news.minecraft"

    override val id: String = ID
    override val name: String = "news.minecraft.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MinecraftNewsModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(MinecraftSource)
}

internal object MinecraftSource : NewsSource {
    override val id: String = "minecraft"
    override val label: String = "news.minecraft.channel"

    // A release a week is a lot.
    override val recentFor: Duration = 1.hours

    override fun open(services: LevelServices): NewsFeed = MinecraftFeed(services.get<HttpClientProvider>())
}
