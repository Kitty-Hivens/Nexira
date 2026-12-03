package dev.hivens.catalogue.pack.page

import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.history.api.HistoryApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.packs.api.PacksApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.pageValue
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.WidgetKind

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
