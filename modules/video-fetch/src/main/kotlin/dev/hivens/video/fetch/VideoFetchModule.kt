package dev.hivens.video.fetch

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.video.fetch.api.VideoFetchApi
import dev.hivens.video.fetch.api.VideoFetchKeys
import dev.hivens.video.fetch.api.VideoFetcher

/** Answers the video fetching API over the fetchers the modules bring, its own for a plain file among them. */
object VideoFetchModule : CompiledModule {
    /** Where the videos are kept, under the data directory, as before the module. */
    const val CACHE: String = "video-cache"

    override val id: String = VideoFetchApi.ID
    override val name: String = "video.fetch.name"
    override val strings: ModuleStrings = ModuleStrings.resources(VideoFetchModule::class.java, VideoFetchApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(VideoFetchApi.ID to VideoFetchApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(VideoFetcher::class.java)
    override val contributions: List<ModuleContribution> = listOf(Keys, FileFetcher)

    private object Keys : KeyContribution {
        override val id: String = "video.fetch.keys"
        override val label: String = "Video fetching"

        override fun declare(keys: ModuleKeys) {
            keys.files(CACHE)
            keys.service(ScopeLevel.App) { context ->
                val taken = context.services.find<TakenContributions>()
                VideoFetches(context.services.get<HostFiles>().claimed(CACHE), context.coroutineScope) { url ->
                    // Asked each time, since a jar comes and goes.
                    taken?.all?.value.orEmpty().ofKind<VideoFetcher>().firstOrNull { it.item.takes(url) }
                }
            }
            keys.source(VideoFetchKeys.Fetches, sample = { emptyMap() }) { app -> flowSource(app.services.get<VideoFetches>().all) }
            keys.command(VideoFetchKeys.Fetch) { app -> command(app.services.get<VideoFetches>()::fetch) }
            keys.command(VideoFetchKeys.Stop) { app -> command(app.services.get<VideoFetches>()::stop) }
        }
    }
}
