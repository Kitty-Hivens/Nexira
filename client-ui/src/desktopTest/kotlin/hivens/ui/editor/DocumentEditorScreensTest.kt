package hivens.ui.editor

import hivens.pages.api.MadeScreen
import hivens.pages.api.PagesHost
import hivens.pages.api.ScreenId
import hivens.pages.api.pagesHost
import hivens.pages.api.pagesHostProps
import hivens.ui.layout.DocumentStore
import hivens.widget.model.Composition
import hivens.widget.model.CompositionName
import hivens.widget.model.Config
import hivens.widget.model.ConfigId
import hivens.widget.model.ConfigLayout
import hivens.widget.model.Document
import hivens.widget.model.LayoutId
import hivens.widget.model.NodePath
import hivens.widget.model.NodeRoot
import hivens.widget.model.SlotContent
import hivens.widget.model.SlotId
import hivens.widget.model.WidgetInstance
import hivens.widget.model.WidgetKind
import hivens.widget.model.contentAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What a person changes of a screen lives in the pages host's record: its name and icon, and what the host holds for
 * it. A reset puts a screen back as the standard document has it, and resetting everything puts the whole interface
 * back.
 */
class DocumentEditorScreensTest {

    private val dir = Files.createTempDirectory("document-editor-screens")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        dir.toFile().deleteRecursively()
    }

    private val launcher = CompositionName("launcher")
    private val mainConfig = ConfigId("main")
    private val main = LayoutId("main")
    private val centreKind = WidgetKind("test.centre")
    private val body = SlotId("body")
    private val home = ScreenId("home")

    private val standard = Document(
        start = launcher,
        compositions = mapOf(
            launcher to Composition(
                start = mainConfig,
                configs = mapOf(
                    mainConfig to Config(
                        layouts = listOf(
                            ConfigLayout(
                                main,
                                SlotContent(
                                    listOf(
                                        WidgetInstance(
                                            centreKind,
                                            "centre",
                                            children = mapOf(
                                                body to SlotContent(
                                                    listOf(
                                                        WidgetInstance(
                                                            PagesHost.KIND,
                                                            "host",
                                                            children = mapOf(SlotId(home.value) to SlotContent(listOf(WidgetInstance(WidgetKind("screen.home"), "screen.home")))),
                                                        ),
                                                    ),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun editor(): Pair<DocumentEditor, DocumentStore> {
        val store = DocumentStore(dir.resolve("interface.json"), { standard })
        store.takeOwn()
        val editor = DocumentEditor(store, scope)
        editor.reportEditing(true)
        return editor to store
    }

    private fun DocumentEditor.settle() = runBlocking { awaitWrites() }

    private fun Document.host() = assertNotNull(compositions.getValue(launcher).pagesHost())
    private fun screen(id: ScreenId) = NodePath(launcher, NodeRoot.Layout(mainConfig, main)).child("centre", body).child("host", SlotId(id.value))
    private fun Document.page(id: ScreenId) = contentAt(screen(id))

    @Test
    fun `a screen is renamed in the host's record, typing a name is one step, and a blank name is none`() {
        val (editor, store) = editor()
        "Start".indices.forEach { editor.updateScreen(launcher, home, title = "Start".take(it + 1)) }
        editor.updateScreen(launcher, home, icon = "star")
        editor.settle()
        assertEquals(listOf(MadeScreen("home", "Start", "star")), store.document.value.host().pagesHostProps().named)
        editor.undo()
        editor.undo()
        editor.settle()
        assertEquals(emptyList(), store.document.value.host().pagesHostProps().named, "the whole name in one step")
        editor.redo()
        editor.updateScreen(launcher, home, title = "", icon = "")
        editor.settle()
        assertEquals(emptyList(), store.document.value.host().pagesHostProps().named)
    }

    @Test
    fun `a reset puts a screen back with its name, and resetting all puts the interface back`() {
        val (editor, store) = editor()
        editor.remove(screen(home), "screen.home")
        editor.updateScreen(launcher, home, title = "Start")
        editor.settle()

        editor.resetScreen(launcher, home, standard)
        editor.settle()
        assertEquals(listOf("screen.home"), store.document.value.page(home)?.widgets?.map { it.instanceId })
        assertEquals(emptyList(), store.document.value.host().pagesHostProps().named, "and its name")

        editor.remove(screen(home), "screen.home")
        editor.settle()
        editor.resetAll(standard)
        editor.settle()
        assertEquals(standard, store.document.value)
        assertTrue(store.own.value, "the interface stays the person's own")
    }

    @Test
    fun `back to the standard interface draws it and leaves nothing to undo`() {
        val (editor, store) = editor()
        editor.updateScreen(launcher, home, title = "Start")
        editor.settle()
        editor.backToStandard()
        editor.settle()
        assertFalse(store.own.value)
        assertEquals(standard, store.document.value)
        assertFalse(editor.canUndo)
    }
}
