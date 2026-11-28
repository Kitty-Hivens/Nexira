package hivens.ui.chrome

import hivens.ui.host.allowedBy
import hivens.ui.host.ownFrameAllowedBy
import hivens.widget.api.WindowCapabilities
import hivens.widget.model.Frame
import hivens.window.WindowActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a window allows, its config cut down to what the window manager lets through, and what the caption buttons make of it. */
class WindowCapabilitiesTest {

    @Test
    fun `the window manager's allowed actions reach the frame unchanged`() {
        assertEquals(WindowCapabilities.Everything, WindowActions.Everything.toCapabilities())
        assertEquals(WindowCapabilities.Nothing, WindowActions.Nothing.toCapabilities())
        assertEquals(
            WindowCapabilities(move = true, resize = false, maximize = true, minimize = false),
            WindowActions(move = true, resize = false, maximize = true, minimize = false).toCapabilities(),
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
    fun `a frame of the window's own needs a config that asks for none of the system's and a window manager that leaves it`() {
        val own = Frame(chrome = Frame.NONE)
        assertTrue(ownFrameAllowedBy(own, wmLeavesFrame = true))
        assertFalse(ownFrameAllowedBy(own, wmLeavesFrame = false), "the window manager keeps the frame to itself")
        assertFalse(ownFrameAllowedBy(Frame(chrome = Frame.SYSTEM), wmLeavesFrame = true), "the config asks for the system's frame")
    }

    @Test
    fun `auto shows the buttons wherever the window manager leaves anything to the frame`() {
        assertTrue(WindowControlsMode.Auto.resolved(WindowCapabilities.Everything))
        assertTrue(WindowControlsMode.Auto.resolved(WindowCapabilities.Nothing.copy(minimize = true)))
        assertFalse(WindowControlsMode.Auto.resolved(WindowCapabilities.Nothing))
    }

    @Test
    fun `show and hide are the user's word over what the window manager declares`() {
        assertTrue(WindowControlsMode.Show.resolved(WindowCapabilities.Nothing))
        assertFalse(WindowControlsMode.Hide.resolved(WindowCapabilities.Everything))
    }
}
