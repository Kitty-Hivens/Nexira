package hivens.update.api

import hivens.widget.model.ApiVersion

/**
 * The launcher update's API: what another module compiles against to read the update in [UpdateKeys] and act on it.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses it
 * where this launcher carries a version that does not serve that one (see [ApiVersion.serves]).
 */
object UpdateApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.update"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type, a new
     * case of a sealed value included.
     *
     * The module builds stamp their manifests from the `nexira.updateApi` Gradle property, which a test holds equal to
     * this.
     *
     * 1.1: [UpdateKeys.ShowDetails] and [UpdateKeys.DetailsAsked], the ask for the update's details and its count.
     */
    val VERSION: ApiVersion = ApiVersion(1, 1)
}
