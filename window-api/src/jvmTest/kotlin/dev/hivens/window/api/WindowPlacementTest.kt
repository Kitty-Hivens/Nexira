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

    /**
     * What a person may do to a window is STATE, not a property of the moment it was made.
     *
     * It comes from the document the composition draws, and a document is edited while the launcher runs, so a
     * window that could only be told once was a window that could not follow its own configuration. The same goes
     * for the floor on its size, which the launcher works out from the layout it ended up drawing.
     */
    @Test
    fun `what the person may do can be changed after the window is made`() {
        val names = Window::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue("allow" in names, "the contract offers $names")
        assertTrue("minimumSize" in names, "a window whose floor is fixed at creation cannot follow its own layout")
    }

    /** And what was asked is not what was given: the state says what the system really left. */
    @Test
    fun `the state reports what is allowed, not what was asked for`() {
        val fields = WindowState::class.java.declaredFields.map { it.name }.toSet()
        assertTrue("allows" in fields, "the state carries $fields, so nothing can tell a refused wish from a kept one")
    }

    /** Both asked at creation, since no windowing system adds either afterwards. */
    @Test
    fun `transparency and the icon are asked when the window is made`() {
        val spec = WindowSpec()
        assertTrue(!spec.transparent)
        assertNull(spec.icon)
    }
}
