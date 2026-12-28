package dev.hivens.window.sdl

import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.flow.MutableStateFlow
import org.lwjgl.sdl.SDLVideo
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What a window makes of what the platform told it, and the table between the contract's regions and SDL's numbers.
 * Both are pure, so they are held without a windowing system: opening a real window is the live probe's job.
 */
class WindowStateFoldTest {

    private val window = WindowHandle(3)

    private fun fold(vararg events: PlatformEvent, density: () -> Float = { 1f }): WindowState {
        val state = MutableStateFlow(WindowState())
        events.forEach { state.took(it, density) }
        return state.value
    }

    @Test
    fun `a resize is the size, a move is the place, and neither touches the other`() {
        val state = fold(
            PlatformEvent.Resized(window, 1600, 900),
            PlatformEvent.Moved(window, 40, 60),
        )
        assertEquals(1600, state.width)
        assertEquals(900, state.height)
        assertEquals(40, state.x)
        assertEquals(60, state.y)
    }

    @Test
    fun `focus, how the window stands and its scale are each kept apart`() {
        val state = fold(
            PlatformEvent.Resized(window, 800, 600),
            PlatformEvent.FocusChanged(window, focused = true),
            PlatformEvent.StateChanged(window, WindowVisibility.Maximized),
            PlatformEvent.ScaleChanged(window, 1.5f),
        )
        assertEquals(true, state.focused)
        assertEquals(WindowVisibility.Maximized, state.visibility)
        assertEquals(1.5f, state.scale)
        assertEquals(800, state.width, "a scale change is not a resize")
    }

    @Test
    fun `the density is asked of the window as its size or its scale changes`() {
        assertEquals(2f, fold(PlatformEvent.Resized(window, 800, 600), density = { 2f }).density)
        val scaled = fold(PlatformEvent.ScaleChanged(window, 1.5f), density = { 1f })
        assertEquals(1.5f, scaled.scale)
        assertEquals(1f, scaled.density, "a desktop that counts in pixels does so at every scale")
        assertEquals(1f, fold(PlatformEvent.Moved(window, 10, 10), density = { error("a move changes no density") }).density)
    }

    @Test
    fun `the last word on a thing is the one that counts`() {
        val state = fold(
            PlatformEvent.FocusChanged(window, focused = true),
            PlatformEvent.FocusChanged(window, focused = false),
            PlatformEvent.StateChanged(window, WindowVisibility.Maximized),
            PlatformEvent.StateChanged(window, WindowVisibility.Normal),
        )
        assertEquals(false, state.focused)
        assertEquals(WindowVisibility.Normal, state.visibility)
    }

    @Test
    fun `being taken off the desktop is not the same as how the window stands`() {
        val state = fold(
            PlatformEvent.StateChanged(window, WindowVisibility.Maximized),
            PlatformEvent.VisibleChanged(window, visible = false),
        )
        assertEquals(false, state.visible)
        assertEquals(
            WindowVisibility.Maximized,
            state.visibility,
            "a window put away to a tray icon comes back standing the way it stood",
        )
        assertEquals(true, fold(PlatformEvent.VisibleChanged(window, visible = true)).visible)
        assertEquals(true, WindowState().visible, "a window is drawn until something says otherwise")
    }

    @Test
    fun `the screen the window is on is what the system last said, and unsaid before that`() {
        assertEquals(null, WindowState().display)
        assertEquals(7L, fold(PlatformEvent.DisplayChanged(window, 7L)).display)
        assertEquals(
            2L,
            fold(PlatformEvent.DisplayChanged(window, 7L), PlatformEvent.DisplayChanged(window, 2L)).display,
        )
        assertEquals(
            null,
            fold(PlatformEvent.Moved(window, 4000, 0)).display,
            "moving is not changing screens: the system says which screen, and a corner does not",
        )
    }

    /** Events a window has nothing to say about leave it as it was, rather than resetting anything. */
    @Test
    fun `what a window does not answer leaves it alone`() {
        val state = fold(
            PlatformEvent.Resized(window, 1024, 768),
            PlatformEvent.PointerMoved(window, 12f, 34f),
            PlatformEvent.TextCommitted(window, "привет"),
            PlatformEvent.CloseRequested(window),
        )
        assertEquals(1024, state.width)
        assertEquals(768, state.height)
        assertEquals(WindowState(width = 1024, height = 768), state)
    }

    /** Every region has an SDL number of its own, or a frame the interface draws would resize by the wrong edge. */
    @Test
    fun `every region of the contract maps onto its own number in SDL`() {
        val mapped = WindowRegion.entries.associateWith { it.toSdl() }
        assertEquals(WindowRegion.entries.size, mapped.values.toSet().size, "two regions share one SDL number")
        assertEquals(SDLVideo.SDL_HITTEST_NORMAL, WindowRegion.Content.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_DRAGGABLE, WindowRegion.Drag.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_TOP, WindowRegion.Top.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_BOTTOM, WindowRegion.Bottom.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_LEFT, WindowRegion.Left.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_RIGHT, WindowRegion.Right.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_TOPLEFT, WindowRegion.TopLeft.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_TOPRIGHT, WindowRegion.TopRight.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_BOTTOMLEFT, WindowRegion.BottomLeft.toSdl())
        assertEquals(SDLVideo.SDL_HITTEST_RESIZE_BOTTOMRIGHT, WindowRegion.BottomRight.toSdl())
    }
}
