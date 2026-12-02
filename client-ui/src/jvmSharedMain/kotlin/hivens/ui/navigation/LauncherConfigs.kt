package hivens.ui.navigation

import hivens.about.page.api.AboutPage
import hivens.background.page.api.BackgroundPage
import hivens.browse.page.api.BrowsePage
import hivens.catalogue.api.ProjectTarget
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.home.page.api.HomePage
import hivens.library.page.api.LibraryPage
import hivens.pack.page.api.PackPage
import hivens.pack.versions.page.api.PackVersionsPage
import hivens.pages.api.ScreenId
import hivens.pages.api.Show
import hivens.profile.page.api.ProfilePage
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.project.page.api.ProjectPage
import hivens.settings.page.api.SettingsPage
import hivens.theme.picker.page.api.ThemePickerPage
import hivens.wardrobe.page.api.WardrobePage
import hivens.widget.model.CompositionName
import hivens.widget.model.ConfigId

/** The launcher's own compositions, and the console's one config. */
object LauncherConfigs {
    /** The composition the launcher's window draws. */
    val Composition = CompositionName("launcher")

    /** Its one config, the frame around the pages host. */
    val Main = ConfigId("main")

    /** The console's composition, in a window of its own, and its one config. */
    val ConsoleComposition = CompositionName("console")
    val Console = ConfigId("console")
}

/**
 * The launcher's own screens, which [hivens.ui.screens.LauncherScreensModule] brings, and how each is opened. Each is
 * the screen of its page's API, which whoever opens a page reads instead of this.
 */
object LauncherScreens {
    val Home = HomePage.Screen
    val Library = LibraryPage.Screen
    val Browse = BrowsePage.Screen
    val Profile = ProfilePage.Screen
    val Wardrobe = WardrobePage.Screen
    val Settings = SettingsPage.Screen
    val Themes = ThemePickerPage.Screen
    val About = AboutPage.Screen
    val Background = BackgroundPage.Screen
    val Pack = PackPage.Screen
    val PackVersions = PackVersionsPage.Screen
    val CataloguePack = CataloguePackPage.Screen

    /**
     * A project's page. A screen of its own and not a panel, because what it says of the project stands in the right
     * rail, which every screen has, so in place it would have nowhere to stand.
     */
    val Project = ProjectPage.Screen
    val Build = ProjectBuildPage.Screen

    val all: Set<ScreenId> = setOf(
        Home, Library, Browse, Profile, Wardrobe, Settings, Themes, About, Background,
        Pack, PackVersions, CataloguePack, Project, Build,
    )

    /**
     * [screen] the way an entry of a rail opens it: over [start], the screen the composition starts on, so back from
     * it comes there and sections do not pile up. On top of what is shown where nothing says which screen that is.
     */
    fun section(screen: ScreenId, start: ScreenId?): Show = Show(screen, over = start)

    fun pack(id: String): Show = PackPage.show(id)

    fun packVersions(id: String): Show = PackVersionsPage.show(id)

    /** The catalogue opened from inside a pack, which every install goes into. */
    fun browseInto(packId: String): Show = BrowsePage.into(packId)

    fun cataloguePack(origin: String, packId: String): Show = CataloguePackPage.show(origin, packId)

    fun project(target: ProjectTarget): Show = ProjectPage.show(target)

    /** A build of the project [target], which the rail goes on describing and an install from here goes by. */
    fun build(target: ProjectTarget, versionId: String, versionNumber: String): Show = ProjectBuildPage.show(target, versionId, versionNumber)
}
