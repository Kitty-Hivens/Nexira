package dev.hivens.ui.navigation

import dev.hivens.about.page.api.AboutPage
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.api.CataloguePackRef
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.history.api.History
import dev.hivens.home.page.api.HomePage
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.ui.chrome.staticCrumbLabel
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.screens.LauncherScreensModule
import dev.hivens.ui.screens.screenKind
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.widget.api.CompiledModule
import dev.hivens.ui.widgets.themepicker.launcherAndControls
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.StandardDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The launcher's own screens: each has a widget that draws it, a name in the trail, and is opened with what its page reads. */
class LauncherConfigsTest {

    private val strings = NexiraStrings.shipped("en")

    private fun Show.entry() = HistoryEntry(screen, values)

    /** Each screen the build brings, with the module that contributes it: the launcher's screens module or a page's own. */
    private val contributed: List<Pair<CompiledModule, ScreenContribution>> =
        CompiledModules.flatMap { module -> module.contributions.filterIsInstance<ScreenContribution>().map { module to it } }

    @Test
    fun `every screen has its widget, and every screen widget its screen`() {
        val screens = launcherAndControls.all().keys.map { it.value }.filter { it.startsWith("screen.") }.toSet()
        assertEquals(LauncherScreens.all.map { screenKind(it.value).value }.toSet(), screens)
    }

    @Test
    fun `the console's composition starts on the console`() {
        val console = StandardDocument.load().compositions.getValue(LauncherConfigs.ConsoleComposition)
        assertEquals(LauncherConfigs.Console, console.start)
        assertEquals(LauncherConfigs.Composition, StandardDocument.load().start)
    }

    @Test
    fun `no two screens share an id`() {
        val ids = LauncherScreens.all.map { it.value }
        assertEquals(14, ids.toSet().size)
    }

    @Test
    fun `a screen widget is not offered in the palette`() {
        LauncherScreens.all.forEach { assertEquals(false, assertNotNull(launcherAndControls[screenKind(it.value)]).removable, it.value) }
    }

    @Test
    fun `a screen nothing has to be looked up for names its crumb`() {
        val named = LauncherScreens.all - setOf(PackPage.Screen, CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen)
        val labels = named.associateWith { assertNotNull(staticCrumbLabel(HistoryEntry(it), strings), it.value) }
        labels.forEach { (config, label) -> assertNotEquals("", label, config.value) }
        assertEquals(labels.size, labels.values.toSet().size, "two places are called the same: $labels")
        assertEquals("1.2", staticCrumbLabel(ProjectBuildPage.show(ProjectTarget.Catalogue("sodium"), "v1", "1.2").entry(), strings))
        assertNull(staticCrumbLabel(PackPage.show("a").entry(), strings))
        assertNull(staticCrumbLabel(HistoryEntry(ScreenId("made")), strings))
    }

    /** Each screen the build contributes, with the module whose words name it: the launcher's screens module or a page module of its own. */
    private val contributions: Map<String, Pair<ScreenContribution, CompiledModule>> =
        CompiledModules.flatMap { module -> module.contributions.filterIsInstance<ScreenContribution>().map { it.id to (it to module) } }.toMap()

    @Test
    fun `every screen the launcher brings is named in every language it ships`() {
        assertEquals(LauncherScreens.all.map { it.value }.sorted(), contributed.map { it.second.id }.sorted(), "each screen is contributed once")
        assertEquals(LauncherScreensModule.ownPages.map { it.value }.toSet(), contributed.filter { it.first !== LauncherScreensModule }.map { it.second.id }.toSet())
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            contributed.forEach { (module, screen) ->
                val words = assertNotNull(module.strings.tables[tag], "${module.id} in $tag")
                assertNotEquals("", words[screen.label].orEmpty(), "${screen.id} in $tag")
            }
        }
    }

    @Test
    fun `a screen the trail names is called the same by the module that contributes it`() {
        val named = LauncherScreens.all - setOf(PackPage.Screen, CataloguePackPage.Screen, ProjectPage.Screen, ProjectBuildPage.Screen)
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val trail = NexiraStrings.shipped(tag)
            named.forEach { screen ->
                val (module, contribution) = contributed.single { it.second.id == screen.value }
                assertEquals(staticCrumbLabel(HistoryEntry(screen), trail), module.strings.tables.getValue(tag)[contribution.label], "${screen.value} in $tag")
            }
        }
    }

    @Test
    fun `the catalogue from inside a pack is a page of its own, called otherwise`() {
        val into = BrowsePage.into("a").entry()
        assertNotEquals(HistoryEntry(BrowsePage.Screen).page, into.page)
        assertNotEquals(staticCrumbLabel(HistoryEntry(BrowsePage.Screen), strings), staticCrumbLabel(into, strings))
        assertEquals("a", BrowsePage.Into.read(into.values))
    }

    @Test
    fun `what a page is opened with reads back`() {
        assertEquals("a", PackPage.Pack.read(PackPage.show("a").values))
        assertEquals("a", PackPage.Pack.read(PackVersionsPage.show("a").values))
        assertEquals(CataloguePackRef("modrinth", "p"), CataloguePackPage.Pack.read(CataloguePackPage.show("modrinth", "p").values))
        val targets = listOf(
            ProjectTarget.Catalogue("sodium"),
            ProjectTarget.Catalogue("sodium", intoInstanceId = "a"),
            ProjectTarget.Installed("a", ProjectKind.Mod, "sodium.jar"),
        )
        targets.forEach { target ->
            assertEquals<ProjectTarget?>(target, ProjectPage.Project.read(ProjectPage.show(target).values))
            val build = ProjectBuildPage.show(target, "v1", "1.2").values
            assertEquals<ProjectTarget?>(target, ProjectPage.Project.read(build))
            assertEquals("v1", ProjectBuildPage.Build.read(build)?.versionId)
        }
        assertEquals(targets.size, targets.map { ProjectPage.show(it).entry().page }.toSet().size, "each target is a page of its own")
    }

    @Test
    fun `a section stands over the screen the composition starts on`() {
        val history = History(HomePage.Screen).show(PackPage.show("a")).show(LauncherScreens.section(SettingsPage.Screen, HomePage.Screen))
        assertEquals(listOf(HomePage.Screen, SettingsPage.Screen), history.entries.map { it.screen })
        val library = History(LibraryPage.Screen).show(LauncherScreens.section(SettingsPage.Screen, LibraryPage.Screen))
        assertEquals(listOf(LibraryPage.Screen, AboutPage.Screen), library.show(LauncherScreens.section(AboutPage.Screen, LibraryPage.Screen)).entries.map { it.screen }, "sections do not pile up")
    }

    @Test
    fun `a section where nothing says where the composition starts goes on top`() {
        val history = History(HomePage.Screen).show(LauncherScreens.section(SettingsPage.Screen, start = null))
        assertEquals(listOf(HomePage.Screen, SettingsPage.Screen), history.entries.map { it.screen })
    }
}
