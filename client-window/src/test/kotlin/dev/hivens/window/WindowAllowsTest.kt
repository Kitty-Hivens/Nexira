package dev.hivens.window

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What a window's config turns into for the system: the Win32 style and the Motif hints. */
class WindowAllowsTest {

    private val maximizeBox = 0x00010000L
    private val minimizeBox = 0x00020000L

    // WS_OVERLAPPEDWINDOW, the style of a frame the system draws, and a popup with a
    // sizing border and both boxes, the way an undecorated one can stand.
    private val overlapped = 0x00CF0000L
    private val popup = 0x80000000L or 0x00040000L or maximizeBox or minimizeBox

    private val noMaximize = WindowAllows.Everything.copy(maximize = false)
    private val noMinimize = WindowAllows.Everything.copy(minimize = false)
    private val fixed = WindowAllows(resize = false, maximize = false, minimize = false)

    @Test
    fun `a config that allows everything leaves the style as it is`() {
        assertEquals(overlapped, win32Style(overlapped, WindowAllows.Everything))
        assertEquals(popup, win32Style(popup, WindowAllows.Everything))
    }

    @Test
    fun `forbidding maximise clears the maximise box and nothing else`() {
        assertEquals(overlapped and maximizeBox.inv(), win32Style(overlapped, noMaximize))
        assertEquals(popup and maximizeBox.inv(), win32Style(popup, noMaximize))
    }

    @Test
    fun `forbidding minimise clears the minimise box and nothing else`() {
        assertEquals(overlapped and minimizeBox.inv(), win32Style(overlapped, noMinimize))
    }

    @Test
    fun `resizing is not the style's to take`() {
        assertEquals(overlapped, win32Style(overlapped, WindowAllows.Everything.copy(resize = false)))
        assertEquals(overlapped and (maximizeBox or minimizeBox).inv(), win32Style(overlapped, fixed))
    }

    @Test
    fun `a box the style never had stays off`() {
        val bare = overlapped and maximizeBox.inv()
        assertEquals(bare, win32Style(bare, noMaximize))
        assertEquals(bare, win32Style(bare, WindowAllows.Everything))
    }

    @Test
    fun `no hints where maximising and minimising are both allowed`() {
        assertNull(motifHints(WindowAllows.Everything, null))
        assertNull(motifHints(WindowAllows.Everything.copy(resize = false), null), "resizing alone is AWT's")
        assertNull(motifHints(WindowAllows.Everything, longArrayOf(3, 1, 0, 0, 0)))
    }

    @Test
    fun `each combination lists the functions it allows`() {
        val move = MWM_FUNC_MOVE
        val close = MWM_FUNC_CLOSE
        val resize = MWM_FUNC_RESIZE
        val min = MWM_FUNC_MINIMIZE
        val max = MWM_FUNC_MAXIMIZE
        val cases = mapOf(
            WindowAllows(resize = true, maximize = false, minimize = true) to (move or close or resize or min),
            WindowAllows(resize = true, maximize = true, minimize = false) to (move or close or resize or max),
            WindowAllows(resize = true, maximize = false, minimize = false) to (move or close or resize),
            WindowAllows(resize = false, maximize = false, minimize = true) to (move or close or min),
            WindowAllows(resize = false, maximize = true, minimize = false) to (move or close or max),
            WindowAllows(resize = false, maximize = false, minimize = false) to (move or close),
        )
        cases.forEach { (allows, functions) ->
            assertContentEquals(longArrayOf(MWM_HINTS_FUNCTIONS, functions, 0, 0, 0), motifHints(allows, null), "$allows")
        }
    }

    @Test
    fun `the decorations AWT wrote for an undecorated window stay`() {
        // flags FUNCTIONS and DECORATIONS, every function, no decorations.
        val undecorated = longArrayOf(3, MWM_FUNC_ALL, 0, 0, 0)
        val hints = assertNotNull(motifHints(noMaximize, undecorated))
        assertContentEquals(longArrayOf(3, 46, 0, 0, 0), hints)
        // flags FUNCTIONS and DECORATIONS, every function, every decoration.
        val decorated = longArrayOf(3, MWM_FUNC_ALL, 1, 0, 0)
        assertContentEquals(longArrayOf(3, 54, 1, 0, 0), motifHints(noMinimize, decorated))
    }

    @Test
    fun `nothing AWT took away comes back`() {
        // What AWT writes for a frame that is not resizable: every function but resizing and maximising.
        val notResizable = longArrayOf(3, MWM_FUNC_ALL or MWM_FUNC_RESIZE or MWM_FUNC_MAXIMIZE, 1, 0, 0)
        val hints = assertNotNull(motifHints(noMinimize, notResizable))
        assertEquals(MWM_FUNC_MOVE or MWM_FUNC_CLOSE, hints[1])
        // Functions listed one by one are taken as they are.
        val listed = longArrayOf(1, MWM_FUNC_MOVE or MWM_FUNC_MAXIMIZE, 0, 0, 0)
        assertEquals(MWM_FUNC_MOVE, motifHints(noMaximize, listed)?.get(1))
    }

    @Test
    fun `hints written once read back the same`() {
        val first = assertNotNull(motifHints(noMaximize, longArrayOf(3, MWM_FUNC_ALL, 0, 0, 0)))
        assertContentEquals(first, motifHints(noMaximize, first))
    }

    @Test
    fun `a short property is filled out to five longs`() {
        assertContentEquals(longArrayOf(3, 46, 0, 0, 0), motifHints(noMaximize, longArrayOf(2, 0)))
    }
}
