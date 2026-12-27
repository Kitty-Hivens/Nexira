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

/**
 * Whether the video over the window was asked for by [MediaKeys.ShowVideo], and so plays however it was left. One that
 * came from the page or was turned to goes on as it stood.
 */
internal val Asked: SourceKey<Boolean> = SourceKey("media.video.asked", ScopeLevel.Window)

/** Goes on to another video of [MediaKeys.Playlist], where the one before it is shown and the way it is. */
internal val TurnTo: CommandKey<VideoShow> = CommandKey("media.video.turn", ScopeLevel.Window)

/** The video shown over one window. */
internal class WindowVideo {
    private val video = MutableStateFlow<VideoShow?>(null)
    private val fromPage = MutableStateFlow(false)
    private val byAsking = MutableStateFlow(false)
    val shown: StateFlow<VideoShow?> = video.asStateFlow()
    val expanded: StateFlow<Boolean> = fromPage.asStateFlow()
    val asked: StateFlow<Boolean> = byAsking.asStateFlow()

    fun show(show: VideoShow) = open(show, expanded = false, asked = true)

    fun expand(show: VideoShow) = open(show, expanded = true)

    fun turnTo(show: VideoShow) = open(show, fromPage.value)

    fun close() {
        video.value = null
    }

    private fun open(show: VideoShow, expanded: Boolean, asked: Boolean = false) {
        fromPage.value = expanded
        byAsking.value = asked
        video.value = show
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
        keys.source(Asked, sample = { false }) { window -> flowSource(window.services.get<WindowVideo>().asked) }
        keys.command(MediaKeys.ShowVideo) { window -> command(window.services.get<WindowVideo>()::show) }
        keys.owned(MediaKeys.Playlist) { emptyList() }
        keys.command(TurnTo) { window -> command(window.services.get<WindowVideo>()::turnTo) }
        keys.command(ExpandVideo) { window -> command(window.services.get<WindowVideo>()::expand) }
        keys.command(MediaKeys.CloseVideo) { window ->
            val video = window.services.get<WindowVideo>()
            command { video.close() }
        }
    }
}
