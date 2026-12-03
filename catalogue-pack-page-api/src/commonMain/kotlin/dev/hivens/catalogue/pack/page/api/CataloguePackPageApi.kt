package dev.hivens.catalogue.pack.page.api

import dev.hivens.catalogue.api.CataloguePackRef
import dev.hivens.pages.api.PageValue
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.widget.model.ApiVersion

/**
 * The API of a pack of a catalogue source, installed or not: what another module compiles against to open it
 * ([CataloguePackPage]). Answered by the module that brings the page, which a document brings in by [ID].
 */
object CataloguePackPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.catalogue.pack.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.cataloguePackPageApi` Gradle property, which a test holds
     * equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/**
 * A pack of a catalogue source, installed or not: the screen it is shown as, the values it is opened with and how to
 * open it.
 */
object CataloguePackPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("catalogue.pack")

    const val PACK_ID: String = "catalogue.page.pack"

    /** The catalogue's pack the page is about. */
    val Pack: PageValue<CataloguePackRef> = PageValue(PACK_ID, CataloguePackRef.serializer())

    /** The page of the pack [packId] of the source [origin]. */
    fun show(origin: String, packId: String): Show = Show(Screen, mapOf(Pack.of(CataloguePackRef(origin, packId))))
}
