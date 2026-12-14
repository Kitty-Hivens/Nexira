package dev.hivens.platform.sdl

import dev.hivens.platform.api.Modifiers
import dev.hivens.platform.api.PointerButton
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What this provider still turns from SDL's numbers into the contract's words, held without starting a windowing
 * system.
 *
 * The KEY table is not here any more. It moved to :sdl-keys, whole and widened, because whatever answers the input
 * contract needs the same table and a provider may not depend on another provider. What is left is the two tables
 * nothing else reads: what the modifier mask means, and which button was pressed.
 */
class SdlKeysTest {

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
