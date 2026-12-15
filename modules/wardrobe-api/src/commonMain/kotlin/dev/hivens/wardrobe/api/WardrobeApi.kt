package dev.hivens.wardrobe.api

import dev.hivens.module.ApiVersion

/** The wardrobe's API: what another module compiles against to read and fire the keys in [WardrobeKeys]. */
object WardrobeApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.wardrobe"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. The
     * module builds stamp their manifests from the `nexira.wardrobeApi` Gradle property, which a test holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
