package dev.hivens.media.api

import dev.hivens.widget.model.ApiVersion

/**
 * The media API: what a module compiles against to show a video. It opens one over the window through [MediaKeys], places
 * the media module's video widget by its kind [MediaWidgets.Video] with [VideoEmbed] for props, and asks of an address
 * whether it is a video at all ([isVideoUrl], [isVideoServiceUrl], [isPlayableVideoUrl]).
 *
 * Nothing here plays: the module that provides [ID] does, and where no such module is brought in the commands have no
 * answer and the kind is drawn by nothing, so a caller shows its still instead.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses it
 * where this launcher carries a version that does not serve that one.
 */
object MediaApi {
    /** What a manifest names this API by, and what a document names the media module by to bring it in. */
    const val ID: String = "nexira.media"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.mediaApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
