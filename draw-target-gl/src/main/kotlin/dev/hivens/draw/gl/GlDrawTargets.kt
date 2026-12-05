package dev.hivens.draw.gl

import dev.hivens.draw.api.DrawTarget
import dev.hivens.draw.api.DrawTargets
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FramebufferFormat
import org.jetbrains.skia.GLAssembledInterface
// An extension on DirectContext's companion, declared apart from the class, so it is imported by name.
import org.jetbrains.skia.makeGLWithInterface
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLVideo.SDL_CreateWindow
import org.lwjgl.sdl.SDLVideo.SDL_DestroyWindow
import org.lwjgl.sdl.SDLVideo.SDL_GL_CreateContext
import org.lwjgl.sdl.SDLVideo.SDL_GL_DestroyContext
import org.lwjgl.sdl.SDLVideo.SDL_GL_GetProcAddress
import org.lwjgl.sdl.SDLVideo.SDL_GL_MakeCurrent
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetAttribute
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetSwapInterval
import org.lwjgl.sdl.SDLVideo.SDL_GL_STENCIL_SIZE
import org.lwjgl.sdl.SDLVideo.SDL_GL_SwapWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_HIDDEN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_OPENGL
import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType

/**
 * Makes drawing targets backed by an OpenGL context on an SDL window.
 *
 * The window has to have been opened asking for an OpenGL surface. Every windowing system decides that when the
 * window is made and none lets it be added later, which is why the window contract asks for the kind of surface up
 * front rather than letting whatever draws sort it out.
 */
class GlDrawTargets : DrawTargets {

    private val log = LoggerFactory.getLogger(GlDrawTargets::class.java)

    override fun open(handle: Long, width: Int, height: Int): DrawTarget {
        // The contract carries the id the windowing system names a window by, which is what the platform marks its
        // events with, and SDL's own calls want a pointer. Each provider turns the one into the other itself: the
        // alternative is a contract that hands out a pointer, and a pointer is one windowing system's private word.
        val pointer = SDL_GetWindowFromID(handle.toInt())
        check(pointer != 0L) { "no window numbered $handle: ${SDL_GetError()}" }
        // The stencil buffer Skia clips and masks with is NOT asked for here, although this is what needs it. Every
        // system under SDL chooses the pixel format when the window is made, so an attribute set afterwards is read
        // by nobody, and the window provider asks for it beside the window it opens. Asked for here it appeared to
        // work only because the probe below had already set it for the process before any real window existed.
        val context = SDL_GL_CreateContext(pointer)
        check(context != 0L) { "no GL context for the window: ${SDL_GetError()}" }
        SDL_GL_MakeCurrent(pointer, context)
        // No waiting for the display: the frame loop decides when to draw, and a swap that blocks would hold the
        // one thread every window shares.
        SDL_GL_SetSwapInterval(0)
        log.info("GL context on window {}, {}x{}", handle, width, height)
        return GlDrawTarget(pointer, context, width, height)
    }

    companion object {

        private val log = LoggerFactory.getLogger(GlDrawTargets::class.java)

        /**
         * Whether this machine can be drawn on through its GPU at all, asked before a window is opened for it.
         *
         * It has to be asked, and it has to be asked FIRST. A window belongs to the kind of surface it was made
         * with and no system lets that be changed afterwards, so by the time a drawing target fails there is a
         * window of the wrong kind already on screen. And failing is not hypothetical: measured on Windows 11 with
         * no graphics driver, the context is created happily, because the system has shipped an OpenGL of its own
         * since the nineties, and Skia then refuses to assemble an interface over something that old. The launcher
         * died on its first window with nothing drawn and nothing said.
         *
         * Asked by making a window nobody sees, taking a context on it and handing that to Skia, which is the whole
         * of what fails. Everything it made is given back before it answers.
         *
         * On the thread that started the windowing system, like everything else that touches a window.
         */
        fun usable(): Boolean {
            // Before the window, because that is when the attribute is read. See the note in [open].
            SDL_GL_SetAttribute(SDL_GL_STENCIL_SIZE, STENCIL_BITS)
            val window = SDL_CreateWindow("", 1, 1, SDL_WINDOW_OPENGL or SDL_WINDOW_HIDDEN)
            if (window == 0L) {
                log.info("no GPU drawing: the system opened no window to try one on ({})", SDL_GetError())
                return false
            }
            try {
                val context = SDL_GL_CreateContext(window)
                if (context == 0L) {
                    log.info("no GPU drawing: the system gave no OpenGL context ({})", SDL_GetError())
                    return false
                }
                try {
                    SDL_GL_MakeCurrent(window, context)
                    return runCatching {
                        DirectContext.makeGLWithInterface(
                            GLAssembledInterface.createFromNativePointers(0L, GL_LOADER.address()),
                        ).close()
                    }.onFailure {
                        log.warn("no GPU drawing: Skia will not work with this system's OpenGL, drawing by hand instead", it)
                    }.isSuccess
                } finally {
                    SDL_GL_DestroyContext(context)
                }
            } finally {
                SDL_DestroyWindow(window)
            }
        }
    }
}

/**
 * One window's GL context with a Skia surface over the framebuffer it already has.
 *
 * Skia reaches GL through SDL's own way of finding the functions, so the same binary works wherever SDL does: the
 * loader is handed over as an upcall, and Skia asks it for each name it needs.
 */
private class GlDrawTarget(
    private val window: Long,
    private val context: Long,
    width: Int,
    height: Int,
) : DrawTarget {

    private val log = LoggerFactory.getLogger(GlDrawTarget::class.java)

    private var skia: DirectContext = DirectContext.makeGLWithInterface(
        GLAssembledInterface.createFromNativePointers(0L, GL_LOADER.address()),
    )
    private var renderTarget: BackendRenderTarget? = null
    private var surface: Surface? = null

    override var width: Int = width
        private set

    override var height: Int = height
        private set

    private var closed = false

    init {
        remake()
    }

    override fun frame(block: (Canvas) -> Unit) {
        if (closed) return
        val canvas = surface?.canvas ?: return
        SDL_GL_MakeCurrent(window, context)
        canvas.clear(0)
        block(canvas)
        skia.flush()
        SDL_GL_SwapWindow(window)
    }

    override fun resize(width: Int, height: Int) {
        if (closed || width <= 0 || height <= 0) return
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        remake()
    }

    override fun close() {
        if (closed) return
        closed = true
        // The context has to be the current one while Skia is taken down. Skia deletes what it made by its GL name,
        // and a name belongs to one context: with a second window open, the last frame left ITS context current, and
        // these deletes would then land on the other window's objects, which share those numbers. What follows is a
        // window drawing rubbish or the driver faulting, in the window that did nothing wrong.
        SDL_GL_MakeCurrent(window, context)
        surface?.close()
        renderTarget?.close()
        skia.close()
        SDL_GL_DestroyContext(context)
        log.info("GL context on window {} let go", window)
    }

    /**
     * Makes the Skia surface over the window's framebuffer again, which is what a resize needs: the surface is tied
     * to a size and drawing into one that no longer matches the window either stretches or clips.
     */
    private fun remake() {
        SDL_GL_MakeCurrent(window, context)
        surface?.close()
        renderTarget?.close()
        // Framebuffer zero is the window's own, which is what SDL swaps. Bottom left, because that is where GL puts
        // the origin and Skia would otherwise draw everything upside down.
        val target = BackendRenderTarget.makeGL(width, height, 0, STENCIL_BITS, 0, FramebufferFormat.GR_GL_RGBA8)
        renderTarget = target
        surface = Surface.makeFromBackendRenderTarget(
            skia,
            target,
            SurfaceOrigin.BOTTOM_LEFT,
            SurfaceColorFormat.RGBA_8888,
            ColorSpace.sRGB,
        ) ?: error("Skia made no surface over the window's framebuffer at ${width}x$height")
    }
}

/** How many bits of stencil Skia is given to clip with. */
private const val STENCIL_BITS = 8

/**
 * What Skia calls to find a GL function, handed SDL's own loader.
 *
 * Skia wants a C function pointer, so one is made out of a static method here and kept for the life of the process:
 * an upcall freed while Skia still holds it is a crash inside the driver.
 */
private object GlProcLoader {
    @JvmStatic
    fun address(context: MemorySegment, name: MemorySegment): MemorySegment =
        MemorySegment.ofAddress(SDL_GL_GetProcAddress(name.reinterpret(MAX_NAME).getString(0)))

    /** Longer than any GL function name, since the segment handed over carries no length of its own. */
    private const val MAX_NAME = 256L
}

private val GL_LOADER: MemorySegment = Linker.nativeLinker().upcallStub(
    MethodHandles.lookup().findStatic(
        GlProcLoader::class.java,
        "address",
        MethodType.methodType(MemorySegment::class.java, MemorySegment::class.java, MemorySegment::class.java),
    ),
    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS),
    Arena.global(),
)
