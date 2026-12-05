package dev.hivens.draw.software

import dev.hivens.draw.api.DrawTarget
import dev.hivens.draw.api.DrawTargets
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_ABGR8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_ARGB8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_XBGR8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_XRGB8888
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowSurface
import org.lwjgl.sdl.SDLVideo.SDL_UpdateWindowSurface
import org.lwjgl.system.MemoryUtil
import org.slf4j.LoggerFactory

/**
 * Makes drawing targets that draw with the PROCESSOR, straight into the window's own surface.
 *
 * The floor under the drawing contract, for a machine whose GPU cannot be reached: a desktop with no graphics driver
 * installed, a virtual machine, a remote session. There the system's OpenGL is the one it has shipped for thirty
 * years, far too old for Skia, and a launcher that knew only how to draw through a GPU did not start at all.
 *
 * The window must have been opened asking for NO graphics surface. A window made for OpenGL belongs to that context
 * and the windowing system refuses to hand out its surface, so which of the two is used has to be settled before the
 * window is made. That is the same reason the window contract asks the kind up front, see [dev.hivens.window.api].
 */
class SdlSurfaceDrawTargets : DrawTargets {

    private val log = LoggerFactory.getLogger(SdlSurfaceDrawTargets::class.java)

    override fun open(handle: Long, width: Int, height: Int): DrawTarget {
        // The contract carries the id the windowing system names a window by, and SDL's own calls want a pointer.
        val pointer = SDL_GetWindowFromID(handle.toInt())
        check(pointer != 0L) { "no window numbered $handle: ${SDL_GetError()}" }
        val given = SDL_GetWindowSurface(pointer)
        checkNotNull(given) { "the window gave no surface to draw into: ${SDL_GetError()}" }
        // The pixel layout is read and refused HERE, not at the first frame. A target that opens happily and throws
        // on its first frame is reported to the person as the INTERFACE having crashed: the launcher counts it
        // towards safe mode and puts the same tree back on the same surface it still cannot draw into, so it counts
        // down to the crash dialog while telling them the wrong thing. The format is already in hand at this point.
        val _ = colorTypeOf(given.format())
        log.info("drawing window {} with the processor, {}x{}", handle, width, height)
        return SdlSurfaceTarget(pointer, width, height)
    }
}

/**
 * One window drawn into by hand.
 *
 * Skia draws STRAIGHT into the pixels the windowing system handed over, through a raster surface made over that
 * memory, so a frame is not drawn once and copied again. The surface the system gives is replaced whenever the
 * window changes size, so it is asked for afresh each frame and the Skia surface over it is made again only when the
 * memory it covers has actually moved.
 */
private class SdlSurfaceTarget(
    private val window: Long,
    width: Int,
    height: Int,
) : DrawTarget {

    private val log = LoggerFactory.getLogger(SdlSurfaceTarget::class.java)

    override var width: Int = width
        private set

    override var height: Int = height
        private set

    private var surface: Surface? = null

    /** What the Skia surface was made over, so it is made again only when the system moved the pixels. */
    private var over: Long = 0L
    private var overPitch: Int = 0
    private var overWidth: Int = 0
    private var overHeight: Int = 0

    private var closed = false

    override fun frame(block: (Canvas) -> Unit) {
        if (closed) return
        val given = SDL_GetWindowSurface(window) ?: return
        val pixels = given.pixels() ?: return
        val address = MemoryUtil.memAddress(pixels)
        if (address != over || given.pitch() != overPitch || given.w() != overWidth || given.h() != overHeight) {
            remake(address, given.pitch(), given.w(), given.h(), given.format())
        }
        val canvas = surface?.canvas ?: return
        canvas.clear(0)
        block(canvas)
        // Skia has written into the window's own pixels by now, so showing them is all that is left.
        SDL_UpdateWindowSurface(window)
    }

    /**
     * The system reports a resize before it has made the new surface, so nothing is made here: the next frame asks
     * for the surface, finds it moved, and makes the Skia one over it then.
     */
    override fun resize(width: Int, height: Int) {
        if (closed || width <= 0 || height <= 0) return
        this.width = width
        this.height = height
    }

    override fun close() {
        if (closed) return
        closed = true
        surface?.close()
        surface = null
        over = 0L
        log.info("window {} is no longer drawn by hand", window)
    }

    private fun remake(address: Long, pitch: Int, w: Int, h: Int, format: Int) {
        surface?.close()
        val info = ImageInfo(w, h, colorTypeOf(format), ColorAlphaType.PREMUL)
        surface = Surface.makeRasterDirect(info, address, pitch)
        over = address
        overPitch = pitch
        overWidth = w
        overHeight = h
        width = w
        height = h
    }
}

/**
 * The window's pixel layout in Skia's words.
 *
 * The systems here hand out one of two orders and nothing else, so an unknown one is refused rather than guessed at:
 * guessing swaps red and blue, which looks like a theme gone wrong rather than a format nobody read.
 */
internal fun colorTypeOf(format: Int): ColorType = when (format) {
    // Named for the order of the CHANNELS in the integer, which on every machine the launcher runs on puts the bytes
    // in the opposite order, so ARGB in an integer is B, G, R, A in memory, which is what Skia calls BGRA.
    SDL_PIXELFORMAT_XRGB8888, SDL_PIXELFORMAT_ARGB8888 -> ColorType.BGRA_8888
    SDL_PIXELFORMAT_XBGR8888, SDL_PIXELFORMAT_ABGR8888 -> ColorType.RGBA_8888
    else -> error("the window's surface is in a pixel format this cannot draw into: $format")
}
