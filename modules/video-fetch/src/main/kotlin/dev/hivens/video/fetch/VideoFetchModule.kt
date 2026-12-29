package dev.hivens.video.fetch

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStore
import dev.hivens.services.SettingsStores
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
        private val Settings: SourceKey<VideoSettings> = SourceKey("video.fetch.settings")
        private val Update: CommandKey<SettingsChange<VideoSettings>> = CommandKey("video.fetch.settings.update")

        override val id: String = "video.fetch.keys"
        override val label: String = "Video fetching"

        override fun declare(keys: ModuleKeys) {
            keys.files(CACHE)
            keys.settings(VideoSettingsDomain, Settings, Update)
            keys.service(ScopeLevel.App) { context ->
                val taken = context.services.find<TakenContributions>()
                val wanted = SavedQuality(context.services.find<SettingsStores>()?.of(VideoSettingsDomain))
                VideoFetches(context.services.get<HostFiles>().claimed(CACHE), context.coroutineScope, wanted = wanted) { url ->
                    // Asked each time, since a jar comes and goes.
                    taken?.all?.value.orEmpty().ofKind<VideoFetcher>().firstOrNull { it.item.takes(url) }
                }
            }
            keys.source(VideoFetchKeys.Fetches, sample = { emptyMap() }) { app -> flowSource(app.services.get<VideoFetches>().all) }
            keys.source(VideoFetchKeys.About, sample = { emptyMap() }) { app -> flowSource(app.services.get<VideoFetches>().about) }
            keys.command(VideoFetchKeys.Fetch) { app -> command(app.services.get<VideoFetches>()::fetch) }
            keys.command(VideoFetchKeys.Hold) { app -> command(app.services.get<VideoFetches>()::hold) }
            keys.command(VideoFetchKeys.Release) { app -> command(app.services.get<VideoFetches>()::release) }
            keys.command(VideoFetchKeys.SetQuality) { app -> command(app.services.get<VideoFetches>()::choose) }
            keys.command(VideoFetchKeys.Stop) { app -> command(app.services.get<VideoFetches>()::stop) }
        }
    }
}

/** Kept in the module's settings, and for this start alone where there are none. */
private class SavedQuality(private val settings: SettingsStore<VideoSettings>?) : WantedQuality {
    private var here = VideoSettings().quality
    override var lines: Int
        get() = settings?.value?.value?.quality ?: here
        set(value) {
            here = value
            settings?.update { it.copy(quality = value) }
        }
}
