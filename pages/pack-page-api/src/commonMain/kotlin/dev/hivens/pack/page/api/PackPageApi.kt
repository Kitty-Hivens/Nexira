package dev.hivens.pack.page.api

import dev.hivens.pages.api.PageValue
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.module.ApiVersion
import kotlinx.serialization.builtins.serializer

/**
 * The API of an installed pack's page: what another module compiles against to open it ([PackPage]). Answered by the
 * module that brings the page, which a document brings in by [ID].
 */
object PackPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.pack.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.packPageApi` Gradle property, which a test holds equal to
     * this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 2.1: a module brings a style of the page ([PackPageStyleContribution]), and the person chooses one ([PackPageKeys]).
     */
    val VERSION: ApiVersion = ApiVersion(2, 1)
}

/** An installed pack's page: the screen it is shown as, the values it is opened with and how to open it. */
object PackPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("pack")

    const val PACK_ID: String = "pack.page"
    const val SETTINGS_ID: String = "pack.page.settings"

    /** The pack the page is about, by its id. */
    val Pack: PageValue<String> = PageValue(PACK_ID, String.serializer())

    /**
     * The section the page has its settings open on, by name, or none where they are shut. The page notes it on its own
     * entry before it leads away from the settings, so back lands in them and not on the bare page.
     */
    val Settings: PageValue<String> = PageValue(SETTINGS_ID, String.serializer())

    /** The page of the pack [id]. */
    fun show(id: String): Show = Show(Screen, mapOf(Pack.of(id)))
}
