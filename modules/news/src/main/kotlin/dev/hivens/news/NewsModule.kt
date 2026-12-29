package dev.hivens.news

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsKeys
import dev.hivens.news.api.NewsSource
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import kotlinx.coroutines.flow.MutableStateFlow

/** The news, as one list of channels. It has none of its own: every module that has one brings a [NewsSource]. */
object NewsModule : CompiledModule {
    override val id: String = NewsApi.ID
    override val name: String = "news.name"
    override val strings: ModuleStrings = ModuleStrings.resources(NewsModule::class.java, NewsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(NewsSource::class.java)
    override val contributions: List<ModuleContribution> = listOf(NewsKeysContribution)
}

object NewsKeysContribution : KeyContribution {
    override val id: String = "news.keys"
    override val label: String = "News"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            NewsBoard(context.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList()), context.coroutineScope)
        }
        keys.source(NewsKeys.Channels, sample = { emptyList() }) { app -> flowSource(app.services.get<NewsBoard>().channels) }
        keys.command(NewsKeys.Ask) { app -> command(app.services.get<NewsBoard>()::ask) }
    }
}
