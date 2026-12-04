package dev.hivens.platform.sdl

import dev.hivens.platform.api.Modifiers
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse

/**
 * SDL's own numbers turned into the contract's vocabulary. Pure, so the whole table is held by tests that start no
 * windowing system: the part of this provider most likely to carry a typo is also the part cheapest to check.
 */

/**
 * The key at [keycode], or [PlatformKey.Unknown] for one the contract does not name.
 *
 * SDL3 numbers a printable key by the character it produces unshifted on the layout in use, so `SDLK_A` is `'a'` and
 * `SDLK_1` is `'1'`, while everything else carries a high bit. That means the letters here follow the LAYOUT and not
 * the physical key: on a Cyrillic layout the key where Latin A sits reports the Cyrillic letter, and a shortcut keyed
 * on [PlatformKey.A] would not fire. Taking the physical key instead is the scancode's job and belongs with whatever
 * reads shortcuts, which does not exist yet. Written down rather than silently chosen.
 */
fun platformKey(keycode: Int): PlatformKey = when (keycode) {
    SDLKeycode.SDLK_RETURN, SDLKeycode.SDLK_RETURN2, SDLKeycode.SDLK_KP_ENTER -> PlatformKey.Enter
    SDLKeycode.SDLK_ESCAPE -> PlatformKey.Escape
    SDLKeycode.SDLK_BACKSPACE -> PlatformKey.Backspace
    SDLKeycode.SDLK_DELETE -> PlatformKey.Delete
    SDLKeycode.SDLK_TAB -> PlatformKey.Tab
    SDLKeycode.SDLK_SPACE -> PlatformKey.Space
    SDLKeycode.SDLK_LEFT -> PlatformKey.Left
    SDLKeycode.SDLK_RIGHT -> PlatformKey.Right
    SDLKeycode.SDLK_UP -> PlatformKey.Up
    SDLKeycode.SDLK_DOWN -> PlatformKey.Down
    SDLKeycode.SDLK_HOME -> PlatformKey.Home
    SDLKeycode.SDLK_END -> PlatformKey.End
    SDLKeycode.SDLK_PAGEUP -> PlatformKey.PageUp
    SDLKeycode.SDLK_PAGEDOWN -> PlatformKey.PageDown
    SDLKeycode.SDLK_INSERT -> PlatformKey.Insert
    SDLKeycode.SDLK_MINUS -> PlatformKey.Minus
    SDLKeycode.SDLK_EQUALS -> PlatformKey.Equals
    SDLKeycode.SDLK_LEFTBRACKET -> PlatformKey.LeftBracket
    SDLKeycode.SDLK_RIGHTBRACKET -> PlatformKey.RightBracket
    SDLKeycode.SDLK_BACKSLASH -> PlatformKey.Backslash
    SDLKeycode.SDLK_SEMICOLON -> PlatformKey.Semicolon
    SDLKeycode.SDLK_APOSTROPHE -> PlatformKey.Quote
    SDLKeycode.SDLK_COMMA -> PlatformKey.Comma
    SDLKeycode.SDLK_PERIOD -> PlatformKey.Period
    SDLKeycode.SDLK_SLASH -> PlatformKey.Slash
    SDLKeycode.SDLK_GRAVE -> PlatformKey.Grave
    SDLKeycode.SDLK_CAPSLOCK -> PlatformKey.CapsLock
    SDLKeycode.SDLK_LSHIFT, SDLKeycode.SDLK_RSHIFT -> PlatformKey.Shift
    SDLKeycode.SDLK_LCTRL, SDLKeycode.SDLK_RCTRL -> PlatformKey.Control
    SDLKeycode.SDLK_LALT, SDLKeycode.SDLK_RALT -> PlatformKey.Alt
    SDLKeycode.SDLK_LGUI, SDLKeycode.SDLK_RGUI -> PlatformKey.Meta
    in SDLKeycode.SDLK_A..SDLKeycode.SDLK_Z -> LETTERS[keycode - SDLKeycode.SDLK_A]
    in SDLKeycode.SDLK_0..SDLKeycode.SDLK_9 -> DIGITS[keycode - SDLKeycode.SDLK_0]
    in SDLKeycode.SDLK_F1..SDLKeycode.SDLK_F12 -> FUNCTION_KEYS[keycode - SDLKeycode.SDLK_F1]
    else -> PlatformKey.Unknown
}

/** What SDL says is held down, as the contract says it. [mask] is a keyboard event's `mod`. */
fun modifiersOf(mask: Int): Modifiers = Modifiers(
    shift = mask and SDLKeycode.SDL_KMOD_SHIFT != 0,
    control = mask and SDLKeycode.SDL_KMOD_CTRL != 0,
    alt = mask and SDLKeycode.SDL_KMOD_ALT != 0,
    meta = mask and SDLKeycode.SDL_KMOD_GUI != 0,
)

/** The button SDL numbered, or null for one the contract does not name, which is reported as nothing happening. */
fun pointerButton(button: Int): PointerButton? = when (button) {
    SDLMouse.SDL_BUTTON_LEFT -> PointerButton.Primary
    SDLMouse.SDL_BUTTON_RIGHT -> PointerButton.Secondary
    SDLMouse.SDL_BUTTON_MIDDLE -> PointerButton.Middle
    SDLMouse.SDL_BUTTON_X1 -> PointerButton.Back
    SDLMouse.SDL_BUTTON_X2 -> PointerButton.Forward
    else -> null
}

/** In the order SDL numbers them, which is the alphabet. */
private val LETTERS = arrayOf(
    PlatformKey.A, PlatformKey.B, PlatformKey.C, PlatformKey.D, PlatformKey.E, PlatformKey.F, PlatformKey.G,
    PlatformKey.H, PlatformKey.I, PlatformKey.J, PlatformKey.K, PlatformKey.L, PlatformKey.M, PlatformKey.N,
    PlatformKey.O, PlatformKey.P, PlatformKey.Q, PlatformKey.R, PlatformKey.S, PlatformKey.T, PlatformKey.U,
    PlatformKey.V, PlatformKey.W, PlatformKey.X, PlatformKey.Y, PlatformKey.Z,
)

/** In the order SDL numbers them, which is zero first, as the characters are. */
private val DIGITS = arrayOf(
    PlatformKey.Digit0, PlatformKey.Digit1, PlatformKey.Digit2, PlatformKey.Digit3, PlatformKey.Digit4,
    PlatformKey.Digit5, PlatformKey.Digit6, PlatformKey.Digit7, PlatformKey.Digit8, PlatformKey.Digit9,
)

private val FUNCTION_KEYS = arrayOf(
    PlatformKey.F1, PlatformKey.F2, PlatformKey.F3, PlatformKey.F4, PlatformKey.F5, PlatformKey.F6,
    PlatformKey.F7, PlatformKey.F8, PlatformKey.F9, PlatformKey.F10, PlatformKey.F11, PlatformKey.F12,
)
