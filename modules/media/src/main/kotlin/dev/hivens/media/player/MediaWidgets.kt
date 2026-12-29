package dev.hivens.media.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.system.api.SystemKeys
import dev.hivens.ui.layers.Layer
import dev.hivens.video.api.Video
import dev.hivens.video.api.VideoEngine
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * The window's video over everything the window draws, while one is shown. A resident of the window's composition, which
 * draws nothing the rest of the time.
 */
@Widget(
    id          = "media.fullscreen",
    displayName = "widget.media.fullscreen",
    removable   = false,
    needs       = ["media.video.shown", "media.video.close"],
)
@Composable
fun FullscreenVideoWidget() {
    val shown = rememberScopedSource(MediaKeys.Shown).valueOrNull() ?: return
    val expanded = rememberScopedSource(Expanded).valueOrNull() ?: false
    val asked = rememberScopedSource(Asked).valueOrNull() ?: false
    val close = rememberScopedAction(MediaKeys.CloseVideo) ?: return
    val playlist = rememberScopedSource(MediaKeys.Playlist).valueOrNull().orEmpty()
    // The page knows its videos by name, and one is asked for by its address.
    OverWindow(playlist.firstOrNull { it.url == shown.url } ?: shown, playlist, expanded, asked, close)
}

/**
 * [show] over the whole window, one of [playlist] or a video of its own. One that is [expanded] came from the page by its full screen control, so leaving the full
 * screen leads back there. Any other stays over the window until it is closed. One that was [asked] for by its address plays.
 */
@Composable
private fun OverWindow(show: VideoShow, playlist: List<VideoShow>, expanded: Boolean, asked: Boolean, close: () -> Unit) {
    // A video no module here fetches is watched where it lives.
    val elsewhere = rememberFetch(show.url) == VideoFetch.Elsewhere
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    if (elsewhere && browse != null) {
        LaunchedEffect(show) {
            browse(show.url)
            close()
        }
        return
    }
    val full = rememberFullScreen(atOnce = expanded)
    val leave = { if (full != null && full.entered && !expanded) full.leave() else close() }
    val turn = rememberScopedCommand(TurnTo)
    Layer(visible = true, modal = true, onDismissRequest = leave, dismissOnOutsidePress = false) {
        // By the video, so another begins as another, while the full screen stays.
        key(show.url) {
            WatchedVideo(
                Showing(show),
                Place.Window,
                Modifier.fillMaxSize(),
                full = full?.let { FullControl(it.on, it.entered) { if (it.on) leave() else it.enter() } },
                among = turn?.let { amongOf(show, playlist, it) },
                onStopped = close,
                onClose = close,
                asked = asked,
            )
        }
    }
}

/** The way from [show] to the ones before and after it in [playlist], or null where it is not one of several there. */
internal fun amongOf(show: VideoShow, playlist: List<VideoShow>, turn: (VideoShow) -> Unit): Among? {
    val at = playlist.indexOfFirst { it.url == show.url }
    if (at < 0 || playlist.size < 2) return null
    fun to(index: Int): (() -> Unit)? = playlist.getOrNull(index)?.let { { turn(it) } }
    return Among(to(at - 1), to(at + 1))
}

/**
 * A video in place, as [VideoEmbed] says: a banner's silent loop, or a player whose full screen control shows the same
 * video over the window. Draws nothing for an address that is no video, so what lies under it stays.
 */
@Widget(id = "media.video", displayName = "widget.media.video", propsClass = VideoEmbed::class)
@Composable
fun VideoWidget(instance: WidgetInstance) {
    val embed = instance.rememberProps<VideoEmbed>()
    val url = embed.url.trim()
    if (!isPlayableVideoUrl(url)) return
    if (!embed.controls) return BareVideo(url, embed)
    PagePlayer(Showing(VideoShow(url, embed.posterUrl), embed.sound, paused = !embed.autoPlay, embed.loop, embed.fill), Modifier.fillMaxSize())
}

/** A player on a page, which steps back while the window shows its video and goes on where that left it. */
@Composable
internal fun PagePlayer(showing: Showing, modifier: Modifier, onStopped: (() -> Unit)? = null) {
    val away = rememberScopedSource(MediaKeys.Shown).valueOrNull()?.url == showing.show.url
    val expand = rememberScopedCommand(ExpandVideo)
    WatchedVideo(
        showing, Place.Page, modifier, away,
        full = expand?.let { FullControl(on = false) { it(showing.show) } },
        onStopped = onStopped,
    )
}

/** A video with no controls. Until it plays there is its poster, or what lies under it, and nobody is told of a wait. */
@Composable
private fun BareVideo(url: String, embed: VideoEmbed) {
    // One the window shows is not decoded twice.
    if (rememberScopedSource(MediaKeys.Shown).valueOrNull()?.url == url) return
    val fetch = rememberFetch(url)
    if (embed.posterUrl != null) {
        AsyncImage(embed.posterUrl, contentDescription = null, contentScale = if (embed.fill) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
    val file = (fetch as? VideoFetch.Ready)?.file ?: return
    val name = strings(MediaApi.ID).text("videoStream")
    val opened = remember(file, embed) {
        Bare(VideoEngine.found?.open(PlaybackSource.File(file), PlaybackWant(paused = !embed.autoPlay, loop = embed.loop, name = name), embed.sound))
    }
    opened.video?.Picture(Modifier.fillMaxSize(), embed.fill)
}

/** A [RememberObserver], as the video starts while it is composed: see [Viewings]. */
private class Bare(val video: Video?) : RememberObserver {
    override fun onRemembered() = Unit
    override fun onForgotten() = close()
    override fun onAbandoned() = close()
    private fun close() {
        video?.close()
    }
}
