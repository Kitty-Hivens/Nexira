package dev.hivens.draw.gl

import dev.hivens.draw.api.DrawTarget
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.api.DrawsWith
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
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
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
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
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

    /** What the last start found of this machine, from [usable] until the first window is drawn on. */
    private var kept: KeptYes? = null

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
        try {
            // Skia faults over a context that is not current, which nothing can catch. See [ask].
            check(SDL_GL_MakeCurrent(pointer, context)) { "the GL context would not be made current: ${SDL_GetError()}" }
            val driver = driverInUse()
            kept?.let { yes ->
                // The answer was another driver's, so Skia is not handed this context before the question is asked anew.
                if (yes.driver != null && yes.driver != driver) {
                    check(usable(yes.attempt)) { "this machine's OpenGL is another one than at the last start and would not do" }
                    check(SDL_GL_MakeCurrent(pointer, context)) { "the GL context would not be made current again: ${SDL_GetError()}" }
                }
            }
            // No waiting for the display: the frame loop decides when to draw, and a swap that blocks would hold the
            // one thread every window shares.
            SDL_GL_SetSwapInterval(0)
            val target = GlDrawTarget(pointer, context, width, height)
            driver?.let { kept?.write(it) }
            kept = null
            log.info("GL context on window {}, {}x{}", handle, width, height)
            return target
        } catch (refused: Throwable) {
            SDL_GL_DestroyContext(context)
            throw refused
        }
    }

    override val drawsWith: DrawsWith get() = DrawsWith.OpenGL

    /**
     * Asks once per driver and not once per start: the question takes a process of its own and half a second. A yes is
     * kept beside [attempt] with the driver it was given on, taken away here and written back once a window is drawn on,
     * so a start that ends in between leaves none and the next one asks.
     */
    override fun usable(attempt: Path?): Boolean {
        val yes = attempt?.let { KeptYes.take(it) }
        val usable = if (yes?.driver != null && blindDriver() == null) true else Companion.usable(attempt)
        kept = yes?.takeIf { usable }
        return usable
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
         *
         * Asking can KILL a process rather than fail it. Measured on Fedora under a virtual X server and
         * reproduced here: the launcher dies with a fault inside Skia's own assembly of its interface, on a
         * context that answers every question of its own soundly, so there is nothing of the system's to test for
         * beforehand. A fault is not something a catch can see, which means the whole point of drawing with the
         * processor instead was lost on exactly the machines it was written for.
         *
         * So it is asked in a child, see [GlProbe], where a death is an exit code. [attempt] is the belt under
         * that: a file written before the question is asked here and deleted once it is answered, so that where no
         * child could be started at all and asking here killed the launcher, the next start takes the answer as no
         * rather than dying the same way again.
         */
        fun usable(attempt: Path? = null): Boolean {
            // The driver first, because a driver that shows nothing settles the question outright and nothing
            // further needs to be asked, a child process least of all.
            //
            // This check used to sit inside [ask], which is the one path that never reaches it on a real start: the
            // child answers first and the parent returns that answer, and over in the child the video system is not
            // up when the question is put, so the name comes back null and the check passes by its own rule. Both
            // packaged legs of 2.4.11 died on exactly that, saying the GPU could be drawn on under the dummy driver
            // and then failing to open the OpenGL window they had asked for. Here the name is known: the launcher
            // starts the windowing system before it asks this, so the driver has named itself. Null is still the
            // video system not being up, which is the child and nothing else, and there the window below decides.
            blindDriver()?.let { driver ->
                log.info("no GPU drawing: the {} video driver shows nothing, so there is no window to put OpenGL in", driver)
                return false
            }
            // Asked over there first, where a fault is an exit code rather than the end of the launcher. Only where
            // no child could be started at all does it fall through to asking here, under the marker below.
            GlProbe.askElsewhere()?.let {
                log.info(if (it) "the GPU can be drawn on" else "no GPU drawing: this machine's OpenGL would not do")
                return it
            }
            if (attempt != null && Files.exists(attempt)) {
                log.warn("no GPU drawing: asking this machine's OpenGL killed the last start, so it is not asked again")
                return false
            }
            attempt?.let { val _ = runCatching { Files.createDirectories(it.parent); Files.writeString(it, "asking") } }
            try {
                return ask()
            } finally {
                attempt?.let { val _ = runCatching { Files.deleteIfExists(it) } }
            }
        }

        /** Video drivers that present nothing, so no window of theirs can carry OpenGL. */
        private val BLIND_DRIVERS = setOf("dummy", "offscreen")

        /**
         * The video driver in use where it shows nothing, null where it shows something or has not named itself.
         *
         * A driver that presents nothing has no window to put OpenGL in, and SDL says so only once the real window
         * is asked for, which is after the launcher has committed to the kind of surface every window of the run
         * carries. Linux reached the same answer by accident, its own probe failing for reasons of its own, so the
         * platforms now agree for one stated reason.
         */
        private fun blindDriver(): String? =
            runCatching { SDL_GetCurrentVideoDriver() }.getOrNull()?.takeIf { it.lowercase() in BLIND_DRIVERS }

        private fun ask(): Boolean {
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
                    // Checked, and that is the whole of this fix. Skia reads the version and the extension list the
                    // moment it is handed a context, through the loader below, and where no context is current those
                    // come back as nothing and Skia walks straight into it. That is a CRASH and not a refusal, so the
                    // runCatching under this cannot save it: the process is gone before anything is thrown. Seen on
                    // Fedora under a virtual X server and reproduced here: the window is made hidden, and a hidden
                    // window on X11 is not mapped, which is a drawable a GLX context cannot be made current on.
                    if (!SDL_GL_MakeCurrent(window, context)) {
                        log.info("no GPU drawing: the context would not be made current ({})", SDL_GetError())
                        return false
                    }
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
        try {
            remake()
        } catch (refused: Throwable) {
            // While the context is still there to delete from. Whoever made the context lets go of it.
            renderTarget?.close()
            skia.close()
            throw refused
        }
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

/**
 * A yes to whether the GPU can be drawn on, kept in a file beside [attempt] by the [driver] it was given on. Null where
 * none was kept.
 */
internal class KeptYes private constructor(val attempt: Path, val driver: String?) {

    fun write(driver: String) {
        val _ = runCatching {
            Files.createDirectories(attempt.parent)
            Files.writeString(fileBeside(attempt), driver)
        }
    }

    companion object {
        /** What was kept beside [attempt], which is no longer there after this. */
        fun take(attempt: Path): KeptYes {
            val file = fileBeside(attempt)
            val driver = runCatching { Files.readString(file) }.getOrNull()?.takeIf { it.isNotBlank() }
            // One that cannot be taken away would outlive the crash it led to.
            val gone = runCatching { Files.deleteIfExists(file) }.isSuccess
            return KeptYes(attempt, driver.takeIf { gone })
        }

        private fun fileBeside(attempt: Path): Path = attempt.resolveSibling("gl-probe.yes")
    }
}

/** The driver behind the current context, the windowing system and the copy of Skia, or null where it does not name itself. */
private fun driverInUse(): String? = runCatching {
    val getString = Linker.nativeLinker().downcallHandle(
        MemorySegment.ofAddress(SDL_GL_GetProcAddress("glGetString")),
        FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_INT),
    )
    val named = listOf(GL_VENDOR, GL_RENDERER, GL_VERSION).map { name ->
        val said = getString.invokeWithArguments(name) as MemorySegment
        check(said.address() != 0L) { "no name" }
        said.reinterpret(MAX_DRIVER_NAME).getString(0)
    }
    val skia = System.getProperty("java.class.path").split(File.pathSeparator).map { it.substringAfterLast(File.separatorChar) }.filter { "skiko" in it }
    (named + SDL_GetCurrentVideoDriver().orEmpty() + skia).joinToString("\n")
}.getOrNull()

private const val GL_VENDOR = 0x1F00
private const val GL_RENDERER = 0x1F01
private const val GL_VERSION = 0x1F02
private const val MAX_DRIVER_NAME = 1024L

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
