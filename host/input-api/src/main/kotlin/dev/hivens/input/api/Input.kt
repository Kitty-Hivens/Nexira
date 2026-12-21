package dev.hivens.input.api

import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import dev.hivens.platform.api.WindowHandle
import java.util.ServiceLoader

/**
 * The current state of keyboard and pointer, and pointer control. Platform events report changes. This answers what
 * is held now, so a caller does not track key state itself.
 *
 * Every call belongs on the platform's thread.
 */
interface Input {

    /** True when [key] is held now. [PlatformKey.Unknown] is never down. */
    fun isDown(key: PlatformKey): Boolean

    /** All keys held now. */
    fun keysDown(): Set<PlatformKey>

    /** The pointer position and pressed buttons, in [window] pixels. */
    fun pointer(window: WindowHandle): Pointer

    /** Moves the pointer to [x], [y] in [window] pixels. Most systems refuse while the window is not focused. */
    fun warp(window: WindowHandle, x: Float, y: Float)

    /**
     * Captures or releases the pointer for [window]. While captured, the pointer is hidden and fixed, and motion is
     * reported as relative movement, so it never stops at a screen edge. On release it returns to where it was.
     */
    fun capture(window: WindowHandle, captured: Boolean)

    fun captured(window: WindowHandle): Boolean

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Input? by lazy {
            ServiceLoader.load(Input::class.java, Input::class.java.classLoader).firstOrNull()
        }
    }
}

/** Pointer position and pressed buttons at the moment of the call. */
data class Pointer(val x: Float, val y: Float, val buttons: Set<PointerButton>)
