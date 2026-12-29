package dev.hivens.textinput.api

import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.WindowHandle
import java.util.ServiceLoader

/**
 * Turns system text entry on and off for a window and tells the input method where the caret is, so it can place its
 * candidates there. The typed text itself arrives as platform events ([dev.hivens.platform.api.PlatformEvent.TextCommitted],
 * [dev.hivens.platform.api.PlatformEvent.TextComposing]).
 *
 * Every call belongs on the platform's thread.
 */
interface TextInput {

    /**
     * Turns text entry on for [window] with the caret at [caret]. On a window already started it only moves the caret,
     * and the text being composed is kept.
     */
    fun start(window: WindowHandle, caret: CaretArea)

    /** Turns text entry off for [window]. Does nothing on a window that was not started. */
    fun stop(window: WindowHandle)

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: TextInput? by lazy {
            ServiceLoader.load(TextInput::class.java, TextInput::class.java.classLoader).firstOrNull()
        }
    }
}
