package dev.hivens.media.player

import dev.hivens.core.net.TransferEngine
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.services.get
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.command
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.service
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What this module's widgets play from: the resolvers that fetch a video into the cache and the scope a player is closed
 * in. The module's own key, which this module declares and answers and no API names.
 */
internal val VideoSourcesKey: SourceKey<VideoSources> = SourceKey("media.sources", ScopeLevel.App)

/** Where a player in place hands its position to the same video opened over the window. The module's own key. */
internal val HandoffsKey: SourceKey<Handoffs> = SourceKey("media.handoffs", ScopeLevel.App)

/** The video shown over one window, and the commands that show and close it. */
internal class WindowVideo {
    private val state = MutableStateFlow<VideoShow?>(null)

    /** The video shown now, or null where none is. */
    val shown: StateFlow<VideoShow?> = state.asStateFlow()

    fun show(video: VideoShow) {
        state.value = video
    }

    fun close() {
        state.value = null
    }
}

/**
 * Every key of [MediaKeys], one window's video for each window, and the module's own keys its widgets play from, made
 * over the engine's transfers under the launcher's data directory.
 */
internal object MediaKeysContribution : KeyContribution {
    override val id: String = "media.keys"
    override val label: String = "Media"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            videoSources(context.services.get<PlatformPaths>().dataDir, context.services.get<TransferEngine>(), context.coroutineScope)
        }
        keys.service(ScopeLevel.App) { Handoffs() }
        keys.service(ScopeLevel.Window) { WindowVideo() }

        keys.source(VideoSourcesKey) { app -> flowSource(MutableStateFlow(app.services.get<VideoSources>())) }
        keys.source(HandoffsKey) { app -> flowSource(MutableStateFlow(app.services.get<Handoffs>())) }

        keys.source(MediaKeys.Shown, sample = { null }) { window -> flowSource(window.services.get<WindowVideo>().shown) }
        keys.command(MediaKeys.ShowVideo) { window -> command(window.services.get<WindowVideo>()::show) }
        keys.command(MediaKeys.CloseVideo) { window ->
            val video = window.services.get<WindowVideo>()
            command { video.close() }
        }
    }
}
