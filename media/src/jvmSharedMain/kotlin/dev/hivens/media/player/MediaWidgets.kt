package dev.hivens.media.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/** The widgets this module brings, the generated registry of each platform. */
internal expect val mediaWidgets: WidgetRegistry

/**
 * The window's video over everything the window draws, while one is shown: what [MediaKeys.ShowVideo] opened, closed by
 * the person or by [MediaKeys.CloseVideo]. Stood as a resident of the window's composition, which draws nothing while
 * no video is shown.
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
    val close = rememberScopedAction(MediaKeys.CloseVideo) ?: return
    key(shown) { WindowVideo(shown, onDismiss = close) }
}

/**
 * A video in place, as [VideoEmbed] says: a banner's silent loop or a player with controls, whose fullscreen control
 * opens the same video over the window. Draws nothing for an address that is no video, so what lies under it stays.
 */
@Widget(id = "media.video", displayName = "widget.media.video", propsClass = VideoEmbed::class)
@Composable
fun VideoWidget(instance: WidgetInstance) {
    val embed = instance.rememberProps<VideoEmbed>()
    VideoInPlace(embed, Modifier.fillMaxSize())
}

/** [show] over the whole window until [onDismiss]: played over a scrim on a desktop, handed to a phone's video app. */
@Composable
internal expect fun WindowVideo(show: VideoShow, onDismiss: () -> Unit)

/** [embed] played where it stands. A platform that plays nothing in place draws nothing. */
@Composable
internal expect fun VideoInPlace(embed: VideoEmbed, modifier: Modifier)
