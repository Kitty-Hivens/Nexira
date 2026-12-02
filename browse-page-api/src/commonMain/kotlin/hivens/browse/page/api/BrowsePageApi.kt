package hivens.browse.page.api

import hivens.pages.api.PageValue
import hivens.pages.api.ScreenId
import hivens.pages.api.Show
import hivens.widget.model.ApiVersion
import kotlinx.serialization.builtins.serializer

/**
 * The API of the catalogue browse, which searches the sources the catalogue lists: what another module compiles against
 * to open it ([BrowsePage]). Answered by the module that brings the page, which a document brings in by [ID].
 */
object BrowsePageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.browse.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.browsePageApi` Gradle property, which a test holds equal to
     * this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/**
 * The catalogue browse, which searches the sources the catalogue lists: the screen it is shown as, the values it is
 * opened with and how to open it.
 */
object BrowsePage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("browse")

    const val INTO_ID: String = "catalogue.page.into"

    /** The pack a browse was opened from and installs into, by its id. None where it was opened on its own. */
    val Into: PageValue<String> = PageValue(INTO_ID, String.serializer())

    /** The browse opened from inside the pack [packId], which every install from it goes into. */
    fun into(packId: String): Show = Show(Screen, mapOf(Into.of(packId)))
}
