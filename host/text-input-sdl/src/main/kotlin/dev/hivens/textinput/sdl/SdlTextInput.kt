package dev.hivens.textinput.sdl

import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.WindowHandle
import dev.hivens.textinput.api.TextInput
import org.lwjgl.sdl.SDLKeyboard.SDL_SetTextInputArea
import org.lwjgl.sdl.SDLKeyboard.SDL_StartTextInput
import org.lwjgl.sdl.SDLKeyboard.SDL_StopTextInput
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.sdl.SDL_Rect
import org.lwjgl.system.MemoryStack
import org.slf4j.LoggerFactory

/**
 * SDL3 answering the text input contract.
 *
 * Starting text entry is what makes the pump report typed characters at all: SDL keeps it off until a window asks,
 * because a window that is not taking text wants the keys and not the letters they print. So this is the switch that
 * decides whether `TextCommitted` and `TextComposing` ever arrive, and nothing above it has to know that.
 *
 * It takes the platform's CONTRACT rather than SDL's pump, so it would work against any other pump answering the same
 * contract. The root build fails if this module ever names another provider.
 */
class SdlTextInput @JvmOverloads constructor(
    /**
     * The pump this stands on. Taken from the platform's own contract where the caller names none, which is what
     * the service lookup does: there is one pump in a process, so there is nothing to choose and nothing for an
     * application to hand over. A test that runs its own pump passes it.
     */
    private val platform: Platform = Platform.found,
) : TextInput {

    private val log = LoggerFactory.getLogger(SdlTextInput::class.java)

    /** The windows typing is on for, and where their caret last was. Touched on the platform's thread alone. */
    private val started = HashMap<WindowHandle, CaretArea>()

    override fun start(window: WindowHandle, caret: CaretArea) {
        check(platform.onMain()) { "text input is switched on the platform's thread, see Platform.main" }
        val pointer = pointerTo(window) ?: return
        val was = started.put(window, caret)
        if (was == null) {
            SDL_StartTextInput(pointer)
            log.info("typing on for window {}", window.id)
        } else if (was == caret) {
            // The caret has not moved, so there is nothing to tell the system. Worth skipping rather than sending
            // again: this is called once per frame while a field has the focus, and an input method asked to move to
            // where it already is can flicker its candidate window.
            return
        }
        place(pointer, caret)
    }

    override fun stop(window: WindowHandle) {
        check(platform.onMain()) { "text input is switched on the platform's thread, see Platform.main" }
        if (started.remove(window) == null) return
        val pointer = pointerTo(window) ?: return
        SDL_StopTextInput(pointer)
        log.info("typing off for window {}", window.id)
    }

    /** Where the candidate list goes, in the window's own pixels. */
    private fun place(pointer: Long, caret: CaretArea) {
        MemoryStack.stackPush().use { stack ->
            val rect = SDL_Rect.calloc(1, stack)
            rect.x(caret.x).y(caret.y)
            // A zero-width caret is the ordinary case, a bar between two characters, and SDL wants a rectangle it can
            // put a window beside rather than an empty one.
            rect.w(caret.width.coerceAtLeast(1)).h(caret.height.coerceAtLeast(1))
            SDL_SetTextInputArea(pointer, rect, 0)
        }
    }

    /**
     * The contract carries the id the windowing system names a window by, which is what the platform marks its events
     * with, and SDL's own calls want a pointer. A window that has gone is not an error here: a field can lose the
     * focus because its window closed, and the stop that follows must not throw on the way out.
     */
    private fun pointerTo(window: WindowHandle): Long? {
        val pointer = SDL_GetWindowFromID(window.id.toInt())
        if (pointer == 0L) {
            started.remove(window)
            return null
        }
        return pointer
    }
}
