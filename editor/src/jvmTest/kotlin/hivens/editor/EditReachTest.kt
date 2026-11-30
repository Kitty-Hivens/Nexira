package hivens.editor

import hivens.i18n.api.LanguageInfo
import hivens.i18n.api.Strings
import hivens.i18n.api.Translator
import hivens.pages.api.ScreenId
import hivens.pages.api.ScreenView
import hivens.widget.model.CompositionName
import hivens.widget.model.NodePath
import hivens.widget.model.NodeRoot
import hivens.widget.model.SlotId
import hivens.widget.model.StandardDocument
import hivens.widget.model.WidgetKind
import hivens.widget.model.contentAt
import hivens.widget.model.holdOwn
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Whom an edit reaches, read off the standard document: what is in the pages host's slot for a screen is that screen's
 * own, the frame around the host is every screen's, held as the config's own or not, and a frame widget is one record
 * for all of them.
 */
class EditReachTest {

    /** The standard document's composition and screens, by the ids it names them by. */
    private object LauncherConfigs {
        val Composition = CompositionName("launcher")
    }

    private object LauncherScreens {
        val Home = ScreenId("home")
        val Project = ScreenId("project")
    }

    private val standard = StandardDocument.load()
    private val launcher = standard.compositions.getValue(LauncherConfigs.Composition)

    private val root = NodePath(LauncherConfigs.Composition, NodeRoot.Layout(launcher.start, launcher.configs.getValue(launcher.start).layouts.first().id))
    private val row = root.child("effects-screen-default", SlotId("content")).child("container-fill-shell", SlotId("content")).child("appshell-region-body-default", SlotId("content"))
    private val centre = row.child("appshell-region-center-default", SlotId("body"))
    private fun screen(id: ScreenId) = centre.child("pages-host-default", SlotId(id.value))
    private fun page(id: ScreenId) = screen(id).child("screen.${id.value}", SlotId("main"))
    private val rail = row.child("appshell-region-right-default", SlotId("main"))

    @Test
    fun `a widget on a screen changes that screen only`() {
        val hero = assertNotNull(standard.contentAt(page(LauncherScreens.Home))?.widgets?.first(), "the home page holds widgets in the standard document")
        assertEquals(EditReach.ThisScreen, standard.reachOf(page(LauncherScreens.Home), hero))
        assertEquals(EditReach.ThisScreen, standard.reachOf(screen(LauncherScreens.Home), standard.contentAt(screen(LauncherScreens.Home))?.widgets?.first()))
        assertTrue(standard.onPage(page(LauncherScreens.Home)))
    }

    @Test
    fun `the frame around the host changes every screen, held as the config's own or not`() {
        val news = standard.contentAt(rail)?.widgets?.first()
        assertEquals(EditReach.EveryScreen, standard.reachOf(rail, news))
        val own = standard.holdOwn(rail) { "$it-own" }
        assertEquals(EditReach.EveryScreen, own.reachOf(rail, own.contentAt(rail)?.widgets?.first()))
        assertEquals(EditReach.EveryScreen, standard.reachOf(centre, standard.contentAt(centre)?.widgets?.first()), "the host itself is the frame's")
        assertFalse(standard.onPage(rail))
        assertFalse(standard.onPage(centre))
    }

    @Test
    fun `a frame widget is one record, wherever it stands`() {
        val right = standard.contentAt(row)?.widgets?.first { it.kind == WidgetKind("appshell.region.right") }
        assertEquals(EditReach.EveryScreen, standard.reachOf(row, right))
    }

    /** Words for one module: its titles by key, and every other namespace knows none. */
    private class Words(private val owner: String, private val titles: Map<String, String>) : Translator {
        override val language = LanguageInfo("en", "English", "one-other")
        override fun inLanguage(tag: String): Translator = this
        override fun strings(namespace: String): Strings = object : Strings {
            override val namespace = namespace
            override val language = "en"
            override val locale: Locale = Locale.ENGLISH
            private val own = if (namespace == owner) titles else emptyMap()
            override fun text(key: String, vararg args: Any?): String = own[key] ?: key
            override fun has(key: String): Boolean = key in own
        }
    }

    @Test
    fun `a screen is called what the module that brought it calls it, and an id no screen has is shown as itself`() {
        val screens = listOf(ScreenView(LauncherScreens.Home, "screen.home", "test.screens"), ScreenView(LauncherScreens.Project, "screen.project", "test.screens"))
        val words = Words("test.screens", mapOf("screen.home" to "Home", "screen.project" to "Project"))
        assertEquals("Home", placeLabel(LauncherScreens.Home.value, screens, words))
        assertEquals("Project", placeLabel(LauncherScreens.Project.value, screens, words))
        assertEquals("unknown", placeLabel("unknown", screens, words))
    }
}
