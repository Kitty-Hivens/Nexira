package dev.hivens.library.page

import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.library.page.api.LibraryPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The library of the player's packs as the application carries it: compiled in, and brought in by a document that
 * names [ID]. It contributes the library's screen to the pages, drawn by its widget `screen.library` with the header
 * and the list of packs in its slots, and answers the library's page API.
 */
object LibraryPageModule : CompiledModule {
    const val ID: String = LibraryPageApi.ID

    override val id: String = ID
    override val name: String = "library.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LibraryPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(LibraryPageApi.ID to LibraryPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(LibraryPageApi.ID to setOf(LibraryPageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, the engine makes and imports packs, and the kit draws them.
    override val requires: Map<String, ApiVersion> = mapOf(
        UiLayersApi.ID to UiLayersApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the packs it lists and acts on, the pages it opens, the words by the language
    // module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        // The loaders a pack can be made with, which the modules brought and the launch answers for.
        LaunchApi.ID to LaunchApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(LibraryPage.Screen.value, "screen.${LibraryPage.Screen.value}", WidgetKind("screen.${LibraryPage.Screen.value}")),
        LibraryKeys,
        widgetsOf(libraryPageWidgets),
    )
}
