package dev.hivens.media.api

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** A video to show over the whole window: its address, a page of a video service or a file, and a still while it loads. */
@Serializable
data class VideoShow(val url: String, val posterUrl: String? = null)

/**
 * The window's video, at the window's level: one at a time over everything the window draws, with sound and controls,
 * until the person closes it or a module does. Showing another takes the place of the one shown.
 */
object MediaKeys {
    /** Shows the video over the window, in place of one shown. */
    val ShowVideo = CommandKey<VideoShow>("media.video.show", ScopeLevel.Window)

    /** The video shown over the window now, or null where none is. */
    val Shown = SourceKey<VideoShow?>("media.video.shown", ScopeLevel.Window)

    /** Closes the video shown over the window, where one is. */
    val CloseVideo = CommandKey<Unit>("media.video.close", ScopeLevel.Window)
}

/** The kinds of the media module's widgets another module places by kind. */
object MediaWidgets {
    /** A video in place, with [VideoEmbed] for its props: a banner's moving picture, or a player inside a page. */
    val Video = WidgetKind("media.video")
}

/**
 * What the video widget plays and how, as its props: placed by a document or by a module that draws it in its own
 * layout. Its fullscreen control shows the same video over the window through [MediaKeys.ShowVideo], where the widget
 * carries controls.
 */
@Serializable
data class VideoEmbed(
    @PropLabel("widget.media.video.url") val url: String = "",
    /** A still shown while the video loads and where it cannot play. */
    @PropLabel("widget.media.video.poster") val posterUrl: String? = null,
    @PropLabel("widget.media.video.autoplay") val autoPlay: Boolean = true,
    @PropLabel("widget.media.video.loop") val loop: Boolean = false,
    @PropLabel("widget.media.video.sound") val sound: Boolean = true,
    @PropLabel("widget.media.video.controls") val controls: Boolean = true,
    /** Whether the picture fills its place, cropped at the edges, rather than fitting whole inside it. */
    @PropLabel("widget.media.video.fill") val fill: Boolean = false,
)

/**
 * The video widget as the instance [id] with [embed] for its props, for a module that draws it by its kind in its own
 * layout, looked up in the registry where the media module brought it.
 */
fun videoWidget(id: String, embed: VideoEmbed): WidgetInstance =
    WidgetInstance(MediaWidgets.Video, id, props = Json.encodeToJsonElement(VideoEmbed.serializer(), embed).jsonObject)
