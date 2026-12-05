package dev.hivens.window.api

import dev.hivens.platform.api.WindowVisibility
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the contract promises, read rather than run: that a window opens at a size somebody can see, that the frame
 * is asked for when the window is made, and that nothing in the vocabulary comes from a provider's own library.
 */
class WindowContractTest {

    @Test
    fun `a window asked for with nothing said opens visible, resizable and framed by the desktop`() {
        val spec = WindowSpec()
        assertTrue(spec.width > 0 && spec.height > 0, "a window of no size is a window nobody sees")
        assertTrue(spec.allows.resizable)
        assertEquals(WindowChrome.System, spec.chrome, "the desktop's frame is what a person expects until asked otherwise")
        assertEquals(WindowVisibility.Normal, spec.visibility)
    }

    /** A window that has not been told anything yet is not focused and is at the scale of an ordinary display. */
    @Test
    fun `a state nobody has filled in says nothing has happened`() {
        val state = WindowState()
        assertEquals(0, state.width)
        assertEquals(0, state.height)
        assertEquals(WindowVisibility.Normal, state.visibility)
        assertEquals(false, state.focused)
        assertEquals(1f, state.scale)
    }

    /** Every edge and corner, plus a region that moves the window, or a frame the interface draws has no handles. */
    @Test
    fun `the hit test can name every edge, every corner, a drag and plain content`() {
        assertEquals(10, WindowRegion.entries.size)
        listOf(WindowRegion.Top, WindowRegion.Bottom, WindowRegion.Left, WindowRegion.Right).forEach {
            assertTrue(it in WindowRegion.entries)
        }
        listOf(WindowRegion.TopLeft, WindowRegion.TopRight, WindowRegion.BottomLeft, WindowRegion.BottomRight).forEach {
            assertTrue(it in WindowRegion.entries)
        }
        assertTrue(WindowRegion.Drag in WindowRegion.entries)
        assertTrue(WindowRegion.Content in WindowRegion.entries)
    }

    /** A window with no hit test set is all content, so a press reaches what is drawn and nothing is dragged. */
    @Test
    fun `a hit test answers in the window's own pixels`() {
        val test = WindowHitTest { x, y -> if (y < 32 && x > 0) WindowRegion.Drag else WindowRegion.Content }
        assertEquals(WindowRegion.Drag, test.at(100, 10))
        assertEquals(WindowRegion.Content, test.at(100, 200))
    }

    /** The same rule the platform's vocabulary is held to, for the same reason: a contract names no provider's library. */
    @Test
    fun `nothing in the contract carries a type from a provider's own library`() {
        val foreign = listOf("org.lwjgl", "org.jetbrains.skia", "java.awt", "androidx.compose", "sdl")
        // The GENERIC signature, not the erased one: a method taking `(SdlWindow) -> Unit` erases to a `Function1`
        // and the type inside it disappears, so a check over erased parameters would pass what it exists to stop.
        val names = listOf(Window::class.java, Windows::class.java, WindowState::class.java, WindowSpec::class.java, WindowHitTest::class.java)
            .flatMap { type -> type.declaredMethods.map { it.toGenericString() } }
        val wrong = names.filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the window contract names $wrong")
    }
}
