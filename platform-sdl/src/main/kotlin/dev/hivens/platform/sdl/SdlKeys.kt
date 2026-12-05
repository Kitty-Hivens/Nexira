package dev.hivens.platform.sdl

import dev.hivens.platform.api.Modifiers
import dev.hivens.platform.api.PointerButton
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse

/**
 * SDL's own numbers turned into the contract's vocabulary. Pure, so the whole table is held by tests that start no
 * windowing system: the part of this provider most likely to carry a typo is also the part cheapest to check.
 */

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
