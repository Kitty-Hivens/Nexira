package dev.hivens.library.page.api

import dev.hivens.pages.api.ScreenId
import dev.hivens.widget.model.ApiVersion

/**
 * The API of the library of the player's packs: what another module compiles against to open it ([LibraryPage]).
 * Answered by the module that brings the page, which a document brings in by [ID].
 */
object LibraryPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.library.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.libraryPageApi` Gradle property, which a test holds equal to
     * this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The library of the player's packs: the screen it is shown as and how to open it. */
object LibraryPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("library")
}
