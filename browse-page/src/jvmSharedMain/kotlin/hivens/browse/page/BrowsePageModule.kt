package hivens.browse.page

import hivens.browse.page.api.BrowsePage
import hivens.browse.page.api.BrowsePageApi
import hivens.catalogue.api.CatalogueApi
import hivens.catalogue.kit.CatalogueKitModule
import hivens.catalogue.pack.page.api.CataloguePackPageApi
import hivens.content.kit.ContentKitModule
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pack.page.api.PackPageApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.pages.api.pageValue
import hivens.project.page.api.ProjectPageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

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
    )
    override val widgets: WidgetRegistry get() = browsePageWidgets
}

/** The browse's own key: the pack it was opened from, a value of the page, read on the page. */
private object BrowsePageKeys : KeyContribution {
    override val id: String = "browse.page.keys"
    override val label: String = "Browse page"

    override fun declare(keys: ModuleKeys) {
        keys.pageValue(BrowsePage.Into)
    }
}
