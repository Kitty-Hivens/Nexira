package dev.hivens.clipboard.sdl

import dev.hivens.clipboard.api.Clipboard
import dev.hivens.platform.api.Platform
import org.lwjgl.sdl.SDLClipboard.SDL_GetClipboardText
import org.lwjgl.sdl.SDLClipboard.SDL_HasClipboardText
import org.lwjgl.sdl.SDLClipboard.SDL_SetClipboardText

/**
 * SDL3 answering the clipboard contract.
 *
 * On Wayland this is the compositor's own data device, reached as a native client. That is the whole reason it
 * exists: Compose on the desktop reaches for AWT's clipboard by itself, and AWT's goes through XWayland, so a
 * launcher that moved its window off XWayland would still have been copying through it.
 *
 * It takes the platform's CONTRACT rather than SDL's pump, so it would work against any other pump answering the
 * same contract. The root build fails if this module ever names another provider.
 */
class SdlClipboard(private val platform: Platform) : Clipboard {

    override fun text(): String? {
        check(platform.onMain()) { "the clipboard is read on the platform's thread, see Platform.main" }
        // SDL answers an empty string both for an empty clipboard and for one holding something that is not text.
        // Null is the contract's word for both, since neither is text to paste.
        return SDL_GetClipboardText()?.takeIf { it.isNotEmpty() }
    }

    override fun put(text: String) {
        check(platform.onMain()) { "the clipboard is written on the platform's thread, see Platform.main" }
        SDL_SetClipboardText(text)
    }

    override fun hasText(): Boolean {
        check(platform.onMain()) { "the clipboard is asked on the platform's thread, see Platform.main" }
        return SDL_HasClipboardText()
    }
}
