package dev.hivens.toolkit.api

import dev.hivens.draw.api.DrawTarget
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.window.api.Window
import kotlinx.coroutines.flow.StateFlow

/**
 * The UI framework that runs an interface in a window from a drawing target and the platform's events. Replaceable:
 * another framework is another provider.
 *
 * [C] is the content type of the framework, for example a Compose content wrapper. A type parameter, so this contract
 * names no framework and a mismatch is a compile error.
 */
interface Toolkit<C : Any> {

    /**
     * Runs [content] in [window], drawing through [target]. On the platform's thread. The caller closes [target], after
     * the root.
     */
    fun open(window: Window, target: DrawTarget, content: C): ToolkitRoot
}

/** A running interface in one window. It takes the platform's events directly. */
interface ToolkitRoot {

    /** Delivers one event for this window, on the platform's thread, in order. Unused events are ignored. */
    fun deliver(event: PlatformEvent)

    /**
     * Draws one frame at [nanos] on the loop's clock. Called only for frames the loop draws. The root requests one with
     * [dev.hivens.platform.api.Platform.invalidate] when its state changes.
     */
    fun draw(nanos: Long)

    /**
     * Where the focused text field is, or null when none is focused. Read by whoever starts text input through
     * `TextInput`, which places the input method's candidates.
     */
    val caret: StateFlow<CaretArea?>

    /**
     * True when an element at [x], [y] (window pixels) handles presses itself: a button, a field, a slider. The window's
     * hit test asks this, so a control drawn over a drag region stays clickable. Called on the platform's thread, maybe
     * on every pointer move: answer from known state. False by default.
     */
    fun takesPress(x: Float, y: Float): Boolean = false

    /** Stops the interface. Does not close the drawing target. */
    fun close()
}
