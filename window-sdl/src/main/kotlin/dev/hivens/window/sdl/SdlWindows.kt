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
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetAttribute
import org.lwjgl.sdl.SDLVideo.SDL_GL_ALPHA_SIZE
import org.slf4j.LoggerFactory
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
class SdlWindows(private val platform: Platform) : Windows {

    private val log = LoggerFactory.getLogger(SdlWindows::class.java)

    private val byHandle = ConcurrentHashMap<WindowHandle, SdlWindow>()
    private val _all = MutableStateFlow<List<Window>>(emptyList())

    override val all: StateFlow<List<Window>> = _all.asStateFlow()

    init {
        platform.listen { event -> event.window?.let { byHandle[it]?.took(event) } }
    }

    /**
     * Opens a window. On the platform's thread, because that is where a windowing system allows it and because the
     * caller is handed the window back at once: hopping and waiting here would deadlock a caller already on it.
     */
    override fun open(spec: WindowSpec): Window {
        check(platform.onMain()) { "a window is opened on the platform's thread, see Platform.main" }
        var flags = SDL_WINDOW_HIGH_PIXEL_DENSITY
        if (spec.allows.resizable) flags = flags or SDL_WINDOW_RESIZABLE
        if (spec.chrome == WindowChrome.None) flags = flags or SDL_WINDOW_BORDERLESS
        if (spec.visibility == WindowVisibility.Maximized) flags = flags or SDL_WINDOW_MAXIMIZED
        // Opened already put away, rather than shown and hidden a moment later, which would flash. SDL draws a
        // window as soon as it is made unless it is told this at creation.
        if (!spec.visible) flags = flags or SDL_WINDOW_HIDDEN
        // Asked at creation, like the surface, because no windowing system adds it afterwards. On a GL window the
        // alpha has to be asked for separately, or the context comes back with none and the clear part is opaque
        // whatever the window says.
        if (spec.transparent) {
            flags = flags or SDL_WINDOW_TRANSPARENT
            if (spec.surface == WindowSurface.OpenGL) SDL_GL_SetAttribute(SDL_GL_ALPHA_SIZE, ALPHA_BITS)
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
        val window = SdlWindow(platform, pointer, WindowHandle(SDL_GetWindowID(pointer).toLong()), spec.allows) { closing ->
            byHandle.remove(closing.handle)
            _all.update { open -> open.filterNot { it === closing } }
        }
        spec.icon?.let(window::icon)
        byHandle[window.handle] = window
        _all.update { it + window }
        log.info("window {} opened, {}x{}, chrome {}", window.handle.id, spec.width, spec.height, spec.chrome)
        if (spec.visibility == WindowVisibility.Fullscreen || spec.visibility == WindowVisibility.Minimized) {
            window.show(spec.visibility)
        }
        return window
    }
}

/** What the platform said about this window, folded into the state its holder watches. */
internal fun MutableStateFlow<WindowState>.took(event: PlatformEvent) {
    update { state ->
        when (event) {
            is PlatformEvent.Resized -> state.copy(width = event.width, height = event.height)
            is PlatformEvent.Moved -> state.copy(x = event.x, y = event.y)
            is PlatformEvent.FocusChanged -> state.copy(focused = event.focused)
            is PlatformEvent.StateChanged -> state.copy(visibility = event.state)
            is PlatformEvent.VisibleChanged -> state.copy(visible = event.visible)
            is PlatformEvent.DisplayChanged -> state.copy(display = event.display)
            is PlatformEvent.ScaleChanged -> state.copy(scale = event.scale)
            else -> state
        }
    }
}

/** How many bits of alpha a transparent GL window asks for. Eight, which is what every stack here draws with. */
private const val ALPHA_BITS = 8
