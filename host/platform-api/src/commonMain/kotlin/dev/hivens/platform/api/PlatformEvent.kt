package dev.hivens.platform.api

/** Identifies a window. Opaque: only compare it. */
@JvmInline
value class WindowHandle(val id: Long)

enum class PointerButton { Primary, Secondary, Middle, Back, Forward }

/** Modifier keys held during an event. */
data class Modifiers(
    val shift: Boolean = false,
    val control: Boolean = false,
    val alt: Boolean = false,
    /** Command on macOS, the Windows key elsewhere. */
    val meta: Boolean = false,
) {
    companion object {
        val none: Modifiers = Modifiers()
    }
}

/**
 * An event from the windowing system.
 *
 * No type here comes from a provider's library (SDL, LWJGL, AWT, Compose), so every provider can read every event.
 * `PlatformContractTest` fails on one.
 */
sealed interface PlatformEvent {

    /** The window the event is about, or null for an event for the whole process. */
    val window: WindowHandle?

    /** The user asked the application to quit, through the dock, the session or a system shortcut. */
    data object QuitRequested : PlatformEvent {
        override val window: WindowHandle? get() = null
    }

    /** A display was added, removed or moved, or changed its scale or refresh rate. */
    data object DisplaysChanged : PlatformEvent {
        override val window: WindowHandle? get() = null
    }

    /** The user asked to close this window. Nothing closes until the application decides to. */
    data class CloseRequested(override val window: WindowHandle) : PlatformEvent

    /** New window size, in pixels. */
    data class Resized(override val window: WindowHandle, val width: Int, val height: Int) : PlatformEvent

    /** New window position, in desktop coordinates. */
    data class Moved(override val window: WindowHandle, val x: Int, val y: Int) : PlatformEvent

    /** The window gained or lost keyboard focus. */
    data class FocusChanged(override val window: WindowHandle, val focused: Boolean) : PlatformEvent

    /** The window was minimized, maximized, made fullscreen or restored. */
    data class StateChanged(override val window: WindowHandle, val state: WindowVisibility) : PlatformEvent

    /**
     * The window was shown or hidden. Separate from [StateChanged]: a window hidden to the tray is not minimized, and
     * it returns in the state it had.
     */
    data class VisibleChanged(override val window: WindowHandle, val visible: Boolean) : PlatformEvent

    /** The window moved to the display [display], a [Display.id]. */
    data class DisplayChanged(override val window: WindowHandle, val display: Long) : PlatformEvent

    /** How large the window's content is drawn changed, after a move to another display or a settings change. */
    data class ScaleChanged(override val window: WindowHandle, val scale: Float) : PlatformEvent

    /** Pointer position, in window pixels. */
    data class PointerMoved(override val window: WindowHandle, val x: Float, val y: Float) : PlatformEvent

    /** A pointer button was pressed or released at [x], [y], in window pixels. */
    data class PointerButtonChanged(
        override val window: WindowHandle,
        val button: PointerButton,
        val down: Boolean,
        val x: Float,
        val y: Float,
        val modifiers: Modifiers = Modifiers.none,
    ) : PlatformEvent

    /** Wheel or touchpad scroll. Positive [dy] scrolls the content down. [x], [y] is the pointer, in window pixels. */
    data class Scrolled(
        override val window: WindowHandle,
        val dx: Float,
        val dy: Float,
        val x: Float,
        val y: Float,
    ) : PlatformEvent

    /** The pointer entered or left the window. */
    data class PointerCrossed(override val window: WindowHandle, val inside: Boolean) : PlatformEvent

    /**
     * A key was pressed or released. [key] is the physical key, independent of the keyboard layout. [repeat] is true
     * for the repeat of a held key.
     */
    data class KeyChanged(
        override val window: WindowHandle,
        val key: PlatformKey,
        val down: Boolean,
        val repeat: Boolean = false,
        val modifiers: Modifiers = Modifiers.none,
    ) : PlatformEvent

    /**
     * Final text: typed, committed by an input method, or dropped. Separate from [KeyChanged]: one key can produce
     * several characters, and several keys one.
     */
    data class TextCommitted(override val window: WindowHandle, val text: String) : PlatformEvent

    /** Text an input method is composing and has not committed yet. [caret] is the caret in it, in characters. */
    data class TextComposing(override val window: WindowHandle, val text: String, val caret: Int) : PlatformEvent
}

/**
 * Where text is being entered in a window, in window pixels. The toolkit reports it, and the text input provider uses
 * it to place the input method's candidates.
 */
data class CaretArea(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * How a window stands on the desktop. Whether it is shown at all is separate, see [PlatformEvent.VisibleChanged]: a
 * window hidden to the tray is not minimized.
 */
enum class WindowVisibility { Normal, Minimized, Maximized, Fullscreen }

/**
 * A physical key, by position. Only the keys the launcher acts on: text arrives as [PlatformEvent.TextCommitted]. A key
 * with no name here is [Unknown].
 */
enum class PlatformKey {
    Enter, Escape, Backspace, Delete, Tab, Space,
    Left, Right, Up, Down, Home, End, PageUp, PageDown,
    Insert,
    F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12,
    A, B, C, D, E, F, G, H, I, J, K, L, M, N, O, P, Q, R, S, T, U, V, W, X, Y, Z,
    Digit0, Digit1, Digit2, Digit3, Digit4, Digit5, Digit6, Digit7, Digit8, Digit9,
    Minus, Equals, LeftBracket, RightBracket, Backslash, Semicolon, Quote, Comma, Period, Slash, Grave,
    Shift, Control, Alt, Meta, CapsLock,
    Unknown,
}

/**
 * A display. [bounds] and [workArea] are in desktop units, not pixels.
 *
 * - [bounds]: the whole display, in desktop coordinates shared by all displays.
 * - [workArea]: [bounds] without the desktop's panels and bars.
 * - [scale]: the content scale the desktop reports for the display. Not a conversion: on Wayland the scale is per
 *   surface and the display reports 1. Convert with [dev.hivens.window.api.WindowState.density].
 * - [pixelDensity]: physical pixels per unit of [bounds] in the current mode, 1 where not reported. For content drawn
 *   at the display's full resolution, such as a wallpaper. Not for window sizes.
 * - [refreshHz]: refresh rate, 0 where not reported. Drawing more often than this is wasted.
 * - [primary]: the desktop's main display. A window with no other position opens here.
 */
data class Display(
    val id: Long,
    val name: String,
    val bounds: ScreenRect,
    val workArea: ScreenRect,
    val scale: Float = 1f,
    val pixelDensity: Float = 1f,
    val refreshHz: Float = 0f,
    val primary: Boolean = false,
)

/** A rectangle in desktop coordinates. Negative on a display left of or above the main one. */
data class ScreenRect(val x: Int, val y: Int, val width: Int, val height: Int)
