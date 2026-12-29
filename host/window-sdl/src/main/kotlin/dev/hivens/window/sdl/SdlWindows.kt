package dev.hivens.window.sdl

import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowState
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.api.Windows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLProperties.SDL_GetGlobalProperties
import org.lwjgl.sdl.SDLProperties.SDL_GetPointerProperty
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
import org.lwjgl.sdl.SDLVideo.SDL_PROP_GLOBAL_VIDEO_WAYLAND_WL_DISPLAY_POINTER
import org.lwjgl.sdl.SDLVideo.SDL_CreateWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowID
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowMinimumSize
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_BORDERLESS
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_HIDDEN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_HIGH_PIXEL_DENSITY
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_MAXIMIZED
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_METAL
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_OPENGL
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_VULKAN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_RESIZABLE
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_TRANSPARENT
import org.lwjgl.sdl.SDLVideo.SDL_WINDOWPOS_UNDEFINED
import org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition
import org.lwjgl.sdl.SDLVideo.SDL_ShowWindow
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetAttribute
import org.lwjgl.sdl.SDLVideo.SDL_GL_ALPHA_SIZE
import org.lwjgl.sdl.SDLVideo.SDL_GL_STENCIL_SIZE
import org.slf4j.LoggerFactory
import java.lang.foreign.MemorySegment
import java.util.concurrent.ConcurrentHashMap

/**
 * Opens SDL3 windows and keeps each one in step with what the platform reports about it.
 *
 * One listener on the pump for every window there is, rather than one each: the pump reports in one stream and a
 * listener per window would walk that stream once per window.
 *
 * It takes the platform's CONTRACT, not SDL's pump, so it would work against any other pump answering the same
 * contract. The root build fails if this module ever names one.
 */
class SdlWindows @JvmOverloads constructor(
    /**
     * The pump these windows belong to. Taken from the platform's own contract where the caller names none, which
     * is what the service lookup does: there is exactly one pump in a process, so there is nothing to choose and
     * nothing for an application to hand over. A test that runs its own pump passes it.
     */
    private val platform: Platform = Platform.found,
) : Windows {

    private val log = LoggerFactory.getLogger(SdlWindows::class.java)

    private val byHandle = ConcurrentHashMap<WindowHandle, SdlWindow>()
    private val _all = MutableStateFlow<List<Window>>(emptyList())

    override val all: StateFlow<List<Window>> = _all.asStateFlow()

    init {
        platform.listen { event -> event.window?.let { byHandle[it]?.took(event) } }
    }

    /** The window actions the compositor declares, read at the first window, on the platform's thread. */
    private val declared: XdgCapabilities by lazy {
        val display = if (SDL_GetCurrentVideoDriver() == "wayland") {
            SDL_GetPointerProperty(SDL_GetGlobalProperties(), SDL_PROP_GLOBAL_VIDEO_WAYLAND_WL_DISPLAY_POINTER, 0L)
        } else {
            0L
        }
        val read = if (display == 0L) XdgCapabilities.Undeclared else XdgCapabilities.read(MemorySegment.ofAddress(display)) ?: XdgCapabilities.Undeclared
        log.info("window actions the compositor declares: {}", read)
        read
    }

    /**
     * Opens a window. On the platform's thread, because that is where a windowing system allows it and because the
     * caller is handed the window back at once: hopping and waiting here would deadlock a caller already on it.
     */
    override fun open(spec: WindowSpec): Window {
        check(platform.onMain()) { "a window is opened on the platform's thread, see Platform.main" }
        var flags = SDL_WINDOW_HIGH_PIXEL_DENSITY
        if (spec.allows.resizable) flags = flags or SDL_WINDOW_RESIZABLE
        if (spec.chrome != WindowChrome.System) flags = flags or SDL_WINDOW_BORDERLESS
        if (spec.visibility == WindowVisibility.Maximized) flags = flags or SDL_WINDOW_MAXIMIZED
        // Opened already put away, rather than shown and hidden a moment later, which would flash. SDL draws a
        // window as soon as it is made unless it is told this at creation.
        //
        // On Windows a window with an icon is shown once it has it. The task bar takes the picture as the window
        // appears and keeps it, so one given a moment later left the bar with the picture of `java.exe`.
        val shownWithIcon = spec.visible && spec.icon != null && SDL_GetCurrentVideoDriver() == "windows"
        if (!spec.visible || shownWithIcon) flags = flags or SDL_WINDOW_HIDDEN
        // Asked at creation, like the surface, because no windowing system adds it afterwards.
        if (spec.transparent) flags = flags or SDL_WINDOW_TRANSPARENT
        // The GL surface's own attributes belong here and not with whatever draws through it, however odd that
        // reads: every system under SDL chooses the window's pixel format while the window is being made, so an
        // attribute set by a drawing target, which only exists once there is a window to make one for, is read by
        // nobody. Measured as exactly that, a stencil asked for too late and silently not given.
        if (spec.surface == WindowSurface.OpenGL) {
            // What a drawing target clips and masks with. Without it a tree still draws and quietly stops clipping,
            // so a list paints outside the box it scrolls in and a rounded corner comes out square.
            SDL_GL_SetAttribute(SDL_GL_STENCIL_SIZE, STENCIL_BITS)
            // The alpha has to be asked for separately on a GL window, or the context comes back with none and the
            // clear part is opaque whatever the window says.
            if (spec.transparent) SDL_GL_SetAttribute(SDL_GL_ALPHA_SIZE, ALPHA_BITS)
        }
        // Asked for at creation because SDL, and every system under it, decides this then and never again.
        flags = flags or when (spec.surface) {
            WindowSurface.None -> 0L
            WindowSurface.OpenGL -> SDL_WINDOW_OPENGL
            WindowSurface.Vulkan -> SDL_WINDOW_VULKAN
            WindowSurface.Metal -> SDL_WINDOW_METAL
        }
        val pointer = SDL_CreateWindow(spec.title, spec.width, spec.height, flags)
        check(pointer != 0L) { "SDL opened no window: ${SDL_GetError()}" }
        // Where it was asked for, or wherever the system puts windows. Null is not (0, 0): one is "you choose",
        // which is what a first run wants, and the other is the corner of the leftmost screen.
        if (spec.x != null || spec.y != null) {
            SDL_SetWindowPosition(pointer, spec.x ?: SDL_WINDOWPOS_UNDEFINED, spec.y ?: SDL_WINDOWPOS_UNDEFINED)
        }
        if (spec.minWidth > 0 || spec.minHeight > 0) {
            SDL_SetWindowMinimumSize(pointer, spec.minWidth, spec.minHeight)
        }
        val window = SdlWindow(platform, pointer, WindowHandle(SDL_GetWindowID(pointer).toLong()), spec.allows, spec.chrome, declared) { closing ->
            byHandle.remove(closing.handle)
            _all.update { open -> open.filterNot { it === closing } }
        }
        spec.icon?.let(window::icon)
        if (shownWithIcon) SDL_ShowWindow(pointer)
        byHandle[window.handle] = window
        _all.update { it + window }
        log.info("window {} opened, {}x{}, chrome {}", window.handle.id, spec.width, spec.height, spec.chrome)
        if (spec.visibility == WindowVisibility.Fullscreen || spec.visibility == WindowVisibility.Minimized) {
            window.show(spec.visibility)
        }
        return window
    }
}

/**
 * What the platform said about this window, folded into the state its holder watches. No event carries the [density], so
 * it is asked again with the two that can change it.
 */
internal fun MutableStateFlow<WindowState>.took(event: PlatformEvent, density: () -> Float) {
    update { state ->
        when (event) {
            is PlatformEvent.Resized -> state.copy(width = event.width, height = event.height, density = density())
            is PlatformEvent.Moved -> state.copy(x = event.x, y = event.y)
            is PlatformEvent.FocusChanged -> state.copy(focused = event.focused)
            is PlatformEvent.StateChanged -> state.copy(visibility = event.state)
            is PlatformEvent.VisibleChanged -> state.copy(visible = event.visible)
            is PlatformEvent.DisplayChanged -> state.copy(display = event.display)
            // Zero or less is the system not having said, never an answer, so what was known is kept. Written in as
            // it came, one such report left the state saying the window drew no pixels per logical unit, and
            // everything that divides by it then divides by zero.
            is PlatformEvent.ScaleChanged -> if (event.scale > 0f) state.copy(scale = event.scale, density = density()) else state
            else -> state
        }
    }
}

/** How many bits of alpha a transparent GL window asks for. Eight, which is what every stack here draws with. */
private const val ALPHA_BITS = 8

/** How many bits of stencil a GL window asks for, which is what whatever draws into it clips with. */
private const val STENCIL_BITS = 8
