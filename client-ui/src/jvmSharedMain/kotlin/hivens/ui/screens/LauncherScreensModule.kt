package hivens.ui.screens

import hivens.about.page.api.AboutPage
import hivens.background.page.api.BackgroundPageApi
import hivens.browse.page.api.BrowsePage
import hivens.browse.page.api.BrowsePageApi
import hivens.catalogue.api.CatalogueApi
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.catalogue.pack.page.api.CataloguePackPageApi
import hivens.home.page.api.HomePageApi
import hivens.library.page.api.LibraryPageApi
import hivens.pack.page.api.PackPage
import hivens.pack.page.api.PackPageApi
import hivens.pack.versions.page.api.PackVersionsPageApi
import hivens.packs.api.PackKeys
import hivens.packs.api.PackView
import hivens.packs.api.PacksApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.pages.api.ScreenId
import hivens.pages.api.pageValue
import hivens.profile.page.api.ProfilePageApi
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.projectbuild.page.api.ProjectBuildPageApi
import hivens.project.page.api.ProjectPage
import hivens.project.page.api.ProjectPageApi
import hivens.settings.page.api.SettingsPageApi
import hivens.ui.navigation.LauncherScreens
import hivens.ui.widgets.profile.ProfileSelectionSource
import hivens.ui.widgets.profile.ProfileSelection
import hivens.ui.feature.catalogue.project.sampleProjectPage
import hivens.ui.feature.catalogue.project.ProjectPageSource
import hivens.ui.feature.catalogue.browse.sampleCataloguePackPage
import hivens.ui.feature.catalogue.browse.CataloguePackPageSource
import hivens.wardrobe.page.api.WardrobePageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.flowSource
import hivens.widget.model.ApiVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonElement

/**
 * The launcher's own screens, contributed to the pages module the way a module brings one: each drawn by the widget
 * `screen.<id>`, which the launcher compiles in. Brought in whatever the document names, as what the built-in widgets
 * require is, since the rail and the home page lead to them.
 *
 * Until each page is a module of its own, this is the module that brings them, so it answers the API of each page that
 * is not one yet: it declares the values the pages are opened with, and which packs a pack's page may still be about.
 * The theme picker's page is a module of its own and answers its API, and this module still contributes its screen. The
 * pages that are modules of their own and contribute their screens themselves are [ownPages].
 */
object LauncherScreensModule : CompiledModule {
    /** What a document or a module names it by. */
    const val ID: String = "nexira.launcher.screens"

    /** The page APIs this module answers while the pages live here, by id. */
    private val pageApis: Map<String, ApiVersion> = mapOf(
        HomePageApi.ID to HomePageApi.VERSION,
        LibraryPageApi.ID to LibraryPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        ProfilePageApi.ID to ProfilePageApi.VERSION,
        WardrobePageApi.ID to WardrobePageApi.VERSION,
        SettingsPageApi.ID to SettingsPageApi.VERSION,
        BackgroundPageApi.ID to BackgroundPageApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        CataloguePackPageApi.ID to CataloguePackPageApi.VERSION,
        ProjectPageApi.ID to ProjectPageApi.VERSION,
        ProjectBuildPageApi.ID to ProjectBuildPageApi.VERSION,
    )

    override val id: String = ID
    override val name: String = "launcher.screens.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LauncherScreensModule::class.java, ID)
    override val version: ApiVersion = ApiVersion(1, 0)
    override val provides: Map<String, ApiVersion> = pageApis

    // Each API object lives in its artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(
        HomePageApi.ID to packageOf(HomePageApi::class.java),
        LibraryPageApi.ID to packageOf(LibraryPageApi::class.java),
        BrowsePageApi.ID to packageOf(BrowsePageApi::class.java),
        ProfilePageApi.ID to packageOf(ProfilePageApi::class.java),
        WardrobePageApi.ID to packageOf(WardrobePageApi::class.java),
        SettingsPageApi.ID to packageOf(SettingsPageApi::class.java),
        BackgroundPageApi.ID to packageOf(BackgroundPageApi::class.java),
        PackPageApi.ID to packageOf(PackPageApi::class.java),
        PackVersionsPageApi.ID to packageOf(PackVersionsPageApi::class.java),
        CataloguePackPageApi.ID to packageOf(CataloguePackPageApi::class.java),
        ProjectPageApi.ID to packageOf(ProjectPageApi::class.java),
        ProjectBuildPageApi.ID to packageOf(ProjectBuildPageApi::class.java),
    )

    override val requires: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)

    // Which packs a pack's page may still be about is the packs module's library, where one is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION, CatalogueApi.ID to CatalogueApi.VERSION)

    /** The launcher's screens whose page is a module of its own, which answers its API and contributes the screen. */
    val ownPages: Set<ScreenId> = setOf(AboutPage.Screen)

    override val contributions: List<ModuleContribution> =
        (LauncherScreens.all - ownPages).map { screen -> ScreenContribution(screen.value, screenLabel(screen.value), screenKind(screen.value)) } +
            PageKeysContribution

    /** The key into this module's words that names the screen [id]. */
    internal fun screenLabel(id: String): String = "screen.$id"

    private fun packageOf(api: Class<*>): Set<String> = setOf(api.name.substringBeforeLast('.'))
}

/**
 * The pages' own keys: the values they are opened with, read on the page, the packs a pack's page may still be about,
 * and what a page provides for its own widgets, on that page and nowhere else.
 */
private object PageKeysContribution : KeyContribution {
    override val id: String = "launcher.screens.keys"
    override val label: String = "Page keys"

    override fun declare(keys: ModuleKeys) {
        keys.owned(ProjectPageSource, ::sampleProjectPage)
        keys.owned(CataloguePackPageSource, ::sampleCataloguePackPage)
        // The profile page's open section, fresh on each visit of the page.
        keys.source(ProfileSelectionSource, sample = ::ProfileSelection) { flowSource(MutableStateFlow(ProfileSelection())) }

        keys.pageValue(PackPage.Pack)
        keys.pageValue(PackPage.Settings)
        keys.pageValue(BrowsePage.Into)
        keys.pageValue(CataloguePackPage.Pack)
        keys.pageValue(ProjectPage.Project)
        keys.pageValue(ProjectBuildPage.Build)
        // A pack's page is about a pack the library has: one deleted leaves the history with its page. Without a packs
        // module there is no pack to be about.
        keys.source(PackPage.Pack.present, sample = { emptySet() }) { app ->
            val library = app.find(PackKeys.Library)?.state ?: return@source flowSource(MutableStateFlow(emptySet()))
            fun ids(packs: List<PackView>): Set<JsonElement> = packs.mapTo(HashSet()) { PackPage.Pack.json(it.id) }
            flowSource(library.map(::ids).stateIn(app.coroutineScope, SharingStarted.Eagerly, ids(library.value)))
        }
    }
}
