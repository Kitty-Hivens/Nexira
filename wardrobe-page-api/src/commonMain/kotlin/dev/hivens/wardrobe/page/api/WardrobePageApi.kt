package dev.hivens.wardrobe.page.api

import dev.hivens.pages.api.ScreenId
import dev.hivens.widget.model.ApiVersion

/**
 * The API of the wardrobe of skins: what another module compiles against to open it ([WardrobePage]). Answered by the
 * module that brings the page, which a document brings in by [ID].
 */
object WardrobePageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.wardrobe.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.wardrobePageApi` Gradle property, which a test holds equal
     * to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The wardrobe of skins: the screen it is shown as and how to open it. */
object WardrobePage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("wardrobe")
}
