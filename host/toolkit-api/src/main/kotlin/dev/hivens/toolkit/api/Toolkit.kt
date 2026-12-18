package dev.hivens.toolkit.api

import dev.hivens.draw.api.DrawTarget
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.window.api.Window
import kotlinx.coroutines.flow.StateFlow

/**
 * How the launcher draws at all: the stack that turns a window, somewhere to draw and a stream of events into a
 * running interface.
 *
 * This is the one contract in the host layer written because what answers it is meant to be CHANGED. The others exist
 * because a windowing system allows one owner, or because a GPU is reached differently per platform. This one exists
 * because a second interface here is a second UI framework, not a second way of driving the first: the pixel interface
 * draws itself by hand onto a canvas and wants the tree above it mostly for input and lifecycle.
 *
 * [C] is what the stack is given to draw, in that stack's OWN language. It is a type parameter rather than a named
 * type on purpose: naming it would name a graphics stack in the one contract whose whole point is that the stack can
 * be swapped. A provider declares what it takes, so a mismatch is a compile error at the one place the two are paired
 * rather than a cast that fails at the first frame.
 */
interface Toolkit<C : Any> {

    /**
     * Runs [content] in [window], drawing through [target].
     *
     * On the platform's thread, like everything that touches a window. The target is NOT this toolkit's to close:
     * whoever made it closes it, after the root is closed.
     */
    fun open(window: Window, target: DrawTarget, content: C): ToolkitRoot
}

/**
 * One running interface: the root of what is drawn in one window.
 *
 * It takes the platform's events rather than a vocabulary of its own. A toolkit is not another event system, and a
 * second translation between the pump and the tree would be a second place for a press to go missing.
 */
interface ToolkitRoot {

    /**
     * Takes one event from the pump. Called on the platform's thread, in the order events happened.
     *
     * An event this root has no use for is ignored rather than refused: the pump reports everything about every
     * window, and the caller already filtered by window.
     */
    fun deliver(event: PlatformEvent)

    /**
     * Draws one frame, at [nanos] on the loop's clock, through the target this root was opened with.
     *
     * Called only for the frames the loop decided to draw, which is not every pass of the pump. A root asks for one
     * through [dev.hivens.platform.api.Platform.invalidate] when its own state changed, and draws nothing otherwise.
     */
    fun draw(nanos: Long)

    /**
     * Where in the window the interface wants typing, or null where it wants none.
     *
     * The toolkit is the only thing that knows a text field has the focus, and it is the wrong thing to act on it: an
     * input method is started by the windowing system, which is another provider's business. So this reports, and
     * something else reads it and tells the system where to put an input method's candidates.
     */
    val caret: StateFlow<CaretArea?>

    /**
     * Whether the interface takes a press at [x], [y], in the window's own pixels: a button is drawn there, a field, a
     * slider, anything that answers a press of its own.
     *
     * Asked by whatever tells the windowing system where the window's own frame is, before a press reaches the
     * interface. Where something is drawn over that frame, the frame must not be dragged by, or the window manager
     * takes the press and the thing on top can never be pressed. Only the toolkit knows what lies on top at a point,
     * whichever layer or module drew it, so the question is asked here rather than everything drawn over the frame
     * having to say so itself.
     *
     * On the platform's thread, and possibly at every move of the pointer, so a root answers from what it already
     * knows rather than walking its tree each time. False by default: nothing is known to take the press, which is
     * how a toolkit written before this answered.
     */
    fun takesPress(x: Float, y: Float): Boolean = false

    /** Lets go of the interface. Nothing is drawn or delivered afterwards. Does not close the target. */
    fun close()
}
