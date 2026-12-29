package dev.hivens.rails.api

import dev.hivens.module.ApiVersion

/** The rails API: what a widget needs to stand in a rail as one of its entries, and the right rail for whatever opens it. See [RailsKeys]. */
object RailsApi {
    const val ID: String = "nexira.rails"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.railsApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
