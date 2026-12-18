package dev.hivens.ui.screens

import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.home.page.api.HomePage
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.ui.navigation.LauncherScreens
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The launcher's own screens, contributed to the pages module the way a module brings one: each drawn by the widget
 * `screen.<id>`, which the launcher compiles in. Brought in whatever the document names, as what the built-in widgets
 * require is, since the rail and the home page lead to them.
 *
 * The pages that are modules of their own and contribute their screens themselves are [ownPages]. A pack's page is a
 * module of its own that answers its API, and this module contributes its screen and draws it with the page its module
 * brings, handing it the window's selection, so it requires that module.
 */
object LauncherScreensModule : CompiledModule {
    /** What a document or a module names it by. */
    const val ID: String = "nexira.launcher.screens"

    override val id: String = ID
    override val name: String = "launcher.screens.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LauncherScreensModule::class.java, ID)
    override val version: ApiVersion = ApiVersion(1, 0)

    // Its screen draws a pack with the kit the pages of packs share, and the page whose module brings its values.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        PackPageApi.ID to PackPageApi.VERSION,
    )

    // A pack's page aims the browse at its pack through the catalogue, where one is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    /** The launcher's screens whose page is a module of its own, which answers its API and contributes the screen. */
    val ownPages: Set<ScreenId> = setOf(HomePage.Screen, ThemePickerPage.Screen, LibraryPage.Screen, PackVersionsPage.Screen, AboutPage.Screen, AboutPage.Licenses, BackgroundPage.Screen, WardrobePage.Screen, ProfilePage.Screen, SettingsPage.Screen, BrowsePage.Screen, CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen)

    override val contributions: List<ModuleContribution> =
        (LauncherScreens.all - ownPages).map { screen -> ScreenContribution(screen.value, screenLabel(screen.value), screenKind(screen.value)) }

    /** The key into this module's words that names the screen [id]. */
    internal fun screenLabel(id: String): String = "screen.$id"
}
