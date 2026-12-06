package dev.hivens.browse.page

import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.pageValue
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The catalogue's browse as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * contributes the browse's screen to the pages, drawn by its widget `screen.browse` with the search box and the
 * results in its slots, brings the right rail's choice of what is searched and its filters, and answers the browse's
 * page API: it declares the value the page is opened with.
 */
object BrowsePageModule : CompiledModule {
    const val ID: String = BrowsePageApi.ID

    override val id: String = ID
    override val name: String = "browse.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(BrowsePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(BrowsePageApi.ID to BrowsePageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(BrowsePageApi.ID to setOf(BrowsePageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, and the kits draw what it lists.
    override val requires: Map<String, ApiVersion> = mapOf(
        UiLayersApi.ID to UiLayersApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
        CatalogueKitModule.ID to CatalogueKitModule.version,
    )

    // Each read where it is brought in: the catalogue it searches, the pages a result and the pack installed into
    // open, the words by the language module and the look the kits read.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        CataloguePackPageApi.ID to CataloguePackPageApi.VERSION,
        ProjectPageApi.ID to ProjectPageApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(BrowsePage.Screen.value, "screen.${BrowsePage.Screen.value}", WidgetKind("screen.${BrowsePage.Screen.value}")),
        BrowsePageKeys,
        widgetsOf(browsePageWidgets),
    )
}

/** The browse's own key: the pack it was opened from, a value of the page, read on the page. */
private object BrowsePageKeys : KeyContribution {
    override val id: String = "browse.page.keys"
    override val label: String = "Browse page"

    override fun declare(keys: ModuleKeys) {
        keys.pageValue(BrowsePage.Into)
    }
}
