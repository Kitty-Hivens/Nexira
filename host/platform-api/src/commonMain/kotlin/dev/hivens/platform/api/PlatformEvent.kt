package dev.hivens.platform.api

/**
 * Which window an event is about. Opaque: it is whatever the provider counts windows by, and nothing reads it apart
 * from comparing it with another.
 */
@JvmInline
value class WindowHandle(val id: Long)

/** Which pointer button, by the names a person uses rather than the numbers a system does. */
enum class PointerButton { Primary, Secondary, Middle, Back, Forward }

/** What is held down while something else happens. */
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
 * Something the windowing system reported, in the vocabulary of this launcher rather than of the system underneath.
 *
 * No type here comes from SDL or from any other provider's library, deliberately. A provider may use whatever library
 * it likes inside itself, and the moment one of those types appears in this file every other provider has to compile
 * against that library to read an event, and the split into providers is a split in name only. That is the mistake
 * the launcher's own module system made with its engine id, where depending on one name handed a module thirty-eight
 * concrete classes of the engine. That id is gone, and the services behind it are offered outright until the domains
 * they belong to have APIs of their own.
 */
sealed interface PlatformEvent {

    /** Which window this is about, or null for what the whole process is told. */
    val window: WindowHandle?

    /** The person asked the whole application to close, through the dock, the session or a shortcut the system owns. */
    data object QuitRequested : PlatformEvent {
        override val window: WindowHandle? get() = null
    }

    /** The displays changed: one arrived, left, moved or changed its scale or refresh rate. */
    data object DisplaysChanged : PlatformEvent {
        override val window: WindowHandle? get() = null
    }

    /** The person asked this window to close. Nothing closes until something decides to. */
    data class CloseRequested(override val window: WindowHandle) : PlatformEvent

    /** The window is a different size in pixels. [width] and [height] are pixels, not the system's logical units. */
    data class Resized(override val window: WindowHandle, val width: Int, val height: Int) : PlatformEvent

    /** The window moved, in the desktop's coordinates. */
    data class Moved(override val window: WindowHandle, val x: Int, val y: Int) : PlatformEvent

    /** The window took or lost the keyboard. */
    data class FocusChanged(override val window: WindowHandle, val focused: Boolean) : PlatformEvent

    /** The window was minimised, maximised or put back. */
    data class StateChanged(override val window: WindowHandle, val state: WindowVisibility) : PlatformEvent

    /**
     * The window is drawn on the desktop now, or is not.
     *
     * Apart from [StateChanged] because it is a different question, which [WindowVisibility] says in its own words: a
     * window hidden to a tray icon is not minimised, and when it comes back it comes back the way it stood. Folding
     * the two together would lose that: a launcher put away while maximised would return as a window.
     */
    data class VisibleChanged(override val window: WindowHandle, val visible: Boolean) : PlatformEvent

    /**
     * The window is on another screen now, named by the [Display.id] it moved to.
     *
     * Reported rather than worked out from [Moved], because the windowing system already knows and whoever asked
     * would have to guess at it from the window's corner against every screen's bounds. What it is wanted for: a
     * smallest size that has to fit the screen the window is actually on, and anything placed where the window is.
     */
    data class DisplayChanged(override val window: WindowHandle, val display: Long) : PlatformEvent

    /** How many pixels this window draws per logical unit changed, by moving to another display or by a setting. */
    data class ScaleChanged(override val window: WindowHandle, val scale: Float) : PlatformEvent

    /** The pointer moved to [x], [y] in the window's pixels. */
    data class PointerMoved(override val window: WindowHandle, val x: Float, val y: Float) : PlatformEvent

    /** A pointer button went down or came up at [x], [y] in the window's pixels. */
    data class PointerButtonChanged(
        override val window: WindowHandle,
        val button: PointerButton,
        val down: Boolean,
        val x: Float,
        val y: Float,
        val modifiers: Modifiers = Modifiers.none,
    ) : PlatformEvent

    /** A wheel or a touchpad scrolled. Positive [dy] scrolls the content down, as every system here reports it. */
    data class Scrolled(
        override val window: WindowHandle,
        val dx: Float,
        val dy: Float,
        val x: Float,
        val y: Float,
    ) : PlatformEvent

    /** The pointer came into the window or left it. */
    data class PointerCrossed(override val window: WindowHandle, val inside: Boolean) : PlatformEvent

    /**
     * A key went down or came up. [key] is the physical key in this launcher's own naming, so a layout that moves the
     * letters does not move the shortcuts, and [repeat] says the system is repeating a key already held.
     */
    data class KeyChanged(
        override val window: WindowHandle,
        val key: PlatformKey,
        val down: Boolean,
        val repeat: Boolean = false,
        val modifiers: Modifiers = Modifiers.none,
    ) : PlatformEvent

    /**
     * Text arrived, finished: typed on a keyboard, committed by an input method, or dropped in. Separate from
     * [KeyChanged] because a key is not a letter: one key can produce several letters, and several keys one letter.
     */
    data class TextCommitted(override val window: WindowHandle, val text: String) : PlatformEvent

    /**
     * An input method is composing [text], which is not typed yet and is shown underlined until it is. [caret] is
     * where the caret sits inside it, in characters.
     */
    data class TextComposing(override val window: WindowHandle, val text: String, val caret: Int) : PlatformEvent
}

/**
 * Where in a window text is being entered, in the window's own pixels.
 *
 * Here beside [PlatformEvent.TextCommitted] and [PlatformEvent.TextComposing] rather than with whatever draws, because
 * it is the other half of the same conversation: those say what was typed, this says where. Two contracts need it and
 * neither owns it, the one that draws because it alone knows a text field has the focus, and the one that turns typing
 * on because it has to tell the system where to put an input method's candidates.
 */
data class CaretArea(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * How a window stands on the desktop, which is not the same as whether it is drawn.
 *
 * Whether it is drawn at all is [PlatformEvent.VisibleChanged] and the window's own `visible`. The two are apart on
 * purpose: a window put away to a tray icon is not minimised, and it comes back standing the way it stood.
 */
enum class WindowVisibility { Normal, Minimized, Maximized, Fullscreen }

/**
 * A key by where it sits, not by what it prints.
 *
 * Deliberately small: these are the keys the launcher acts on, and text comes through [PlatformEvent.TextCommitted]
 * instead. A key a provider has no name for is [Unknown], which nothing acts on, rather than a number nobody can read.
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
 * One screen the windowing system knows about.
 *
 * [bounds] is the whole screen in the desktop's coordinates, which run across every screen there is, and [workArea]
 * is what is left of it once the desktop's own panels and bars are taken out. The two differ on every desktop with a
 * taskbar, and a window opened at [bounds] there is a window sitting under the panel.
 *
 * [scale] is what the DESKTOP says it scales this screen's contents by, and it is not a conversion anybody should
 * reach for. Measured on Wayland at double scale: the system answered 1, because there a scale belongs to a surface
 * and not to a screen, and no client is told one for the screen at all. The number that does convert is the window's
 * own, [dev.hivens.window.api.WindowState.scale], which is the screen's scale as that window actually draws at.
 *
 * [bounds] and [workArea] are therefore in the desktop's own units throughout, and nothing here is in pixels. A
 * window's frame is compared against these, and a frame is in that same space, so the comparison needs no scale.
 */
data class Display(
    val id: Long,
    val name: String,
    val bounds: ScreenRect,
    val workArea: ScreenRect,
    val scale: Float = 1f,
    /**
     * How many pixels this screen holds for one unit of [bounds], as the system reports it for the mode the screen is
     * in now. 1 where it says nothing, which is every ordinary screen.
     *
     * A different question from [scale], and the two disagree on purpose. That one is what the desktop says it scales
     * CONTENT by, which is a choice about reading comfort and is answered per surface on some systems. This one is how
     * many pixels the screen physically has, which is a fact about the panel. The only honest use of it is sizing
     * something that will be drawn at the screen's full resolution, a wallpaper or a readout of what the screen is.
     *
     * Nothing about a window is worked out from this. A window's own pixels per unit is
     * [dev.hivens.window.api.WindowState.scale], which is what that window actually draws at.
     */
    val pixelDensity: Float = 1f,
    /**
     * How many times a second the screen shows a new picture, or 0 where the system does not say.
     *
     * The one honest cap on how often there is any point drawing. Without it a loop that draws whenever something
     * changed draws as fast as the machine allows, which on an interface with anything moving in it is a whole core
     * spent on frames nobody ever sees.
     */
    val refreshHz: Float = 0f,
    /** Whether the desktop calls this one the main screen, which is where a window with nowhere else to go opens. */
    val primary: Boolean = false,
)

/** A rectangle of the desktop, in its own coordinates, which may be negative on a screen left of the main one. */
data class ScreenRect(val x: Int, val y: Int, val width: Int, val height: Int)
