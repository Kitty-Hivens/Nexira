package dev.hivens.pack.versions.page.api

import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel

/**
 * The API of the builds of an installed pack: what another module compiles against to open it ([PackVersionsPage]).
 * Answered by the module that brings the page, [ID].
 */
object PackVersionsPageApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.pack.versions.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.packVersionsPageApi` Gradle property, which a test holds
     * equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 2.1: [PackVersionsPage.Open].
     */
    val VERSION: ApiVersion = ApiVersion(2, 1)
}

 /**
  * The builds of an installed pack: what it kept, what changed in each, and the way to switch. The screen it is shown
  * as and how to open it.
  */
object PackVersionsPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("pack.versions")

    const val OPEN_ID: String = "pack.versions.open"

    /**
     * Shows the builds of the pack of the id given, over whatever page is shown. For what runs a command it holds as
     * data, a notice's button. Anything else shows [show].
     */
    val Open: CommandKey<String> = CommandKey(OPEN_ID, ScopeLevel.Composition)

    /** The builds of the pack [id], which the page reads off the pack page's own value. */
    fun show(id: String): Show = Show(Screen, mapOf(PackPage.Pack.of(id)))
}
