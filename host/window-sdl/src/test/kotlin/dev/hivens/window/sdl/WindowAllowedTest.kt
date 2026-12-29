package dev.hivens.window.sdl

import dev.hivens.window.api.WindowAllows
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a window allows: what was asked for, less what the compositor does not do. */
class WindowAllowedTest {

    @Test
    fun `an action neither side refuses is allowed, and one either refuses is not`() {
        val all = WindowAllows()
        val tiling = XdgCapabilities.Undeclared.copy(minimize = false)
        assertEquals(all, allowed(all, XdgCapabilities.Undeclared))
        assertEquals(all.copy(minimizable = false), allowed(all, tiling))
        assertEquals(all.copy(maximizable = false), allowed(all.copy(maximizable = false), XdgCapabilities.Undeclared), "a config that forbids it is not overruled")
        assertEquals(all.copy(resizable = false), allowed(all.copy(resizable = false), XdgCapabilities.Undeclared))
    }
}
