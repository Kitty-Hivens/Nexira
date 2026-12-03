package hivens.home.page

import hivens.accounts.api.AccountsApi
import hivens.browse.page.api.BrowsePageApi
import hivens.home.page.api.HomePage
import hivens.home.page.api.HomePageApi
import hivens.i18n.api.I18nApi
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pack.page.api.PackPageApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.pack.versions.page.api.PackVersionsPageApi
import hivens.packs.api.PacksApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.update.api.UpdateApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * The home page, where the launcher opens, as the application carries it: compiled in, and brought in by a document
 * that names [ID]. It contributes the home's screen to the pages, drawn by its widget `screen.home` with the widgets
 * the home is made of in its slot, brings those widgets, `home.new.*`, and answers the home page's API.
 */
object HomePageModule : CompiledModule {
    const val ID: String = HomePageApi.ID

    override val id: String = ID
    override val name: String = "home.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(HomePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(HomePageApi.ID to HomePageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(HomePageApi.ID to setOf(HomePageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, and the kit draws its packs and their launch control.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the packs it lists and launches with their builds waiting, the session a launch
    // runs as and the greeting names, the launcher's own update, the pages it opens, the words by the language module
    // and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        UpdateApi.ID to UpdateApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(HomePage.Screen.value, "screen.${HomePage.Screen.value}", WidgetKind("screen.${HomePage.Screen.value}")),
    )
    override val widgets: WidgetRegistry get() = homePageWidgets
}
