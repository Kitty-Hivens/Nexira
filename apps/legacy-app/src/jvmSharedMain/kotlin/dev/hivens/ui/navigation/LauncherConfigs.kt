package dev.hivens.ui.navigation

import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.home.page.api.HomePage
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId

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
 * The launcher's own screens, which [dev.hivens.ui.screens.LauncherScreensModule] brings, and how the rail opens one. Each
 * screen and how to open it is its page's API, which whoever opens a page reads instead of this.
 */
object LauncherScreens {
    val all: Set<ScreenId> = setOf(
        HomePage.Screen, LibraryPage.Screen, BrowsePage.Screen, ProfilePage.Screen, WardrobePage.Screen, SettingsPage.Screen,
        ThemePickerPage.Screen, AboutPage.Screen, AboutPage.Licenses, BackgroundPage.Screen, PackPage.Screen, PackVersionsPage.Screen,
        CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen,
    )

    /**
     * [screen] the way an entry of a rail opens it: over [start], the screen the composition starts on, so back from
     * it comes there and sections do not pile up. On top of what is shown where nothing says which screen that is.
     */
    fun section(screen: ScreenId, start: ScreenId?): Show = Show(screen, over = start)
}
