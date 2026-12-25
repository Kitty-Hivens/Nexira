package dev.hivens.media.player

import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The videos being watched, for this module's own widgets. No API names it. */
internal val ViewingsKey: SourceKey<Viewings> = SourceKey("media.viewings", ScopeLevel.App)

/** Shows a video of the page on the full screen. The module's own, as only its player in place offers it. */
internal val ExpandVideo: CommandKey<VideoShow> = CommandKey("media.video.expand", ScopeLevel.Window)

/** Whether the video over the window came from the page by [ExpandVideo], and goes back there. */
internal val Expanded: SourceKey<Boolean> = SourceKey("media.video.expanded", ScopeLevel.Window)

/** Goes on to another video of [Playlist], where the one before it is shown and the way it is. */
internal val TurnTo: CommandKey<VideoShow> = CommandKey("media.video.turn", ScopeLevel.Window)

/** What [MediaKeys.SetPlaylist] was last told. */
internal val Playlist: SourceKey<List<VideoShow>> = SourceKey("media.video.playlist.now", ScopeLevel.Window)

/** The video shown over one window, and the ones it leads to. */
internal class WindowVideo {
    private val video = MutableStateFlow<VideoShow?>(null)
    private val fromPage = MutableStateFlow(false)
    private val list = MutableStateFlow<List<VideoShow>>(emptyList())
    val playlist: StateFlow<List<VideoShow>> = list.asStateFlow()
    val shown: StateFlow<VideoShow?> = video.asStateFlow()
    val expanded: StateFlow<Boolean> = fromPage.asStateFlow()

    fun show(show: VideoShow) = open(show, expanded = false)

    fun expand(show: VideoShow) = open(show, expanded = true)

    fun turnTo(show: VideoShow) = open(show, fromPage.value)

    fun setPlaylist(videos: List<VideoShow>) {
        list.value = videos
    }

    fun close() {
        video.value = null
    }

    private fun open(show: VideoShow, expanded: Boolean) {
        fromPage.value = expanded
        // The list knows its videos by name, and a page asks for one by its address.
        video.value = list.value.firstOrNull { it.url == show.url } ?: show
    }
}

internal object MediaKeysContribution : KeyContribution {
    override val id: String = "media.keys"
    override val label: String = "Media"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { Viewings() }
        keys.service(ScopeLevel.Window) { WindowVideo() }

        keys.source(ViewingsKey) { app -> flowSource(MutableStateFlow(app.services.get<Viewings>())) }
        keys.source(MediaKeys.Shown, sample = { null }) { window -> flowSource(window.services.get<WindowVideo>().shown) }
        keys.source(Expanded, sample = { false }) { window -> flowSource(window.services.get<WindowVideo>().expanded) }
        keys.command(MediaKeys.ShowVideo) { window -> command(window.services.get<WindowVideo>()::show) }
        keys.source(Playlist, sample = { emptyList() }) { window -> flowSource(window.services.get<WindowVideo>().playlist) }
        keys.command(MediaKeys.SetPlaylist) { window -> command(window.services.get<WindowVideo>()::setPlaylist) }
        keys.command(TurnTo) { window -> command(window.services.get<WindowVideo>()::turnTo) }
        keys.command(ExpandVideo) { window -> command(window.services.get<WindowVideo>()::expand) }
        keys.command(MediaKeys.CloseVideo) { window ->
            val video = window.services.get<WindowVideo>()
            command { video.close() }
        }
    }
}
