package hivens.catalogue.pack.page

import hivens.catalogue.api.CatalogueApi
import hivens.catalogue.kit.CatalogueKitModule
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.catalogue.pack.page.api.CataloguePackPageApi
import hivens.content.kit.ContentKitModule
import hivens.history.api.HistoryApi
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.media.api.MediaApi
import hivens.pack.page.api.PackPageApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.packs.api.PacksApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.pages.api.pageValue
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * A catalogue pack's page as the application carries it: compiled in, and brought in by a document that names [ID].
 * It answers the page's API: it declares the value the page is opened with and what the page hands its own widgets,
 * contributes the screen, and brings the screen's widget and the header, tabs and pane its widgets draw. A video the page
 * opens plays over the window through the media module, where one is brought in.
 */
object CataloguePackPageModule : CompiledModule {
    const val ID: String = CataloguePackPageApi.ID

    override val id: String = ID
    override val name: String = "catalogue.pack.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CataloguePackPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(CataloguePackPageApi.ID to CataloguePackPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(CataloguePackPageApi.ID to setOf(CataloguePackPageApi::class.java.name.substringBeforeLast('.')))

    // The pages hold its value, and the kits draw it.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
        CatalogueKitModule.ID to CatalogueKitModule.version,
    )

    // Each read where it is brought in: the catalogue's page of the pack, the packs module's install of it, the installed
    // pack's page it goes on to, the way back, the window's video, the words by the language module and the look the
    // kits read.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(CataloguePackPage.Screen.value, "screen.${CataloguePackPage.Screen.value}", WidgetKind("screen.${CataloguePackPage.Screen.value}")),
        CataloguePackPageKeys,
    )
    override val widgets: WidgetRegistry get() = cataloguePackPageWidgets
}

/** The page's keys: the pack it is opened on, read on the page, and the page it hands its own widgets, on that page and nowhere else. */
private object CataloguePackPageKeys : KeyContribution {
    override val id: String = "catalogue.pack.page.keys"
    override val label: String = "Catalogue pack page"

    override fun declare(keys: ModuleKeys) {
        keys.owned(CataloguePackPageSource, ::sampleCataloguePackPage)
        keys.pageValue(CataloguePackPage.Pack)
    }
}
