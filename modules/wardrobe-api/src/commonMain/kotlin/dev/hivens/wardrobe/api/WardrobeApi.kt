package dev.hivens.wardrobe.api

import dev.hivens.module.ApiVersion

/** The wardrobe API: the keys in [WardrobeKeys]. */
object WardrobeApi {
    /** The manifest id of this API, and the id a requirement names the module by. */
    const val ID: String = "nexira.wardrobe"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.wardrobeApi` Gradle property.
     *
     * 3.0: [PlayerRef.provider] has no default, and [PlayerRef.key] is made alike for every service.
     * 2.0: a player is a [PlayerRef], not a name. [WardrobeView.account] and [CapeStanding.Given].
     */
    val VERSION: ApiVersion = ApiVersion(3, 0)
}
