package dev.hivens.platform.sdl

import dev.hivens.platform.api.Modifiers
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The table between SDL's numbers and the contract's words, held without starting a windowing system. It is the part
 * of this provider most likely to carry a typo and the part cheapest to check, so it is checked whole: every letter,
 * every digit, every function key, each by its own SDL constant rather than by the arithmetic the table uses.
 */
class SdlKeysTest {

    @Test
    fun `every letter lands on its own key`() {
        val letters = listOf(
            SDLKeycode.SDLK_A to PlatformKey.A, SDLKeycode.SDLK_B to PlatformKey.B, SDLKeycode.SDLK_C to PlatformKey.C,
            SDLKeycode.SDLK_D to PlatformKey.D, SDLKeycode.SDLK_E to PlatformKey.E, SDLKeycode.SDLK_F to PlatformKey.F,
            SDLKeycode.SDLK_G to PlatformKey.G, SDLKeycode.SDLK_H to PlatformKey.H, SDLKeycode.SDLK_I to PlatformKey.I,
            SDLKeycode.SDLK_J to PlatformKey.J, SDLKeycode.SDLK_K to PlatformKey.K, SDLKeycode.SDLK_L to PlatformKey.L,
            SDLKeycode.SDLK_M to PlatformKey.M, SDLKeycode.SDLK_N to PlatformKey.N, SDLKeycode.SDLK_O to PlatformKey.O,
            SDLKeycode.SDLK_P to PlatformKey.P, SDLKeycode.SDLK_Q to PlatformKey.Q, SDLKeycode.SDLK_R to PlatformKey.R,
            SDLKeycode.SDLK_S to PlatformKey.S, SDLKeycode.SDLK_T to PlatformKey.T, SDLKeycode.SDLK_U to PlatformKey.U,
            SDLKeycode.SDLK_V to PlatformKey.V, SDLKeycode.SDLK_W to PlatformKey.W, SDLKeycode.SDLK_X to PlatformKey.X,
            SDLKeycode.SDLK_Y to PlatformKey.Y, SDLKeycode.SDLK_Z to PlatformKey.Z,
        )
        assertEquals(26, letters.size)
        letters.forEach { (code, key) -> assertEquals(key, platformKey(code), "SDL $code") }
    }

    @Test
    fun `every digit lands on its own key`() {
        val digits = listOf(
            SDLKeycode.SDLK_0 to PlatformKey.Digit0, SDLKeycode.SDLK_1 to PlatformKey.Digit1,
            SDLKeycode.SDLK_2 to PlatformKey.Digit2, SDLKeycode.SDLK_3 to PlatformKey.Digit3,
            SDLKeycode.SDLK_4 to PlatformKey.Digit4, SDLKeycode.SDLK_5 to PlatformKey.Digit5,
            SDLKeycode.SDLK_6 to PlatformKey.Digit6, SDLKeycode.SDLK_7 to PlatformKey.Digit7,
            SDLKeycode.SDLK_8 to PlatformKey.Digit8, SDLKeycode.SDLK_9 to PlatformKey.Digit9,
        )
        digits.forEach { (code, key) -> assertEquals(key, platformKey(code), "SDL $code") }
    }

    @Test
    fun `every function key the contract names lands on itself`() {
        val keys = listOf(
            SDLKeycode.SDLK_F1 to PlatformKey.F1, SDLKeycode.SDLK_F2 to PlatformKey.F2,
            SDLKeycode.SDLK_F3 to PlatformKey.F3, SDLKeycode.SDLK_F4 to PlatformKey.F4,
            SDLKeycode.SDLK_F5 to PlatformKey.F5, SDLKeycode.SDLK_F6 to PlatformKey.F6,
            SDLKeycode.SDLK_F7 to PlatformKey.F7, SDLKeycode.SDLK_F8 to PlatformKey.F8,
            SDLKeycode.SDLK_F9 to PlatformKey.F9, SDLKeycode.SDLK_F10 to PlatformKey.F10,
            SDLKeycode.SDLK_F11 to PlatformKey.F11, SDLKeycode.SDLK_F12 to PlatformKey.F12,
        )
        keys.forEach { (code, key) -> assertEquals(key, platformKey(code), "SDL $code") }
    }

    @Test
    fun `the keys an interface acts on are named`() {
        val named = mapOf(
            SDLKeycode.SDLK_RETURN to PlatformKey.Enter,
            SDLKeycode.SDLK_KP_ENTER to PlatformKey.Enter,
            SDLKeycode.SDLK_ESCAPE to PlatformKey.Escape,
            SDLKeycode.SDLK_BACKSPACE to PlatformKey.Backspace,
            SDLKeycode.SDLK_DELETE to PlatformKey.Delete,
            SDLKeycode.SDLK_TAB to PlatformKey.Tab,
            SDLKeycode.SDLK_SPACE to PlatformKey.Space,
            SDLKeycode.SDLK_LEFT to PlatformKey.Left,
            SDLKeycode.SDLK_RIGHT to PlatformKey.Right,
            SDLKeycode.SDLK_UP to PlatformKey.Up,
            SDLKeycode.SDLK_DOWN to PlatformKey.Down,
            SDLKeycode.SDLK_HOME to PlatformKey.Home,
            SDLKeycode.SDLK_END to PlatformKey.End,
            SDLKeycode.SDLK_PAGEUP to PlatformKey.PageUp,
            SDLKeycode.SDLK_PAGEDOWN to PlatformKey.PageDown,
            SDLKeycode.SDLK_INSERT to PlatformKey.Insert,
            SDLKeycode.SDLK_GRAVE to PlatformKey.Grave,
            SDLKeycode.SDLK_SLASH to PlatformKey.Slash,
        )
        named.forEach { (code, key) -> assertEquals(key, platformKey(code), "SDL $code") }
    }

    /** Both of a pair are the one key: a shortcut does not care which Shift was pressed. */
    @Test
    fun `the left and the right of a modifier are the same key`() {
        assertEquals(PlatformKey.Shift, platformKey(SDLKeycode.SDLK_LSHIFT))
        assertEquals(PlatformKey.Shift, platformKey(SDLKeycode.SDLK_RSHIFT))
        assertEquals(PlatformKey.Control, platformKey(SDLKeycode.SDLK_LCTRL))
        assertEquals(PlatformKey.Control, platformKey(SDLKeycode.SDLK_RCTRL))
        assertEquals(PlatformKey.Alt, platformKey(SDLKeycode.SDLK_LALT))
        assertEquals(PlatformKey.Alt, platformKey(SDLKeycode.SDLK_RALT))
        assertEquals(PlatformKey.Meta, platformKey(SDLKeycode.SDLK_LGUI))
        assertEquals(PlatformKey.Meta, platformKey(SDLKeycode.SDLK_RGUI))
    }

    /** A key with no name is not a wrong name: the contract says Unknown and nothing acts on it. */
    @Test
    fun `a key the contract does not name is Unknown`() {
        assertEquals(PlatformKey.Unknown, platformKey(SDLKeycode.SDLK_SCROLLLOCK))
        assertEquals(PlatformKey.Unknown, platformKey(SDLKeycode.SDLK_F24))
        assertEquals(PlatformKey.Unknown, platformKey(0))
    }

    /** Nothing in the table may answer two SDL numbers with one key by accident. */
    @Test
    fun `no two keys of the alphabet or the digits collide`() {
        val letters = (SDLKeycode.SDLK_A..SDLKeycode.SDLK_Z).map(::platformKey)
        val digits = (SDLKeycode.SDLK_0..SDLKeycode.SDLK_9).map(::platformKey)
        assertEquals(letters.size, letters.toSet().size, "two letters landed on one key")
        assertEquals(digits.size, digits.toSet().size, "two digits landed on one key")
        assertEquals(emptySet(), letters.toSet() intersect digits.toSet())
    }

    @Test
    fun `what is held down reads out of SDL's mask`() {
        assertEquals(Modifiers.none, modifiersOf(0))
        assertEquals(Modifiers(shift = true), modifiersOf(SDLKeycode.SDL_KMOD_SHIFT))
        assertEquals(Modifiers(control = true), modifiersOf(SDLKeycode.SDL_KMOD_CTRL))
        assertEquals(Modifiers(alt = true), modifiersOf(SDLKeycode.SDL_KMOD_ALT))
        assertEquals(Modifiers(meta = true), modifiersOf(SDLKeycode.SDL_KMOD_GUI))
        assertEquals(
            Modifiers(shift = true, control = true),
            modifiersOf(SDLKeycode.SDL_KMOD_SHIFT or SDLKeycode.SDL_KMOD_CTRL),
        )
        // One side of a pair is the modifier held, the same as the other.
        assertEquals(Modifiers(shift = true), modifiersOf(SDLKeycode.SDL_KMOD_LSHIFT))
        assertEquals(Modifiers(shift = true), modifiersOf(SDLKeycode.SDL_KMOD_RSHIFT))
    }

    @Test
    fun `the pointer's buttons are named, and an unnamed one is nothing`() {
        assertEquals(PointerButton.Primary, pointerButton(SDLMouse.SDL_BUTTON_LEFT))
        assertEquals(PointerButton.Secondary, pointerButton(SDLMouse.SDL_BUTTON_RIGHT))
        assertEquals(PointerButton.Middle, pointerButton(SDLMouse.SDL_BUTTON_MIDDLE))
        assertEquals(PointerButton.Back, pointerButton(SDLMouse.SDL_BUTTON_X1))
        assertEquals(PointerButton.Forward, pointerButton(SDLMouse.SDL_BUTTON_X2))
        assertNull(pointerButton(99))
    }
}
