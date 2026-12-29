package dev.hivens.draw.api

import org.jetbrains.skia.Canvas
import java.nio.file.Path
import java.util.ServiceLoader

/**
 * A surface to draw a window's frames on, as a Skia canvas. Behind it is a GL context, Metal or the processor, as the
 * provider chooses.
 *
 * Skia is named here on purpose. The rule against provider libraries in contracts covers windowing libraries (SDL,
 * LWJGL, AWT). Skia is what everything is drawn with, Compose included.
 */
interface DrawTarget {

    /** The drawing size in pixels. It follows the window. */
    val width: Int
    val height: Int

    /**
     * Draws one frame: makes the target current, passes [block] a canvas of the target size, and presents the result.
     * Do not keep the canvas. Call on the platform's thread, which owns the graphics context.
     */
    fun frame(block: (Canvas) -> Unit)

    /** Recreates the surface at a new size. Calling it with the current size does nothing. */
    fun resize(width: Int, height: Int)

    /** Releases the context and the surface. */
    fun close()
}

/** Makes drawing targets. One provider per graphics API, plus one for the processor. */
interface DrawTargets {
    /** A target for the window with [handle], at [width] by [height] pixels. A handle, so this contract needs no window contract. */
    fun open(handle: Long, width: Int, height: Int): DrawTarget

    /** What this provider draws with. The window must be opened for it, see `WindowSurface`. */
    val drawsWith: DrawsWith get() = DrawsWith.Processor

    /**
     * True when this machine can draw this way. Asked before a window opens, on the platform's thread. Where the
     * question can crash the process, [attempt] names a marker file written before it and deleted after it, so the next
     * start knows, and a provider may keep its answer in files beside it.
     */
    fun usable(attempt: Path? = null): Boolean = true

    companion object {

        /**
         * The first usable provider on the class path, GPU ones before the processor. Not cached. Call it on the
         * platform's thread after the windowing system is up. Throws where none is usable.
         */
        fun found(attempt: Path? = null): DrawTargets =
            ServiceLoader.load(DrawTargets::class.java, DrawTargets::class.java.classLoader)
                .sortedBy { it.drawsWith == DrawsWith.Processor }
                .firstOrNull { it.usable(attempt) }
                ?: error("Nothing answers nexira.draw on this machine: the assembly brought no way to draw that works here")

        /**
         * The provider that draws with the processor, for a window refused to the one [found] returned. Null where the
         * assembly brought none.
         */
        fun processor(): DrawTargets? =
            ServiceLoader.load(DrawTargets::class.java, DrawTargets::class.java.classLoader)
                .firstOrNull { it.drawsWith == DrawsWith.Processor && it.usable() }
    }
}

/** What a drawing target draws with. */
enum class DrawsWith { Processor, OpenGL, Vulkan, Metal }
