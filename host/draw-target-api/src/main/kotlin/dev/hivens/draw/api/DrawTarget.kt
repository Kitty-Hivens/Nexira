package dev.hivens.draw.api

import org.jetbrains.skia.Canvas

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
}
