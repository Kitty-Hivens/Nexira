package dev.hivens.media.api

import dev.hivens.scope.CommandKey
import dev.hivens.widget.model.PropLabel
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * A video to show over the window. [url] is a file or a video service page. [posterUrl] is its picture, shown while it loads
 * and beside its name. [title] and [by] say what it is and who made it, where whoever shows it knows: without them the page,
 * the tags in the file and the address are asked in turn.
 */
@Serializable
data class VideoShow(val url: String, val posterUrl: String? = null, val title: String? = null, val by: String? = null)

/** Window-level keys of the video shown over the window, with sound and controls. One at a time. */
object MediaKeys {
    /** Shows a video over the window, replacing the current one, and plays it from where it was left, paused there or not. */
    val ShowVideo = CommandKey<VideoShow>("media.video.show", ScopeLevel.Window)

    /** The video shown now, or null. */
    val Shown = SourceKey<VideoShow?>("media.video.shown", ScopeLevel.Window)

    val CloseVideo = CommandKey<Unit>("media.video.close", ScopeLevel.Window)

    /**
     * The videos of the page the person is on, in their order, which the page publishes for as long as it is there. One of
     * them shown over the window leads to the one before and after it, and is called what it is called here.
     */
    val Playlist = SourceKey<List<VideoShow>>("media.video.playlist", ScopeLevel.Window)
}

/** Widget kinds of the media module, for placing by kind. */
object MediaWidgets {
    /** A video in place, with [VideoEmbed] props. */
    val Video = WidgetKind("media.video")
}

/**
 * Props of the video widget. With [controls], its fullscreen control shows the same video over the window through
 * [MediaKeys.ShowVideo]. [posterUrl] is shown while loading and where the video cannot play. [fill] crops the video to
 * fill its place instead of fitting it whole.
 */
@Serializable
data class VideoEmbed(
    @PropLabel("widget.media.video.url") val url: String = "",
    @PropLabel("widget.media.video.poster") val posterUrl: String? = null,
    @PropLabel("widget.media.video.autoplay") val autoPlay: Boolean = true,
    @PropLabel("widget.media.video.loop") val loop: Boolean = false,
    @PropLabel("widget.media.video.sound") val sound: Boolean = true,
    @PropLabel("widget.media.video.controls") val controls: Boolean = true,
    @PropLabel("widget.media.video.fill") val fill: Boolean = false,
)

/** The video widget instance [id] with [embed] props, for a module that draws it by kind in its own layout. */
fun videoWidget(id: String, embed: VideoEmbed): WidgetInstance =
    WidgetInstance(MediaWidgets.Video, id, props = Json.encodeToJsonElement(VideoEmbed.serializer(), embed).jsonObject)
