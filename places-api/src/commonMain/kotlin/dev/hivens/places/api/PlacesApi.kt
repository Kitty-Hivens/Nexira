package dev.hivens.places.api

import dev.hivens.widget.model.ApiVersion

/**
 * The places API: what a module compiles against to bring a place a navigation leads to ([PlaceContribution]) and what a
 * navigation reads to show the places and open one ([PlacesKeys]).
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses it
 * where this launcher carries a version that does not serve that one.
 */
object PlacesApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.places"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.placesApi` Gradle property, which a test holds equal to this.
     *
     * 1.1: [PlaceGroups] and [PlaceHints], the groups and hints commonly understood alike.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
