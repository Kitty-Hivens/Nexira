package dev.hivens.sdl.keys

import dev.hivens.platform.api.PlatformKey
import org.lwjgl.sdl.SDLScancode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The table, read without a windowing system.
 *
 * Worth testing hard for the reason every key table is: a wrong entry throws nothing and draws nothing. It is found
 * by somebody pressing that key and the launcher doing the wrong thing, or nothing at all.
 */
class SdlScancodesTest {

    /**
     * The trap this table was written around. SDL's scancodes follow the USB keyboard's numbering, which runs along
     * the top row as printed: 1 through 9 and then 0. A table written `0..9` compiles, passes a glance and shifts
     * every digit by one.
     */
    @Test
    fun `the digits run along the top row, one first and zero last`() {
        val one = scancodeOf(PlatformKey.Digit1)
        assertEquals(one + 1, scancodeOf(PlatformKey.Digit2), "the digits are not consecutive from one")
        assertEquals(one + 8, scancodeOf(PlatformKey.Digit9))
        assertEquals(one + 9, scancodeOf(PlatformKey.Digit0), "zero does not sit after nine, so every digit is shifted")
        assertEquals(PlatformKey.Digit0, scanKey(scancodeOf(PlatformKey.Digit0)))
    }

    /**
     * Every key, each against its OWN SDL constant rather than against the arithmetic the table is built from.
     *
     * A table that derives a run from a first constant and a test that checks it the same way agree with each other
     * and prove nothing: both are wrong together the moment the first constant is wrong. So this names all of them.
     */
    @Test
    fun `every key lands on the place SDL names for it`() {
        val named = mapOf(
            SDLScancode.SDL_SCANCODE_A to PlatformKey.A, SDLScancode.SDL_SCANCODE_B to PlatformKey.B,
            SDLScancode.SDL_SCANCODE_C to PlatformKey.C, SDLScancode.SDL_SCANCODE_D to PlatformKey.D,
            SDLScancode.SDL_SCANCODE_E to PlatformKey.E, SDLScancode.SDL_SCANCODE_F to PlatformKey.F,
            SDLScancode.SDL_SCANCODE_G to PlatformKey.G, SDLScancode.SDL_SCANCODE_H to PlatformKey.H,
            SDLScancode.SDL_SCANCODE_I to PlatformKey.I, SDLScancode.SDL_SCANCODE_J to PlatformKey.J,
            SDLScancode.SDL_SCANCODE_K to PlatformKey.K, SDLScancode.SDL_SCANCODE_L to PlatformKey.L,
            SDLScancode.SDL_SCANCODE_M to PlatformKey.M, SDLScancode.SDL_SCANCODE_N to PlatformKey.N,
            SDLScancode.SDL_SCANCODE_O to PlatformKey.O, SDLScancode.SDL_SCANCODE_P to PlatformKey.P,
            SDLScancode.SDL_SCANCODE_Q to PlatformKey.Q, SDLScancode.SDL_SCANCODE_R to PlatformKey.R,
            SDLScancode.SDL_SCANCODE_S to PlatformKey.S, SDLScancode.SDL_SCANCODE_T to PlatformKey.T,
            SDLScancode.SDL_SCANCODE_U to PlatformKey.U, SDLScancode.SDL_SCANCODE_V to PlatformKey.V,
            SDLScancode.SDL_SCANCODE_W to PlatformKey.W, SDLScancode.SDL_SCANCODE_X to PlatformKey.X,
            SDLScancode.SDL_SCANCODE_Y to PlatformKey.Y, SDLScancode.SDL_SCANCODE_Z to PlatformKey.Z,
            SDLScancode.SDL_SCANCODE_0 to PlatformKey.Digit0, SDLScancode.SDL_SCANCODE_1 to PlatformKey.Digit1,
            SDLScancode.SDL_SCANCODE_2 to PlatformKey.Digit2, SDLScancode.SDL_SCANCODE_3 to PlatformKey.Digit3,
            SDLScancode.SDL_SCANCODE_4 to PlatformKey.Digit4, SDLScancode.SDL_SCANCODE_5 to PlatformKey.Digit5,
            SDLScancode.SDL_SCANCODE_6 to PlatformKey.Digit6, SDLScancode.SDL_SCANCODE_7 to PlatformKey.Digit7,
            SDLScancode.SDL_SCANCODE_8 to PlatformKey.Digit8, SDLScancode.SDL_SCANCODE_9 to PlatformKey.Digit9,
            SDLScancode.SDL_SCANCODE_F1 to PlatformKey.F1, SDLScancode.SDL_SCANCODE_F2 to PlatformKey.F2,
            SDLScancode.SDL_SCANCODE_F3 to PlatformKey.F3, SDLScancode.SDL_SCANCODE_F4 to PlatformKey.F4,
            SDLScancode.SDL_SCANCODE_F5 to PlatformKey.F5, SDLScancode.SDL_SCANCODE_F6 to PlatformKey.F6,
            SDLScancode.SDL_SCANCODE_F7 to PlatformKey.F7, SDLScancode.SDL_SCANCODE_F8 to PlatformKey.F8,
            SDLScancode.SDL_SCANCODE_F9 to PlatformKey.F9, SDLScancode.SDL_SCANCODE_F10 to PlatformKey.F10,
            SDLScancode.SDL_SCANCODE_F11 to PlatformKey.F11, SDLScancode.SDL_SCANCODE_F12 to PlatformKey.F12,
            SDLScancode.SDL_SCANCODE_RETURN to PlatformKey.Enter,
            SDLScancode.SDL_SCANCODE_KP_ENTER to PlatformKey.Enter,
            SDLScancode.SDL_SCANCODE_ESCAPE to PlatformKey.Escape,
            SDLScancode.SDL_SCANCODE_BACKSPACE to PlatformKey.Backspace,
            SDLScancode.SDL_SCANCODE_DELETE to PlatformKey.Delete,
            SDLScancode.SDL_SCANCODE_TAB to PlatformKey.Tab,
            SDLScancode.SDL_SCANCODE_SPACE to PlatformKey.Space,
            SDLScancode.SDL_SCANCODE_LEFT to PlatformKey.Left,
            SDLScancode.SDL_SCANCODE_RIGHT to PlatformKey.Right,
            SDLScancode.SDL_SCANCODE_UP to PlatformKey.Up,
            SDLScancode.SDL_SCANCODE_DOWN to PlatformKey.Down,
            SDLScancode.SDL_SCANCODE_HOME to PlatformKey.Home,
            SDLScancode.SDL_SCANCODE_END to PlatformKey.End,
            SDLScancode.SDL_SCANCODE_PAGEUP to PlatformKey.PageUp,
            SDLScancode.SDL_SCANCODE_PAGEDOWN to PlatformKey.PageDown,
            SDLScancode.SDL_SCANCODE_INSERT to PlatformKey.Insert,
            SDLScancode.SDL_SCANCODE_MINUS to PlatformKey.Minus,
            SDLScancode.SDL_SCANCODE_EQUALS to PlatformKey.Equals,
            SDLScancode.SDL_SCANCODE_LEFTBRACKET to PlatformKey.LeftBracket,
            SDLScancode.SDL_SCANCODE_RIGHTBRACKET to PlatformKey.RightBracket,
            SDLScancode.SDL_SCANCODE_BACKSLASH to PlatformKey.Backslash,
            SDLScancode.SDL_SCANCODE_SEMICOLON to PlatformKey.Semicolon,
            SDLScancode.SDL_SCANCODE_APOSTROPHE to PlatformKey.Quote,
            SDLScancode.SDL_SCANCODE_COMMA to PlatformKey.Comma,
            SDLScancode.SDL_SCANCODE_PERIOD to PlatformKey.Period,
            SDLScancode.SDL_SCANCODE_SLASH to PlatformKey.Slash,
            SDLScancode.SDL_SCANCODE_GRAVE to PlatformKey.Grave,
            SDLScancode.SDL_SCANCODE_CAPSLOCK to PlatformKey.CapsLock,
            SDLScancode.SDL_SCANCODE_LSHIFT to PlatformKey.Shift,
            SDLScancode.SDL_SCANCODE_RSHIFT to PlatformKey.Shift,
            SDLScancode.SDL_SCANCODE_LCTRL to PlatformKey.Control,
            SDLScancode.SDL_SCANCODE_RCTRL to PlatformKey.Control,
            SDLScancode.SDL_SCANCODE_LALT to PlatformKey.Alt,
            SDLScancode.SDL_SCANCODE_RALT to PlatformKey.Alt,
            SDLScancode.SDL_SCANCODE_LGUI to PlatformKey.Meta,
            SDLScancode.SDL_SCANCODE_RGUI to PlatformKey.Meta,
        )
        // Every key the launcher names is in here, so this cannot pass by covering less than the table holds.
        assertEquals(
            PlatformKey.entries.size - 1,
            named.values.toSet().size,
            "the table names keys this test does not: ${PlatformKey.entries.toSet() - named.values.toSet() - PlatformKey.Unknown}",
        )
        named.forEach { (scancode, key) -> assertEquals(key, scanKey(scancode), "SDL scancode $scancode") }
    }

    /** A place SDL names that the launcher does not is Unknown, not a wrong key. */
    @Test
    fun `a place the launcher does not name is Unknown`() {
        assertEquals(PlatformKey.Unknown, scanKey(SDLScancode.SDL_SCANCODE_SCROLLLOCK))
        assertEquals(PlatformKey.Unknown, scanKey(SDLScancode.SDL_SCANCODE_F24))
    }

    @Test
    fun `the letters run through the alphabet`() {
        val a = scancodeOf(PlatformKey.A)
        assertEquals(a + 25, scancodeOf(PlatformKey.Z))
        assertEquals(PlatformKey.A, scanKey(a))
        assertEquals(PlatformKey.Z, scanKey(a + 25))
    }

    @Test
    fun `the function keys run from one to twelve`() {
        val f1 = scancodeOf(PlatformKey.F1)
        assertEquals(f1 + 11, scancodeOf(PlatformKey.F12))
        assertEquals(PlatformKey.F12, scanKey(f1 + 11))
    }

    /** Every key the launcher names has a place, so none of them is a shortcut that can never fire. */
    @Test
    fun `every key but Unknown sits somewhere`() {
        val homeless = PlatformKey.entries.filter { it != PlatformKey.Unknown && scancodesOf(it).isEmpty() }
        assertTrue(homeless.isEmpty(), "these keys have no scancode: $homeless")
        assertEquals(emptyList(), scancodesOf(PlatformKey.Unknown))
    }

    /** A modifier is two keys, and asking where it is has no single answer. Everything else has one. */
    @Test
    fun `only the modifiers and Enter sit in more than one place`() {
        val several = PlatformKey.entries.filter { scancodesOf(it).size > 1 }.toSet()
        assertEquals(
            setOf(PlatformKey.Shift, PlatformKey.Control, PlatformKey.Alt, PlatformKey.Meta, PlatformKey.Enter),
            several,
            "something else answers to two places, which would make scancodeOf lie about it",
        )
        assertEquals(-1, scancodeOf(PlatformKey.Shift), "a key in two places must not claim one")
    }

    /** Both directions come from one list, so a round trip cannot lose a key. */
    @Test
    fun `every place maps back to the key that sits there`() {
        for (key in PlatformKey.entries) {
            for (scancode in scancodesOf(key)) {
                assertEquals(key, scanKey(scancode), "scancode $scancode does not lead back to $key")
            }
        }
    }

    /** A scancode nothing here names is Unknown rather than a key nobody pressed. */
    @Test
    fun `an unnamed scancode is Unknown`() {
        assertEquals(PlatformKey.Unknown, scanKey(0))
        assertEquals(PlatformKey.Unknown, scanKey(SCANCODE_COUNT - 1))
        assertEquals(PlatformKey.Unknown, scanKey(-1))
    }

    /** The state SDL hands out is this long, so a lookup past it would read somebody else's memory. */
    @Test
    fun `every scancode falls inside the state SDL reports`() {
        val outside = PlatformKey.entries.flatMap { scancodesOf(it) }.filter { it !in 0 until SCANCODE_COUNT }
        assertTrue(outside.isEmpty(), "these scancodes fall outside the keyboard state: $outside")
    }
}
