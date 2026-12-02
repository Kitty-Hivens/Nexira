package hivens.ui.navigation

import hivens.about.page.api.AboutPage
import hivens.background.page.api.BackgroundPage
import hivens.browse.page.api.BrowsePage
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
 * The launcher's own screens, which [hivens.ui.screens.LauncherScreensModule] brings, and how the rail opens one. Each
 * screen and how to open it is its page's API, which whoever opens a page reads instead of this.
 */
object LauncherScreens {
    val all: Set<ScreenId> = setOf(
        HomePage.Screen, LibraryPage.Screen, BrowsePage.Screen, ProfilePage.Screen, WardrobePage.Screen, SettingsPage.Screen,
        ThemePickerPage.Screen, AboutPage.Screen, BackgroundPage.Screen, PackPage.Screen, PackVersionsPage.Screen,
        CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen,
    )

    /**
     * [screen] the way an entry of a rail opens it: over [start], the screen the composition starts on, so back from
     * it comes there and sections do not pile up. On top of what is shown where nothing says which screen that is.
     */
    fun section(screen: ScreenId, start: ScreenId?): Show = Show(screen, over = start)
}
