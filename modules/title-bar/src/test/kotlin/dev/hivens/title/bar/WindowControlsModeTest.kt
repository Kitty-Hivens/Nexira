package dev.hivens.title.bar

import dev.hivens.window.api.WindowAllows
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When a title bar draws the caption buttons. */
class WindowControlsModeTest {

    private val everything = WindowAllows()
    private val nothing = WindowAllows(resizable = false, maximizable = false, minimizable = false, movable = false)

    @Test
    fun `auto shows the buttons where the window wears its own frame and the window manager leaves anything to it`() {
        assertTrue(WindowControlsMode.Auto.resolved(everything, ownFrame = true, fullscreen = false))
        assertTrue(WindowControlsMode.Auto.resolved(nothing.copy(minimizable = true), ownFrame = true, fullscreen = false))
        assertFalse(WindowControlsMode.Auto.resolved(nothing, ownFrame = true, fullscreen = false))
        assertFalse(WindowControlsMode.Auto.resolved(everything, ownFrame = false, fullscreen = false), "beside the system's own buttons")
    }

    @Test
    fun `show and hide are the user's word over what the window manager declares`() {
        assertTrue(WindowControlsMode.Show.resolved(nothing, ownFrame = false, fullscreen = false), "a window manager that draws no title bar still gets close")
        assertFalse(WindowControlsMode.Hide.resolved(everything, ownFrame = true, fullscreen = false))
    }

    @Test
    fun `in full screen there are no buttons, asked for or not`() {
        for (mode in WindowControlsMode.entries) assertFalse(mode.resolved(everything, ownFrame = true, fullscreen = true), "$mode")
    }
}
