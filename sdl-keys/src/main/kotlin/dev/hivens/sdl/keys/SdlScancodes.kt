package dev.hivens.sdl.keys

import dev.hivens.platform.api.PlatformKey
import org.lwjgl.sdl.SDLScancode

/**
 * The one table turning SDL's scancodes into this launcher's keys, and back.
 *
 * ## Why a scancode and not a keycode
 *
 * SDL numbers a key two ways. Its KEYCODE is what the key produces on the layout in use, so on a Cyrillic layout the
 * key where Latin A sits reports the Cyrillic letter. Its SCANCODE is where the key physically sits, whatever the
 * layout prints on it. The contract's [PlatformKey] says it is the second kind, in as many words, and the pump used
 * the first: a shortcut keyed on [PlatformKey.A] simply did not fire for anyone typing in Russian, which is most of
 * this launcher's users. Nothing is lost by the change, because what a key PRINTS arrives separately as committed
 * text, which is the only thing that should carry a letter.
 *
 * ## Why a module of its own
 *
 * Two providers need this table and neither may depend on the other: the pump turns a scancode into a key when it
 * reports an event, and whatever answers the input contract turns a key into a scancode to look it up in the state
 * SDL hands out. A copy in each would be two tables that drift in silence, which is the same mistake as a list of
 * test suites kept in two files. So it is a third artifact both depend on, and it is not a provider of anything: it
 * answers no contract, it holds a table.
 *
 * Both directions come from ONE list, so a key cannot be in one and missing from the other.
 */

/** The key at [scancode], or [PlatformKey.Unknown] for one this launcher does not name. */
fun scanKey(scancode: Int): PlatformKey = BY_SCANCODE[scancode] ?: PlatformKey.Unknown

/**
 * Where [key] sits, as SDL numbers it, or -1 for a key with no single place.
 *
 * [PlatformKey.Shift], [PlatformKey.Control], [PlatformKey.Alt] and [PlatformKey.Meta] each name two keys, so asking
 * where one of them is has no answer. Ask [scancodesOf] instead, which answers for every key.
 */
fun scancodeOf(key: PlatformKey): Int = scancodesOf(key).singleOrNull() ?: -1

/** Every place [key] sits, which is two for a modifier and one for everything else. Empty for [PlatformKey.Unknown]. */
fun scancodesOf(key: PlatformKey): List<Int> = BY_KEY[key].orEmpty()

/** How many scancodes SDL has, which is the length of the state it hands out. */
const val SCANCODE_COUNT: Int = SDLScancode.SDL_SCANCODE_COUNT

/** In the alphabet's order, which is how SDL numbers them. */
private val LETTERS = listOf(
    PlatformKey.A, PlatformKey.B, PlatformKey.C, PlatformKey.D, PlatformKey.E, PlatformKey.F, PlatformKey.G,
    PlatformKey.H, PlatformKey.I, PlatformKey.J, PlatformKey.K, PlatformKey.L, PlatformKey.M, PlatformKey.N,
    PlatformKey.O, PlatformKey.P, PlatformKey.Q, PlatformKey.R, PlatformKey.S, PlatformKey.T, PlatformKey.U,
    PlatformKey.V, PlatformKey.W, PlatformKey.X, PlatformKey.Y, PlatformKey.Z,
)

/** Along the top row as it is printed, which is where the scancodes run: one first and zero last. */
private val DIGITS = listOf(
    PlatformKey.Digit1, PlatformKey.Digit2, PlatformKey.Digit3, PlatformKey.Digit4, PlatformKey.Digit5,
    PlatformKey.Digit6, PlatformKey.Digit7, PlatformKey.Digit8, PlatformKey.Digit9, PlatformKey.Digit0,
)

private val FUNCTION_KEYS = listOf(
    PlatformKey.F1, PlatformKey.F2, PlatformKey.F3, PlatformKey.F4, PlatformKey.F5, PlatformKey.F6,
    PlatformKey.F7, PlatformKey.F8, PlatformKey.F9, PlatformKey.F10, PlatformKey.F11, PlatformKey.F12,
)

// The table, written once. Everything else here is derived from it, so a key added to the list is in both directions
// at once and a key left out is in neither.
private val TABLE: List<Pair<PlatformKey, Int>> = buildList {
    add(PlatformKey.Enter to SDLScancode.SDL_SCANCODE_RETURN)
    add(PlatformKey.Enter to SDLScancode.SDL_SCANCODE_KP_ENTER)
    add(PlatformKey.Escape to SDLScancode.SDL_SCANCODE_ESCAPE)
    add(PlatformKey.Backspace to SDLScancode.SDL_SCANCODE_BACKSPACE)
    add(PlatformKey.Delete to SDLScancode.SDL_SCANCODE_DELETE)
    add(PlatformKey.Tab to SDLScancode.SDL_SCANCODE_TAB)
    add(PlatformKey.Space to SDLScancode.SDL_SCANCODE_SPACE)
    add(PlatformKey.Left to SDLScancode.SDL_SCANCODE_LEFT)
    add(PlatformKey.Right to SDLScancode.SDL_SCANCODE_RIGHT)
    add(PlatformKey.Up to SDLScancode.SDL_SCANCODE_UP)
    add(PlatformKey.Down to SDLScancode.SDL_SCANCODE_DOWN)
    add(PlatformKey.Home to SDLScancode.SDL_SCANCODE_HOME)
    add(PlatformKey.End to SDLScancode.SDL_SCANCODE_END)
    add(PlatformKey.PageUp to SDLScancode.SDL_SCANCODE_PAGEUP)
    add(PlatformKey.PageDown to SDLScancode.SDL_SCANCODE_PAGEDOWN)
    add(PlatformKey.Insert to SDLScancode.SDL_SCANCODE_INSERT)
    add(PlatformKey.Minus to SDLScancode.SDL_SCANCODE_MINUS)
    add(PlatformKey.Equals to SDLScancode.SDL_SCANCODE_EQUALS)
    add(PlatformKey.LeftBracket to SDLScancode.SDL_SCANCODE_LEFTBRACKET)
    add(PlatformKey.RightBracket to SDLScancode.SDL_SCANCODE_RIGHTBRACKET)
    add(PlatformKey.Backslash to SDLScancode.SDL_SCANCODE_BACKSLASH)
    add(PlatformKey.Semicolon to SDLScancode.SDL_SCANCODE_SEMICOLON)
    add(PlatformKey.Quote to SDLScancode.SDL_SCANCODE_APOSTROPHE)
    add(PlatformKey.Comma to SDLScancode.SDL_SCANCODE_COMMA)
    add(PlatformKey.Period to SDLScancode.SDL_SCANCODE_PERIOD)
    add(PlatformKey.Slash to SDLScancode.SDL_SCANCODE_SLASH)
    add(PlatformKey.Grave to SDLScancode.SDL_SCANCODE_GRAVE)
    add(PlatformKey.CapsLock to SDLScancode.SDL_SCANCODE_CAPSLOCK)
    // A modifier is two keys and the launcher names one, because nothing here has ever wanted to know which side.
    add(PlatformKey.Shift to SDLScancode.SDL_SCANCODE_LSHIFT)
    add(PlatformKey.Shift to SDLScancode.SDL_SCANCODE_RSHIFT)
    add(PlatformKey.Control to SDLScancode.SDL_SCANCODE_LCTRL)
    add(PlatformKey.Control to SDLScancode.SDL_SCANCODE_RCTRL)
    add(PlatformKey.Alt to SDLScancode.SDL_SCANCODE_LALT)
    add(PlatformKey.Alt to SDLScancode.SDL_SCANCODE_RALT)
    add(PlatformKey.Meta to SDLScancode.SDL_SCANCODE_LGUI)
    add(PlatformKey.Meta to SDLScancode.SDL_SCANCODE_RGUI)
    // The letters are contiguous and in the alphabet's order.
    LETTERS.forEachIndexed { step, key -> add(key to SDLScancode.SDL_SCANCODE_A + step) }
    // The DIGITS are not in the order anybody would guess. A scancode follows the USB keyboard's own numbering, which
    // runs along the top row as it is printed: 1 through 9 and THEN 0. Writing `0..9` here would shift every digit by
    // one and nothing would notice until somebody pressed a number.
    DIGITS.forEachIndexed { step, key -> add(key to SDLScancode.SDL_SCANCODE_1 + step) }
    FUNCTION_KEYS.forEachIndexed { step, key -> add(key to SDLScancode.SDL_SCANCODE_F1 + step) }
}

private val BY_SCANCODE: Map<Int, PlatformKey> = TABLE.associate { (key, scancode) -> scancode to key }

private val BY_KEY: Map<PlatformKey, List<Int>> =
    TABLE.groupBy({ it.first }, { it.second })
