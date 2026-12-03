package dev.hivens.ui.host

import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.Frame
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which compositions are open in a window of their own, as the host keeps them, of the document drawn. */
class CompositionWindowsTest {

    private val launcher = CompositionName("launcher")
    private val console = CompositionName("console")
    private var document = Document(
        start = launcher,
        compositions = mapOf(
            launcher to Composition(start = ConfigId("main")),
            console to Composition(start = ConfigId("console"), frame = Frame(chrome = Frame.NONE)),
        ),
    )
    private val windows = CompositionWindows { document }

    @Test
    fun `the composition the main window shows does not open apart, and neither does one the document lacks`() {
        assertTrue(opensApart(document, console))
        assertFalse(opensApart(document, launcher))
        assertFalse(opensApart(document, CompositionName("nowhere")))
        assertFalse(windows.show(launcher))
    }

    @Test
    fun `the document is read when a window is asked for, so one an edit added opens`() {
        val log = CompositionName("log")
        assertFalse(windows.show(log))
        document = document.copy(compositions = document.compositions + (log to Composition(start = ConfigId("log"))))
        assertTrue(windows.show(log))
    }

    @Test
    fun `a window is made with the frame its composition asks for, and the plain one where there is none`() {
        assertEquals(Frame.NONE, frameOf(document, console).chrome)
        assertEquals(Frame(), frameOf(document, CompositionName("nowhere")))
    }

    @Test
    fun `a composition the document has opens once and closes`() {
        assertTrue(windows.show(console))
        assertEquals(setOf(console), windows.open.value)
        windows.close(console)
        assertEquals(emptySet(), windows.open.value)
        windows.close(console)
        assertEquals(emptySet(), windows.open.value, "closing what is closed changes nothing")
    }

    @Test
    fun `after a crash every window is closed, and opens again when asked`() {
        windows.show(console)
        windows.closeAfterCrash()
        assertEquals(emptySet(), windows.open.value)
        assertTrue(windows.show(console))
        assertEquals(setOf(console), windows.open.value)
    }

    @Test
    fun `one the document does not have opens nothing`() {
        assertFalse(windows.show(CompositionName("nowhere")))
        assertEquals(emptySet(), windows.open.value)
    }

    @Test
    fun `one asked for again while open is brought to the front and opened once`() = runBlocking {
        val raised = ArrayList<CompositionName>()
        val listening = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) { windows.raises.toList(raised) }
        windows.show(console)
        assertEquals(emptyList(), raised, "a window opened is not raised as well")
        windows.show(console)
        assertEquals(listOf(console), raised)
        assertEquals(setOf(console), windows.open.value)
        listening.cancel()
    }
}
