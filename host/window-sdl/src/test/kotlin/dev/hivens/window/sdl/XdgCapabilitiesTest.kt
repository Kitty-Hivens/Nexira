package dev.hivens.window.sdl

import kotlin.test.Test
import kotlin.test.assertEquals

class XdgCapabilitiesTest {

    @Test
    fun `the values of the event's array map onto the four actions`() {
        assertEquals(
            XdgCapabilities(windowMenu = false, maximize = true, fullscreen = true, minimize = false),
            XdgCapabilities.of(intArrayOf(3, 2)),
        )
        assertEquals(XdgCapabilities.Undeclared, XdgCapabilities.of(intArrayOf(1, 2, 3, 4)))
    }

    @Test
    fun `an empty array declares nothing and a value from a later version is ignored`() {
        assertEquals(XdgCapabilities(windowMenu = false, maximize = false, fullscreen = false, minimize = false), XdgCapabilities.of(intArrayOf()))
        assertEquals(XdgCapabilities(windowMenu = false, maximize = false, fullscreen = false, minimize = true), XdgCapabilities.of(intArrayOf(4, 9)))
    }
}
