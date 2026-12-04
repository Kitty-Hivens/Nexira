package dev.hivens.window.api

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What a window may be asked for, which is the half of this contract the launcher's own shell needs and the half
 * that was missing: a window that can be resized, raised and renamed but not moved is a window a person cannot put
 * back where they left it.
 */
class WindowPlacementTest {

    @Test
    fun `a window can be moved, not only resized`() {
        val names = Window::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue("move" in names, "the contract offers $names")
        assertTrue("icon" in names, "a window with no way to wear an icon shows the desktop's blank one")
    }

    /**
     * Null is not a corner. A first run wants the system to place it; a launcher opening where it was left passes
     * what it saved. Defaulting to zero would put every first run in the corner of the leftmost screen.
     */
    @Test
    fun `where it opens is unasked by default rather than the corner`() {
        assertNull(WindowSpec().x)
        assertNull(WindowSpec().y)
    }

    /** Both asked at creation, since no windowing system adds either afterwards. */
    @Test
    fun `transparency and the icon are asked when the window is made`() {
        val spec = WindowSpec()
        assertTrue(!spec.transparent)
        assertNull(spec.icon)
    }
}
