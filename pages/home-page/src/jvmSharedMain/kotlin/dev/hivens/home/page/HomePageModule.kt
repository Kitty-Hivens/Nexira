package dev.hivens.home.page

import dev.hivens.system.api.SystemApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.home.page.api.HomePage
import dev.hivens.home.page.api.HomePageApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.update.api.UpdateApi
import dev.hivens.news.api.NewsApi
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The home page, where the launcher opens, as the application carries it: compiled in. It contributes the home's screen to the pages, drawn by its widget `screen.home` with the widgets
 * the home is made of in its slot, brings those widgets, `home.new.*`, and answers the home page's API.
 */
object HomePageModule : CompiledModule {
    const val ID: String = HomePageApi.ID

    override val id: String = ID
    override val name: String = "home.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(HomePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(HomePageApi.ID to HomePageApi.VERSION)

    // The pages show it, and the kit draws its packs and their launch control.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        AppInformationApi.ID to AppInformationApi.VERSION,
    )

    // Each read where it is brought in: the packs it lists and launches with their builds waiting, the session a launch
    // runs as and the greeting names, the launcher's own update, the news, the worlds of the pack on stage, the pages it opens, the words by the language module
    // and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        UpdateApi.ID to UpdateApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        NewsApi.ID to NewsApi.VERSION,
        WorldsApi.ID to WorldsApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(HomePage.Screen.value, "screen.${HomePage.Screen.value}", WidgetKind("screen.${HomePage.Screen.value}")),
        widgetsOf(homePageWidgets),
        HomeKeysContribution,
    )
}
