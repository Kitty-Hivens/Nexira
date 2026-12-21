package dev.hivens.places.api

import dev.hivens.module.ApiVersion

/** The places API: [PlaceContribution] adds a place, [PlacesKeys] lists places and opens one. */
object PlacesApi {
    const val ID: String = "nexira.places"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.placesApi` Gradle property.
     *
     * 1.1: [PlaceGroups] and [PlaceHints].
     * 2.0: moved into the package `dev.hivens`.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
