package dev.hivens.window.sdl

import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowHitTest
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowRegion
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lwjgl.sdl.SDLVideo.SDL_DestroyWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayForWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowDisplayScale
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowPixelDensity
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowPosition
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowSizeInPixels
import org.lwjgl.sdl.SDLVideo.SDL_HideWindow
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_DRAGGABLE
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_NORMAL
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_BOTTOM
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_BOTTOMLEFT
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_BOTTOMRIGHT
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_LEFT
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_RIGHT
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_TOP
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_TOPLEFT
import org.lwjgl.sdl.SDLVideo.SDL_HITTEST_RESIZE_TOPRIGHT
import org.lwjgl.sdl.SDLVideo.SDL_MaximizeWindow
import org.lwjgl.sdl.SDLVideo.SDL_MinimizeWindow
import org.lwjgl.sdl.SDLVideo.SDL_RaiseWindow
import org.lwjgl.sdl.SDLVideo.SDL_RestoreWindow
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowFullscreen
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowHitTest
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowIcon
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowMinimumSize
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowResizable
import org.lwjgl.sdl.SDLVideo.SDL_ShowWindow
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowTitle
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_ARGB8888
import org.lwjgl.sdl.SDLSurface.SDL_CreateSurfaceFrom
import org.lwjgl.sdl.SDLSurface.SDL_DestroySurface
import org.lwjgl.system.MemoryUtil
import java.nio.ByteOrder
import org.lwjgl.sdl.SDL_HitTest
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetInt
import org.slf4j.LoggerFactory

/**
 * One SDL window. Every call into SDL happens on the platform's thread: a command made anywhere else is handed over
 * and lands on the next pass, which is also why none of them answers anything.
 */
internal class SdlWindow(
    private val platform: Platform,
    private val pointer: Long,
    override val handle: WindowHandle,
    asked: WindowAllows,
    private val onClosed: (SdlWindow) -> Unit,
) : Window {

    /** What was last asked for. The state reports this cut down to what SDL can really refuse. */
    private var asked: WindowAllows = asked

    private val log = LoggerFactory.getLogger(SdlWindow::class.java)

    private val _state = MutableStateFlow(readState().copy(allows = asked.copy(maximizable = true, minimizable = true, movable = true)))

    /** Freed when the window closes or the test changes, or the native callback outlives what it calls. */
    private var hitTestCallback: SDL_HitTest? = null

    @Volatile
    private var closed = false

    override val state: StateFlow<WindowState> = _state.asStateFlow()

    /** Folds what the platform reported into the state its holder watches. */
    fun took(event: PlatformEvent) {
        _state.took(event)
    }

    override fun resize(width: Int, height: Int) = onPlatform { SDL_SetWindowSize(pointer, width, height) }

    override fun show(visibility: WindowVisibility) = onPlatform {
        when (visibility) {
            WindowVisibility.Normal -> {
                SDL_SetWindowFullscreen(pointer, false)
                SDL_RestoreWindow(pointer)
            }
            WindowVisibility.Minimized -> SDL_MinimizeWindow(pointer)
            WindowVisibility.Maximized -> SDL_MaximizeWindow(pointer)
            WindowVisibility.Fullscreen -> SDL_SetWindowFullscreen(pointer, true)
        }
    }

    /**
     * Takes the window off the desktop and puts it back, with everything in it alive meanwhile.
     *
     * SDL remembers how the window stood, so one hidden while maximised comes back maximised, which is what the
     * contract promises and what a launcher put away to its tray icon needs.
     */
    override fun visible(visible: Boolean) = onPlatform {
        if (visible) SDL_ShowWindow(pointer) else SDL_HideWindow(pointer)
    }

    override fun raise() = onPlatform { SDL_RaiseWindow(pointer) }

    override fun title(title: String) = onPlatform { SDL_SetWindowTitle(pointer, title) }

    override fun move(x: Int, y: Int) = onPlatform { SDL_SetWindowPosition(pointer, x, y) }

    /**
     * What SDL can forbid, and what it cannot.
     *
     * Resizing it can, so that is asked of it. Maximising, minimising and moving it cannot: on every system under SDL
     * those are hints a window manager reads, and SDL offers no way to set or to read them. So they are reported as
     * allowed whatever was asked, because the person really can do them, and a frame drawn from this state will not
     * offer a button that does nothing. Said out loud rather than quietly dropped: the old AWT window DID forbid
     * them, and DID read back what an X11 window manager declared it would honour, so this is something the move
     * costs until a provider does that work again against the window the system gave.
     */
    override fun allow(allows: WindowAllows) = onPlatform {
        SDL_SetWindowResizable(pointer, allows.resizable)
        asked = allows
        publishAllows()
    }

    override fun minimumSize(width: Int, height: Int) = onPlatform {
        SDL_SetWindowMinimumSize(pointer, width.coerceAtLeast(0), height.coerceAtLeast(0))
    }

    /** What the person may really do: what was asked, with the two SDL cannot refuse put back. */
    private fun publishAllows() {
        _state.value = _state.value.copy(allows = asked.copy(maximizable = true, minimizable = true, movable = true))
    }

    /**
     * The window's picture, made into a surface SDL can read and let go of again at once.
     *
     * SDL copies the pixels into the window when the icon is set, so the surface and the memory under it are only
     * needed for the length of the call. Holding either afterwards would be a leak per icon change, and a window's
     * icon changes whenever its look does.
     */
    override fun icon(icon: WindowIcon?) = onPlatform {
        if (icon == null) return@onPlatform
        val pixels = MemoryUtil.memAlloc(icon.argb.size * Int.SIZE_BYTES)
        try {
            // Native order, because SDL_PIXELFORMAT_ARGB8888 names the order the bytes sit in on this machine, and
            // the Ints handed over are in the machine's order already.
            pixels.order(ByteOrder.nativeOrder()).asIntBuffer().put(icon.argb).flip()
            val surface = SDL_CreateSurfaceFrom(icon.width, icon.height, SDL_PIXELFORMAT_ARGB8888, pixels, icon.width * Int.SIZE_BYTES)
            if (surface != null) {
                SDL_SetWindowIcon(pointer, surface)
                SDL_DestroySurface(surface)
            }
        } finally {
            MemoryUtil.memFree(pixels)
        }
    }

    override fun hitTest(test: WindowHitTest?) = onPlatform {
        hitTestCallback?.free()
        if (test == null) {
            hitTestCallback = null
            SDL_SetWindowHitTest(pointer, null, 0L)
            return@onPlatform
        }
        // SDL calls this inside the pump, before the press reaches anything drawn, and acts on the answer itself.
        // `area` points at an SDL_Point, two ints, in the DESKTOP's units, like every other position SDL reports.
        // The contract answers in the window's pixels, because whoever says where its frame is measured that frame
        // in the tree it drew, so the point is converted on the way in. Without it, on a scaled screen, the band
        // along the right and bottom edges could never be reached and the caption's own buttons sat under the
        // window manager's drag lane.
        val callback = SDL_HitTest.create { _, area, _ ->
            val density = density()
            val x = (memGetInt(area) * density).toInt()
            val y = (memGetInt(area + Int.SIZE_BYTES) * density).toInt()
            val region = runCatching { test.at(x, y) }
                .onFailure { log.error("a window's hit test threw, the point counts as content", it) }
                .getOrDefault(WindowRegion.Content)
            region.toSdl()
        }
        hitTestCallback = callback
        SDL_SetWindowHitTest(pointer, callback, 0L)
    }

    /** Apart from [onPlatform] because that refuses to touch a closed window, and this is what closes it. */
    override fun close() {
        if (platform.onMain()) closeNow() else platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) { closeNow() }
    }

    private fun closeNow() {
        if (closed) return
        closed = true
        hitTestCallback?.free()
        hitTestCallback = null
        SDL_DestroyWindow(pointer)
        onClosed(this)
        log.info("window {} closed", handle.id)
    }

    /** What SDL says about the window right now, for the state it starts in before anything is reported. */
    private fun readState(): WindowState = MemoryStack.stackPush().use { stack ->
        val a = stack.mallocInt(1)
        val b = stack.mallocInt(1)
        SDL_GetWindowSizeInPixels(pointer, a, b)
        val width = a[0]
        val height = b[0]
        SDL_GetWindowPosition(pointer, a, b)
        WindowState(
            width = width,
            height = height,
            x = a[0],
            y = b[0],
            scale = SDL_GetWindowDisplayScale(pointer).takeIf { it > 0f } ?: 1f,
            // Zero is SDL's way of saying it could not tell, which the contract calls not having been said yet.
            display = SDL_GetDisplayForWindow(pointer).takeIf { it != 0 }?.toLong(),
        )
    }

    /**
     * How many pixels this window draws per unit of the desktop's own coordinates, which is how its two coordinate
     * spaces are told apart: it is asked for and placed in the desktop's units, and what is drawn in it is pixels.
     * One on an ordinary screen, so everything here is the same arithmetic on both kinds of machine.
     */
    private fun density(): Float = SDL_GetWindowPixelDensity(pointer).takeIf { it > 0f } ?: 1f

    /**
     * Runs [block] on the platform's thread, now if that is where the caller already is, and never on a window that
     * has been closed.
     *
     * The closed check is not tidiness. A command handed over from another thread lands a pass later, so a title set
     * or a frame registered as a window closes would arrive at a pointer the windowing system has already freed, and
     * what it reads out of that freed memory decides whether it merely does nothing.
     */
    private inline fun onPlatform(crossinline block: () -> Unit) {
        if (closed) return
        if (platform.onMain()) block() else platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) { block() }
    }
}

/** The contract's regions in SDL's numbers. */
internal fun WindowRegion.toSdl(): Int = when (this) {
    WindowRegion.Content -> SDL_HITTEST_NORMAL
    WindowRegion.Drag -> SDL_HITTEST_DRAGGABLE
    WindowRegion.Top -> SDL_HITTEST_RESIZE_TOP
    WindowRegion.Bottom -> SDL_HITTEST_RESIZE_BOTTOM
    WindowRegion.Left -> SDL_HITTEST_RESIZE_LEFT
    WindowRegion.Right -> SDL_HITTEST_RESIZE_RIGHT
    WindowRegion.TopLeft -> SDL_HITTEST_RESIZE_TOPLEFT
    WindowRegion.TopRight -> SDL_HITTEST_RESIZE_TOPRIGHT
    WindowRegion.BottomLeft -> SDL_HITTEST_RESIZE_BOTTOMLEFT
    WindowRegion.BottomRight -> SDL_HITTEST_RESIZE_BOTTOMRIGHT
}
