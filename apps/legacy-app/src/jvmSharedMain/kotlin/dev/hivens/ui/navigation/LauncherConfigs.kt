package dev.hivens.ui.navigation

import dev.hivens.about.page.api.AboutPage
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.home.page.api.HomePage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.pages.api.ScreenView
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
 * The screens the launcher's rail and trail know, each brought by a page's own module, and how the rail opens one. How to
 * open a page is its API's to say, which whoever opens one reads instead of this.
 */
object LauncherScreens {
    val all: Set<ScreenId> = setOf(
        HomePage.Screen, BrowsePage.Screen, ProfilePage.Screen, WardrobePage.Screen, SettingsPage.Screen,
        ThemePickerPage.Screen, AboutPage.Screen, BackgroundPage.Screen, PackPage.Screen, PackVersionsPage.Screen,
        CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen,
    )

    /**
     * [screen] the way an entry of a rail opens it: over [start], the screen the composition starts on, so back from
     * it comes there and sections do not pile up. On top of what is shown where nothing says which screen that is, and
     * where [screens] have it shown over the page, so closing it comes back to that page.
     */
    fun section(screen: ScreenId, start: ScreenId?, screens: List<ScreenView>): Show =
        Show(screen, over = start.takeUnless { screens.any { it.id == screen && it.presentation == ScreenPresentation.Overlay } })
}
