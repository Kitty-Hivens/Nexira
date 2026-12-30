package dev.hivens.pack.versions.page

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The builds of an installed pack as the application carries them: compiled in. It contributes the builds' screen to the pages, drawn by its widget `screen.pack.versions`, and answers the
 * builds' page API.
 */
object PackVersionsPageModule : CompiledModule {
    const val ID: String = PackVersionsPageApi.ID

    override val id: String = ID
    override val name: String = "pack.versions.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackVersionsPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(PackVersionsPageApi.ID to PackVersionsPageApi.VERSION)

    // The pages show it, the engine keeps the builds, and the kit draws them.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the pack page's value it is opened with, the way back, the words by the
    // language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        // The record it reads the installed build off, which the packs API publishes.
        PacksApi.ID to PacksApi.VERSION,
        // The release channel a build is labelled with, which is the catalogue's word.
        CatalogueApi.ID to CatalogueApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        // Over the pack's page: a build is chosen and the pack is where it was.
        ScreenContribution(
            PackVersionsPage.Screen.value,
            "screen.${PackVersionsPage.Screen.value}",
            WidgetKind("screen.${PackVersionsPage.Screen.value}"),
            presentation = ScreenPresentation.Overlay,
        ),
        PackVersionsKeys,
        widgetsOf(packVersionsPageWidgets),
    )
}
