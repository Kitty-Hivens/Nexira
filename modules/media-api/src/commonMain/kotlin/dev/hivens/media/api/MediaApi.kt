package dev.hivens.media.api

import dev.hivens.module.ApiVersion

/**
 * The media API, for showing video: over the window through [MediaKeys], or in place as the widget
 * [MediaWidgets.Video] with [VideoEmbed] props. [isVideoUrl], [isVideoServiceUrl] and [isPlayableVideoUrl] classify an
 * address.
 *
 * The media module plays. Without it the commands have no answer and the widget is not drawn, so a caller shows its
 * still image instead.
 */
object MediaApi {
    /** The manifest id of this API, and the id a document brings the media module in by. */
    const val ID: String = "nexira.media"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.mediaApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
