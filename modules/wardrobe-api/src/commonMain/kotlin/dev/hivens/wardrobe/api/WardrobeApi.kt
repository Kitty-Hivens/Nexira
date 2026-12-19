package dev.hivens.wardrobe.api

import dev.hivens.module.ApiVersion

/** The wardrobe's API: what another module compiles against to read and fire the keys in [WardrobeKeys]. */
object WardrobeApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.wardrobe"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. The
     * module builds stamp their manifests from the `nexira.wardrobeApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: a player is a [PlayerRef] and not a name, since two services have players of one name. The wardrobe dresses
     * whoever is playing, [WardrobeView.account], and a service may give its capes itself, [CapeStanding.Given].
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
