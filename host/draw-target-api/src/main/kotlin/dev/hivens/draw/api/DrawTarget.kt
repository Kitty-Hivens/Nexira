package dev.hivens.draw.api

import org.jetbrains.skia.Canvas
import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Somewhere to draw a window's next frame, and the showing of it when the frame is done.
 *
 * What is behind it is the provider's business: a GL context on the desktop, Metal on macOS, whatever a platform
 * offers. What it hands out is a canvas, because the launcher draws with Skia everywhere, Compose included.
 *
 * **Skia is in this contract on purpose, and it is not the exception the platform's rule forbids.** That rule is
 * about a PROVIDER's library: SDL, LWJGL, AWT, each one windowing system's way of doing a thing that another system
 * does differently, which has no business in a vocabulary every provider has to read. Skia is not that. It is the
 * medium everything here is drawn in, the way coroutines are the medium everything waits in, and a contract for
 * drawing that would not name what is drawn into could only hand back a number and hope.
 */
interface DrawTarget {

    /** The size the target draws at, in pixels, which follows the window it belongs to. */
    val width: Int
    val height: Int

    /**
     * Draws one frame: makes the target current, hands [block] a canvas the size of the target, and shows the
     * result. The canvas belongs to the frame and must not be kept.
     *
     * Called on the platform's thread. A graphics context belongs to one thread and the platform's is the one the
     * window was made on.
     */
    fun frame(block: (Canvas) -> Unit)

    /**
     * Says the window is a different size now, so the target can make its surface again. Cheap to call with the
     * size it already has, which is what makes it safe to call from a resize that reports the same numbers twice.
     */
    fun resize(width: Int, height: Int)

    /** Lets go of the context and the surface. The target draws nothing afterwards. */
    fun close()
}

/** Makes drawing targets for windows. One provider per way of talking to a GPU. */
interface DrawTargets {
    /**
     * A target for the window [handle] names, at [width] by [height] pixels.
     *
     * Takes the handle rather than a window, so this contract does not depend on the window's: a target is made for
     * something the windowing system knows by that name, and what else that thing can do is not its business.
     */
    fun open(handle: Long, width: Int, height: Int): DrawTarget

    /** What this draws with, which a window has to be opened for: no system lets that be changed afterwards. */
    val drawsWith: DrawsWith get() = DrawsWith.Processor

    /**
     * Whether this machine can be drawn on this way at all. Asked before a window is opened, on the platform's thread.
     *
     * Where asking can itself bring the process down, [attempt] names a file that says so to the next start: written
     * before the question and deleted after it.
     */
    fun usable(attempt: Path? = null): Boolean = true

    companion object {

        /**
         * The best way to draw on this machine among those the assembly brought, found on the class path.
         *
         * More than one may be there, which is what sets this contract apart from the others: a way through the GPU,
         * and one that draws with the processor for a machine whose GPU cannot be reached. Each says for itself
         * whether it can be used here, and the processor is asked last. Not kept: whoever asks holds the answer.
         *
         * Asked once the windowing system is up, on its thread. It throws where nothing can draw.
         */
        fun found(attempt: Path? = null): DrawTargets =
            ServiceLoader.load(DrawTargets::class.java, DrawTargets::class.java.classLoader)
                .sortedBy { it.drawsWith == DrawsWith.Processor }
                .firstOrNull { it.usable(attempt) }
                ?: error("Nothing answers nexira.draw on this machine: the assembly brought no way to draw that works here")
    }
}

/** What a drawing target draws with, and so what a window is opened for. */
enum class DrawsWith { Processor, OpenGL, Vulkan, Metal }
