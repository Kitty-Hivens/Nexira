package dev.hivens.home.page.api

import dev.hivens.pages.api.ScreenId
import dev.hivens.widget.model.ApiVersion

/**
 * The API of the home page, where the launcher opens: what another module compiles against to open it ([HomePage]).
 * Answered by the module that brings the page, which a document brings in by [ID].
 */
object HomePageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.home.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.homePageApi` Gradle property, which a test holds equal to
     * this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The home page, where the launcher opens: the screen it is shown as and how to open it. */
object HomePage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("home")
}
