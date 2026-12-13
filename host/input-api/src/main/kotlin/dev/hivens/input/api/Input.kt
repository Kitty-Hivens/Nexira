package dev.hivens.input.api

import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import dev.hivens.platform.api.WindowHandle
import java.util.ServiceLoader

/**
 * Asking the input devices what they are doing now, and telling the pointer where to be.
 *
 * The other side of what the platform reports. The pump says what HAPPENED, in order, once: a key went down, the
 * pointer moved. This answers what IS, at the moment it is asked, and commands the one device that can be commanded.
 * Neither replaces the other, and the difference decides which to reach for.
 *
 * An event stream alone forces everything that wants a current answer to build one: hold a set of keys, fold every
 * `KeyChanged` into it, and remember to empty it when the window loses the focus, or a key held across that moment
 * stays held forever. Every such copy is the same bug waiting in a different module. A scene that moves while a key
 * is held, which is what the pixel interface is, wants the answer and not the history.
 *
 * Every call belongs on the platform's thread, like everything else that touches a window.
 */
interface Input {

    /** Whether [key] is held down at this moment. A key the launcher does not name is never down. */
    fun isDown(key: PlatformKey): Boolean

    /** Every key held down at this moment, which is what a chord is read from. */
    fun keysDown(): Set<PlatformKey>

    /** Where the pointer is and what is pressed on it, in [window]'s own pixels. */
    fun pointer(window: WindowHandle): Pointer

    /**
     * Puts the pointer at [x], [y] in [window]'s own pixels.
     *
     * The windowing system may refuse, and most refuse while the window has not got the focus, which is the point:
     * moving somebody's pointer from a window they are not looking at is not something to be allowed quietly.
     */
    fun warp(window: WindowHandle, x: Float, y: Float)

    /**
     * Takes the pointer for [window], or gives it back.
     *
     * While it is taken the pointer stops moving on screen and is hidden, and motion is reported as how far it moved
     * rather than where it ended up, so it never reaches an edge and stops. That is what a camera that turns with the
     * mouse needs, and what dragging past the edge of a screen needs. Giving it back puts it where it was taken.
     */
    fun capture(window: WindowHandle, captured: Boolean)

    /** Whether [window] has the pointer taken. */
    fun captured(window: WindowHandle): Boolean

    companion object {

        /**
         * What reads what the person does with a pad or a stick in this build, found on the class path, or null where the assembly brought nothing that does.
         *
         * The contract finds its own provider, the way the platform's and the window's do, so an application names
         * this contract and no provider of it. Null rather than a throw, because this is not something an
         * application cannot run without: an assembly that leaves it out simply does without, which is what every
         * caller of this already has to handle.
         */
        val found: Input? by lazy {
            ServiceLoader.load(Input::class.java, Input::class.java.classLoader).firstOrNull()
        }
    }
}

/** Where the pointer is and what is held on it, at the moment it was asked. */
data class Pointer(val x: Float, val y: Float, val buttons: Set<PointerButton>)
