package dev.hivens.textinput.api

import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.WindowHandle

/**
 * Turning the system's text entry on and off for a window, and telling it where the caret is.
 *
 * This is the other half of what the platform already reports. The pump says what was typed, as committed text and as
 * text an input method is still composing; this says whether anything wants typing at all, and where it is happening,
 * so an input method can put its candidate list beside the caret rather than in a corner.
 *
 * It is a contract of its own rather than part of the platform's, because the two answer to different things. The
 * pump reports whatever the windowing system hands it and is told nothing; this is driven by whatever draws, which is
 * the only thing that knows a text field has the focus. Keeping them apart is also what lets an interface that never
 * takes typing leave this out of an assembly entirely.
 *
 * Every call belongs on the platform's thread, like everything else that touches a window.
 */
interface TextInput {

    /**
     * Says that [window] wants typing, with the caret at [caret].
     *
     * Called again with another [caret] to move it, which is the ordinary case: a caret moves with every character.
     * Starting a window that is already started only moves the caret, because tearing an input method session down and
     * putting it back would drop whatever the person was in the middle of composing.
     */
    fun start(window: WindowHandle, caret: CaretArea)

    /**
     * Says that [window] wants no more typing.
     *
     * Harmless on a window that was never started, so a caller that lost track of which windows it told what does not
     * have to find out before it can stop.
     */
    fun stop(window: WindowHandle)
}
