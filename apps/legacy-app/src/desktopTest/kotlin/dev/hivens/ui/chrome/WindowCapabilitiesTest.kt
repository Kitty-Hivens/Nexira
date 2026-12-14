package dev.hivens.ui.chrome

import dev.hivens.ui.host.allowedBy
import dev.hivens.ui.host.ownFrameAllowedBy
import dev.hivens.ui.host.asCapabilities
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.model.Frame
import dev.hivens.window.api.WindowAllows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a window allows, its config cut down to what the window manager lets through, and what the caption buttons make of it. */
class WindowCapabilitiesTest {

    @Test
    fun `what the window manager left reaches the frame unchanged`() {
        assertEquals(WindowCapabilities.Everything, WindowAllows().asCapabilities())
        assertEquals(
            WindowCapabilities.Nothing,
            WindowAllows(resizable = false, maximizable = false, minimizable = false, movable = false).asCapabilities(),
        )
        assertEquals(
            WindowCapabilities(move = true, resize = false, maximize = true, minimize = false),
            WindowAllows(resizable = false, maximizable = true, minimizable = false, movable = true).asCapabilities(),
        )
    }

    @Test
    fun `a config that allows nothing allows nothing where the window manager allows everything, but the move`() {
        val fixed = Frame(resizable = false, maximizable = false, minimizable = false)
        assertEquals(
            WindowCapabilities(move = true, resize = false, maximize = false, minimize = false),
            allowedBy(fixed, WindowCapabilities.Everything),
        )
    }

    @Test
    fun `a config that allows everything allows only what the window manager lets through`() {
        assertEquals(WindowCapabilities.Nothing, allowedBy(Frame(), WindowCapabilities.Nothing))
        val wm = WindowCapabilities(move = false, resize = true, maximize = false, minimize = true)
        assertEquals(wm, allowedBy(Frame(), wm))
    }

    @Test
    fun `each action is cut on its own`() {
        val wm = WindowCapabilities.Everything
        assertEquals(WindowCapabilities.Everything.copy(resize = false), allowedBy(Frame(resizable = false), wm))
        assertEquals(WindowCapabilities.Everything.copy(maximize = false), allowedBy(Frame(maximizable = false), wm))
        assertEquals(WindowCapabilities.Everything.copy(minimize = false), allowedBy(Frame(minimizable = false), wm))
    }

    @Test
    fun `a frame of the window's own is the config asking for none of the system's`() {
        val own = Frame(chrome = Frame.NONE)
        assertTrue(ownFrameAllowedBy(own, wmLeavesFrame = true))
        assertFalse(ownFrameAllowedBy(Frame(chrome = Frame.SYSTEM), wmLeavesFrame = true), "the config asks for the system's frame")
        // The second half is kept for a host that cannot give a window its own frame, and is passed true everywhere
        // now: a window says at creation what frame it wears and the compositor honours it.
        assertFalse(ownFrameAllowedBy(own, wmLeavesFrame = false))
    }

    @Test
    fun `whether the window wears its own frame is its config and the window manager, read the way the config is`() {
        for (wm in listOf(true, false)) {
            assertEquals(wm, ownFrameAllowedBy(Frame(chrome = " None "), wmLeavesFrame = wm), "chrome is read trimmed and in any case")
            assertFalse(ownFrameAllowedBy(Frame(chrome = "a newer kind"), wmLeavesFrame = wm), "a value this build does not know is the system's")
            assertFalse(ownFrameAllowedBy(Frame(), wmLeavesFrame = wm), "a config that says nothing asks for the system's")
        }
    }

    @Test
    fun `a window that cannot be maximised offers no maximise, and the published state says so`() {
        // One question now, where there were two: what the window manager leaves, and separately whether the toolkit
        // could maximise a frame at all. The window answers the first and there is no second, since nothing is
        // between the launcher and the windowing system any more.
        val cannot = WindowAllows(maximizable = false)
        assertEquals(WindowCapabilities.Everything.copy(maximize = false), cannot.asCapabilities())
        assertFalse(allowedBy(Frame(), cannot.asCapabilities()).maximize)
    }

    @Test
    fun `auto shows the buttons where the window wears its own frame and the window manager leaves anything to it`() {
        assertTrue(WindowControlsMode.Auto.resolved(WindowCapabilities.Everything, ownFrame = true))
        assertTrue(WindowControlsMode.Auto.resolved(WindowCapabilities.Nothing.copy(minimize = true), ownFrame = true))
        assertFalse(WindowControlsMode.Auto.resolved(WindowCapabilities.Nothing, ownFrame = true))
        assertFalse(WindowControlsMode.Auto.resolved(WindowCapabilities.Everything, ownFrame = false), "beside the system's own buttons")
    }

    @Test
    fun `show and hide are the user's word over what the window manager declares`() {
        assertTrue(WindowControlsMode.Show.resolved(WindowCapabilities.Nothing, ownFrame = false), "a window manager that draws no title bar still gets close")
        assertFalse(WindowControlsMode.Hide.resolved(WindowCapabilities.Everything, ownFrame = true))
    }
}
