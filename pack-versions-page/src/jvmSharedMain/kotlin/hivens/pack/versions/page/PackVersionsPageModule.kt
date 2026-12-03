package hivens.pack.versions.page

import hivens.core.api.HostApis
import hivens.history.api.HistoryApi
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.surface.api.SurfaceApi
import hivens.pack.page.api.PackPageApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.pack.versions.page.api.PackVersionsPage
import hivens.pack.versions.page.api.PackVersionsPageApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * The builds of an installed pack as the application carries them: compiled in, and brought in by a document that names
 * [ID]. It contributes the builds' screen to the pages, drawn by its widget `screen.pack.versions`, and answers the
 * builds' page API.
 */
object PackVersionsPageModule : CompiledModule {
    const val ID: String = PackVersionsPageApi.ID

    override val id: String = ID
    override val name: String = "pack.versions.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackVersionsPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(PackVersionsPageApi.ID to PackVersionsPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(PackVersionsPageApi.ID to setOf(PackVersionsPageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, the engine keeps the builds, and the kit draws them.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        HostApis.ENGINE to ApiVersion(1, 0),
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the pack page's value it is opened with, the way back, the words by the
    // language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PackPageApi.ID to PackPageApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(PackVersionsPage.Screen.value, "screen.${PackVersionsPage.Screen.value}", WidgetKind("screen.${PackVersionsPage.Screen.value}")),
        PackVersionsKeys,
    )
    override val widgets: WidgetRegistry get() = packVersionsPageWidgets
}
