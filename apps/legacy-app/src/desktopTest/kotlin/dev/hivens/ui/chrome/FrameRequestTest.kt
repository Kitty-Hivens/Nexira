package dev.hivens.ui.chrome

import dev.hivens.widget.model.Frame
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowChrome
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a window is opened with for the frame its composition asks for. */
class FrameRequestTest {

    @Test
    fun `each action a config forbids is asked not to be allowed`() {
        assertEquals(WindowAllows(), Frame().allows)
        assertEquals(WindowAllows(resizable = false), Frame(resizable = false).allows)
        assertEquals(WindowAllows(maximizable = false), Frame(maximizable = false).allows)
        assertEquals(WindowAllows(minimizable = false), Frame(minimizable = false).allows)
    }

    @Test
    fun `the widgets draw the frame only where the config asks for none of the system's`() {
        assertEquals(WindowChrome.Own, Frame(chrome = Frame.NONE).drawnBy)
        assertEquals(WindowChrome.Own, Frame(chrome = " None ").drawnBy, "read trimmed and in any case")
        assertEquals(WindowChrome.System, Frame(chrome = Frame.SYSTEM).drawnBy)
        assertEquals(WindowChrome.System, Frame(chrome = "a newer kind").drawnBy, "a value this build does not know is the system's")
        assertEquals(WindowChrome.System, Frame().drawnBy, "a config that says nothing asks for the system's")
    }
}
