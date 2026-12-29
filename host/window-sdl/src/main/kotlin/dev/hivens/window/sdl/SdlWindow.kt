package dev.hivens.window.sdl

import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.PressTest
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowIcon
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
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED
import org.lwjgl.sdl.SDLEvents.SDL_PushEvent
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.sdl.SDL_HitTest
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetInt
import org.slf4j.LoggerFactory
import kotlin.coroutines.EmptyCoroutineContext

/**
 * One SDL window. Every call into SDL happens on the platform's thread: a command made anywhere else is handed over
 * and lands on the next pass, which is also why none of them answers anything.
 */
internal class SdlWindow(
    private val platform: Platform,
    private val pointer: Long,
    override val handle: WindowHandle,
    asked: WindowAllows,
    private val chrome: WindowChrome,
    private val declared: XdgCapabilities,
    private val onClosed: (SdlWindow) -> Unit,
) : Window {

    /** What was last asked for. The state reports this cut down to what SDL can really refuse. */
    private var asked: WindowAllows = asked

    private val log = LoggerFactory.getLogger(SdlWindow::class.java)

    private val _state = MutableStateFlow(readState().copy(allows = allowed(asked, declared), chrome = chrome))

    private val regions = FrameRegions()

    @Volatile
    private var press: PressTest? = null

    /** Asked by the window manager where the content draws the frame. Freed as the window closes, or it outlives what it calls. */
    private var hitTestCallback: SDL_HitTest? = null

    @Volatile
    private var closed = false

    override val state: StateFlow<WindowState> = _state.asStateFlow()

    init {
        if (chrome == WindowChrome.Own) asksAboutTheFrame()
    }

    /** Folds what the platform reported into the state its holder watches. */
    fun took(event: PlatformEvent) {
        _state.took(event, ::density)
    }

    override fun resize(width: Int, height: Int) = onPlatform { SDL_SetWindowSize(pointer, width, height) }

    override fun show(visibility: WindowVisibility) = onPlatform {
        when (visibility) {
            WindowVisibility.Normal -> {
                SDL_SetWindowFullscreen(pointer, false)
                SDL_RestoreWindow(pointer)
            }
            WindowVisibility.Minimized -> SDL_MinimizeWindow(pointer)
            WindowVisibility.Maximized -> {
                // SDL maximizes under the full screen and leaves the window in it.
                SDL_SetWindowFullscreen(pointer, false)
                SDL_MaximizeWindow(pointer)
            }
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
     * Resizing is set through SDL, which can neither forbid maximizing and minimizing nor tell what the window manager
     * allows of them: that is what the compositor declares ([declared]).
     */
    override fun allow(allows: WindowAllows) = onPlatform {
        SDL_SetWindowResizable(pointer, allows.resizable)
        asked = allows
        publishAllows()
    }

    override fun minimumSize(width: Int, height: Int) = onPlatform {
        SDL_SetWindowMinimumSize(pointer, width.coerceAtLeast(0), height.coerceAtLeast(0))
    }

    private fun publishAllows() {
        _state.value = _state.value.copy(allows = allowed(asked, declared))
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

    override fun frame(part: FramePart) = regions.put(part)

    override fun takesPress(test: PressTest?) {
        press = test
    }

    override fun requestClose() = onPlatform {
        SDL_Event.calloc().use { event ->
            event.window().type(SDL_EVENT_WINDOW_CLOSE_REQUESTED).windowID(handle.id.toInt())
            SDL_PushEvent(event)
        }
    }

    /**
     * Tells the window manager to ask this window what is at a point before it hands a press to the content. SDL asks inside
     * the pump and acts on the answer itself. `area` is an SDL_Point, two ints in the DESKTOP's units, and the regions are in
     * pixels, so the point is converted: without it the edges of a scaled screen could never be reached.
     */
    private fun asksAboutTheFrame() {
        val callback = SDL_HitTest.create { _, area, _ ->
            val density = density()
            val x = (memGetInt(area) * density).toInt()
            val y = (memGetInt(area + Int.SIZE_BYTES) * density).toInt()
            val now = _state.value
            val filling = now.visibility == WindowVisibility.Maximized || now.visibility == WindowVisibility.Fullscreen
            runCatching { regions.at(x, y, now.width, now.height, GRIP_PIXELS, now.allows, filling) { px, py -> press?.at(px, py) == true } }
                .onFailure { log.error("what is at a point of the frame could not be told, it counts as content", it) }
                .getOrDefault(WindowRegion.Content).toSdl()
        }
        hitTestCallback = callback
        SDL_SetWindowHitTest(pointer, callback, 0L)
    }

    /** Apart from [onPlatform] because that refuses to touch a closed window, and this is what closes it. */
    override fun close() {
        if (platform.onMain()) closeNow() else platform.main.dispatch(EmptyCoroutineContext) { closeNow() }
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
            density = density(),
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
     * The closed check is not tidiness, and it is made where [block] runs. A command handed over from another thread
     * lands a pass later, so a title set as a window closes would arrive at a pointer the windowing system has already
     * freed, and what it reads out of that freed memory decides whether it merely does nothing.
     */
    private fun onPlatform(block: () -> Unit) = platform.command({ closed }, block)
}

/** Runs [block] on the platform's thread, now where the caller is on it, unless the window is [closed] by then. */
internal fun Platform.command(closed: () -> Boolean, block: () -> Unit) {
    if (onMain()) {
        if (!closed()) block()
    } else {
        main.dispatch(EmptyCoroutineContext) { if (!closed()) block() }
    }
}

/** How wide the band along each edge of a window that draws its own frame is, in pixels. */
private const val GRIP_PIXELS = 6

/** What is left of what was [asked] for once the compositor has said what it does. */
internal fun allowed(asked: WindowAllows, declared: XdgCapabilities): WindowAllows =
    asked.copy(maximizable = asked.maximizable && declared.maximize, minimizable = asked.minimizable && declared.minimize)

/** The regions in SDL's numbers. */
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
