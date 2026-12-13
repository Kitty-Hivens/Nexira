package dev.hivens.input.sdl

import dev.hivens.input.api.Input
import dev.hivens.input.api.Pointer
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import dev.hivens.platform.api.WindowHandle
import dev.hivens.sdl.keys.SCANCODE_COUNT
import dev.hivens.sdl.keys.scanKey
import dev.hivens.sdl.keys.scancodesOf
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLKeyboard.SDL_GetKeyboardState
import org.lwjgl.sdl.SDLMouse.SDL_BUTTON_LMASK
import org.lwjgl.sdl.SDLMouse.SDL_BUTTON_MMASK
import org.lwjgl.sdl.SDLMouse.SDL_BUTTON_RMASK
import org.lwjgl.sdl.SDLMouse.SDL_BUTTON_X1MASK
import org.lwjgl.sdl.SDLMouse.SDL_BUTTON_X2MASK
import org.lwjgl.sdl.SDLMouse.SDL_GetMouseState
import org.lwjgl.sdl.SDLMouse.SDL_GetWindowRelativeMouseMode
import org.lwjgl.sdl.SDLMouse.SDL_SetWindowRelativeMouseMode
import org.lwjgl.sdl.SDLMouse.SDL_WarpMouseInWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.system.MemoryStack
import org.slf4j.LoggerFactory

/**
 * SDL3 answering the input contract.
 *
 * It reads the state SDL keeps rather than keeping one of its own. SDL updates that state as it pumps, so an answer
 * here is as fresh as the last pass of the loop, and there is no second copy to fall out of step when a window loses
 * the focus with a key held.
 *
 * It takes the platform's CONTRACT rather than SDL's pump, so it would work against any other pump answering the same
 * contract. The root build fails if this module ever names another provider.
 */
class SdlInput @JvmOverloads constructor(
    /**
     * The pump this stands on. Taken from the platform's own contract where the caller names none, which is what
     * the service lookup does: there is one pump in a process, so there is nothing to choose and nothing for an
     * application to hand over. A test that runs its own pump passes it.
     */
    private val platform: Platform = Platform.found,
) : Input {

    private val log = LoggerFactory.getLogger(SdlInput::class.java)

    override fun isDown(key: PlatformKey): Boolean {
        check(platform.onMain()) { "the input devices are read on the platform's thread, see Platform.main" }
        val places = scancodesOf(key)
        if (places.isEmpty()) return false
        val state = SDL_GetKeyboardState() ?: return false
        // A modifier sits in two places and is down while EITHER is, which is what somebody holding the right shift
        // means by "shift is down".
        return places.any { it < state.capacity() && state.get(it).toInt() != 0 }
    }

    override fun keysDown(): Set<PlatformKey> {
        check(platform.onMain()) { "the input devices are read on the platform's thread, see Platform.main" }
        val state = SDL_GetKeyboardState() ?: return emptySet()
        val held = HashSet<PlatformKey>()
        val last = minOf(state.capacity(), SCANCODE_COUNT)
        for (scancode in 0 until last) {
            if (state.get(scancode).toInt() == 0) continue
            val key = scanKey(scancode)
            if (key != PlatformKey.Unknown) held += key
        }
        return held
    }

    override fun pointer(window: WindowHandle): Pointer {
        check(platform.onMain()) { "the input devices are read on the platform's thread, see Platform.main" }
        return MemoryStack.stackPush().use { stack ->
            val x = stack.mallocFloat(1)
            val y = stack.mallocFloat(1)
            // The position SDL reports is already in the window's own pixels, which is the unit everything above
            // draws and places in, so nothing is converted here.
            val pressed = SDL_GetMouseState(x, y)
            Pointer(x[0], y[0], buttonsIn(pressed))
        }
    }

    override fun warp(window: WindowHandle, x: Float, y: Float) {
        check(platform.onMain()) { "the pointer is moved on the platform's thread, see Platform.main" }
        val pointer = pointerTo(window) ?: return
        SDL_WarpMouseInWindow(pointer, x, y)
    }

    override fun capture(window: WindowHandle, captured: Boolean) {
        check(platform.onMain()) { "the pointer is taken on the platform's thread, see Platform.main" }
        val pointer = pointerTo(window) ?: return
        if (!SDL_SetWindowRelativeMouseMode(pointer, captured)) {
            // Refused rather than broken: a compositor may not allow it, and an interface that asked has to carry on
            // without it rather than fall over. Said out loud, because a capture that silently did nothing looks like
            // a bug in whatever asked.
            log.info("window {} was not given the pointer: {}", window.id, SDL_GetError())
        }
    }

    override fun captured(window: WindowHandle): Boolean {
        check(platform.onMain()) { "the input devices are read on the platform's thread, see Platform.main" }
        val pointer = pointerTo(window) ?: return false
        return SDL_GetWindowRelativeMouseMode(pointer)
    }

    /**
     * The contract carries the id the windowing system names a window by, and SDL's own calls want a pointer. A
     * window that has gone answers null rather than throwing: asking about a window that just closed is ordinary.
     */
    private fun pointerTo(window: WindowHandle): Long? =
        SDL_GetWindowFromID(window.id.toInt()).takeIf { it != 0L }

    private fun buttonsIn(mask: Int): Set<PointerButton> {
        val held = HashSet<PointerButton>()
        if (mask and SDL_BUTTON_LMASK != 0) held += PointerButton.Primary
        if (mask and SDL_BUTTON_RMASK != 0) held += PointerButton.Secondary
        if (mask and SDL_BUTTON_MMASK != 0) held += PointerButton.Middle
        if (mask and SDL_BUTTON_X1MASK != 0) held += PointerButton.Back
        if (mask and SDL_BUTTON_X2MASK != 0) held += PointerButton.Forward
        return held
    }
}
