package hivens.ui.navigation

import hivens.browse.page.api.BrowsePage
import hivens.catalogue.api.CataloguePackRef
import hivens.catalogue.api.ProjectKind
import hivens.catalogue.api.ProjectTarget
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.history.api.History
import hivens.pack.page.api.PackPage
import hivens.pages.api.HistoryEntry
import hivens.pages.api.ScreenContribution
import hivens.pages.api.ScreenId
import hivens.pages.api.Show
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.project.page.api.ProjectPage
import hivens.ui.chrome.staticCrumbLabel
import hivens.ui.i18n.NexiraStrings
import hivens.ui.screens.LauncherScreensModule
import hivens.ui.screens.screenKind
import hivens.ui.widgets.themepicker.launcherAndControls
import hivens.widget.api.ModuleStrings
import hivens.widget.model.StandardDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The launcher's own screens: each has a widget that draws it, a name in the trail, and is opened with what its page reads. */
class LauncherConfigsTest {

    private val strings = NexiraStrings.shipped("en")

    private fun Show.entry() = HistoryEntry(screen, values)

    @Test
    fun `every screen has its widget, and every screen widget its screen`() {
        val screens = launcherAndControls.all().keys.map { it.value }.filter { it.startsWith("screen.") }.toSet()
        assertEquals((LauncherScreens.all.map { it.value } + LauncherConfigs.Console.value).map { screenKind(it).value }.toSet(), screens)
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
        val named = LauncherScreens.all - setOf(LauncherScreens.Pack, LauncherScreens.CataloguePack, LauncherScreens.Project, LauncherScreens.Build)
        val labels = named.associateWith { assertNotNull(staticCrumbLabel(HistoryEntry(it), strings), it.value) }
        labels.forEach { (config, label) -> assertNotEquals("", label, config.value) }
        assertEquals(labels.size, labels.values.toSet().size, "two places are called the same: $labels")
        assertEquals("1.2", staticCrumbLabel(LauncherScreens.build(ProjectTarget.Catalogue("sodium"), "v1", "1.2").entry(), strings))
        assertNull(staticCrumbLabel(LauncherScreens.pack("a").entry(), strings))
        assertNull(staticCrumbLabel(HistoryEntry(ScreenId("made")), strings))
    }

    @Test
    fun `every screen the launcher brings is named in every language it ships`() {
        val contributed = LauncherScreensModule.contributions.filterIsInstance<ScreenContribution>()
        assertEquals(LauncherScreens.all.map { it.value }.toSet(), contributed.map { it.id }.toSet())
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(LauncherScreensModule.strings.tables[tag], tag)
            contributed.forEach { screen ->
                assertNotEquals("", words[screen.label].orEmpty(), "${screen.id} in $tag")
            }
        }
    }

    @Test
    fun `a screen the trail names is called the same by the launcher's screens module`() {
        val named = LauncherScreens.all - setOf(LauncherScreens.Pack, LauncherScreens.CataloguePack, LauncherScreens.Project, LauncherScreens.Build)
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = LauncherScreensModule.strings.tables.getValue(tag)
            val trail = NexiraStrings.shipped(tag)
            named.forEach { screen ->
                assertEquals(staticCrumbLabel(HistoryEntry(screen), trail), words[LauncherScreensModule.screenLabel(screen.value)], "${screen.value} in $tag")
            }
        }
    }

    @Test
    fun `the catalogue from inside a pack is a page of its own, called otherwise`() {
        val into = LauncherScreens.browseInto("a").entry()
        assertNotEquals(HistoryEntry(LauncherScreens.Browse).page, into.page)
        assertNotEquals(staticCrumbLabel(HistoryEntry(LauncherScreens.Browse), strings), staticCrumbLabel(into, strings))
        assertEquals("a", BrowsePage.Into.read(into.values))
    }

    @Test
    fun `what a page is opened with reads back`() {
        assertEquals("a", PackPage.Pack.read(LauncherScreens.pack("a").values))
        assertEquals("a", PackPage.Pack.read(LauncherScreens.packVersions("a").values))
        assertEquals(CataloguePackRef("modrinth", "p"), CataloguePackPage.Pack.read(LauncherScreens.cataloguePack("modrinth", "p").values))
        val targets = listOf(
            ProjectTarget.Catalogue("sodium"),
            ProjectTarget.Catalogue("sodium", intoInstanceId = "a"),
            ProjectTarget.Installed("a", ProjectKind.Mod, "sodium.jar"),
        )
        targets.forEach { target ->
            assertEquals<ProjectTarget?>(target, ProjectPage.Project.read(LauncherScreens.project(target).values))
            val build = LauncherScreens.build(target, "v1", "1.2").values
            assertEquals<ProjectTarget?>(target, ProjectPage.Project.read(build))
            assertEquals("v1", ProjectBuildPage.Build.read(build)?.versionId)
        }
        assertEquals(targets.size, targets.map { LauncherScreens.project(it).entry().page }.toSet().size, "each target is a page of its own")
    }

    @Test
    fun `a section stands over the screen the composition starts on`() {
        val history = History(LauncherScreens.Home).show(LauncherScreens.pack("a")).show(LauncherScreens.section(LauncherScreens.Settings, LauncherScreens.Home))
        assertEquals(listOf(LauncherScreens.Home, LauncherScreens.Settings), history.entries.map { it.screen })
        val library = History(LauncherScreens.Library).show(LauncherScreens.section(LauncherScreens.Settings, LauncherScreens.Library))
        assertEquals(listOf(LauncherScreens.Library, LauncherScreens.About), library.show(LauncherScreens.section(LauncherScreens.About, LauncherScreens.Library)).entries.map { it.screen }, "sections do not pile up")
    }

    @Test
    fun `a section where nothing says where the composition starts goes on top`() {
        val history = History(LauncherScreens.Home).show(LauncherScreens.section(LauncherScreens.Settings, start = null))
        assertEquals(listOf(LauncherScreens.Home, LauncherScreens.Settings), history.entries.map { it.screen })
    }
}
