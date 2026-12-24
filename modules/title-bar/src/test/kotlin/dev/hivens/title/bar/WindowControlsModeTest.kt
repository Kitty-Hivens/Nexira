package dev.hivens.title.bar

import dev.hivens.widget.api.WindowCapabilities
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When a title bar draws the caption buttons. */
class WindowControlsModeTest {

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
