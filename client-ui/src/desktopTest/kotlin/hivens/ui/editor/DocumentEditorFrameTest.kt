package hivens.ui.editor

import hivens.ui.i18n.NexiraStrings
import hivens.ui.layout.DocumentStore
import hivens.widget.model.Composition
import hivens.widget.model.CompositionName
import hivens.widget.model.ConfigId
import hivens.widget.model.Document
import hivens.widget.model.Frame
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Whose frame a window wears is its composition's frame in the document, and the editor changes it like any edit: one
 * step, taken back by undo, and only once the person has made the document their own.
 */
class DocumentEditorFrameTest {

    private val dir = Files.createTempDirectory("document-editor-frame")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        dir.toFile().deleteRecursively()
    }

    private val launcher = CompositionName("launcher")
    private val standard = Document(
        start = launcher,
        compositions = mapOf(launcher to Composition(start = ConfigId("main"), frame = Frame(width = 1100, chrome = Frame.NONE))),
    )

    private fun editor(own: Boolean = true): Pair<DocumentEditor, DocumentStore> {
        val store = DocumentStore(dir.resolve("interface.json"), { standard })
        if (own) store.takeOwn()
        return DocumentEditor(store, scope).also { it.reportEditing(true) } to store
    }

    private fun DocumentEditor.settle() = runBlocking { awaitWrites() }

    private fun DocumentStore.frame() = assertNotNull(document.value.compositions[launcher]).frame

    @Test
    fun `the frame edit changes the composition's frame and nothing else of it, and undo puts it back`() {
        val (editor, store) = editor()
        editor.frame(launcher) { it.copy(chrome = Frame.SYSTEM) }
        editor.settle()
        assertEquals(Frame(width = 1100, chrome = Frame.SYSTEM), store.frame())
        assertTrue(editor.canUndo)

        editor.undo()
        editor.settle()
        assertEquals(Frame.NONE, store.frame().chrome)
        editor.redo()
        editor.settle()
        assertEquals(Frame.SYSTEM, store.frame().chrome)
    }

    @Test
    fun `two choices in a row are two steps`() {
        val (editor, store) = editor()
        editor.frame(launcher) { it.copy(chrome = Frame.SYSTEM) }
        editor.frame(launcher) { it.copy(chrome = Frame.NONE) }
        editor.settle()
        editor.undo()
        editor.settle()
        assertEquals(Frame.SYSTEM, store.frame().chrome, "one undo takes back the last choice only")
    }

    @Test
    fun `a frame edit that changes nothing, or of a composition the document lacks, is no step`() {
        val (editor, store) = editor()
        editor.frame(launcher) { it.copy(chrome = Frame.NONE) }
        editor.frame(CompositionName("nowhere")) { it.copy(chrome = Frame.SYSTEM) }
        editor.settle()
        assertFalse(editor.canUndo)
        assertEquals(standard, store.document.value)
    }

    @Test
    fun `the first frame edit of the standard document waits for the person's word`() {
        val (editor, store) = editor(own = false)
        editor.frame(launcher) { it.copy(chrome = Frame.SYSTEM) }
        editor.settle()
        assertNotNull(editor.consent.value)
        assertEquals(Frame.NONE, store.frame().chrome, "nothing changed before the word")
        editor.answerConsent(yes = true)
        editor.settle()
        assertEquals(Frame.SYSTEM, store.frame().chrome)
    }

    @Test
    fun `the window menu says the choice waits for the next window, or why there is none, in every language`() {
        assertEquals("editorOwnTitleBarNextLaunch", ownTitleBarNote(wmLeavesFrame = true))
        assertEquals("editorOwnTitleBarTiling", ownTitleBarNote(wmLeavesFrame = false))
        for (tag in listOf("en", "ru", "de", "ja")) {
            val words = NexiraStrings.shipped(tag)
            for (key in listOf("editorWindow", "editorOwnTitleBar", "editorOwnTitleBarNextLaunch", "editorOwnTitleBarTiling")) {
                assertNotEquals(key, words.text(key), "$key in $tag")
            }
        }
    }
}
