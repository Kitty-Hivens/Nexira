package dev.hivens.cursor.sdl

import dev.hivens.cursor.api.CursorShape
import dev.hivens.cursor.api.Cursors
import dev.hivens.platform.api.Platform
import org.lwjgl.sdl.SDLMouse.SDL_CreateSystemCursor
import org.lwjgl.sdl.SDLMouse.SDL_DestroyCursor
import org.lwjgl.sdl.SDLMouse.SDL_HideCursor
import org.lwjgl.sdl.SDLMouse.SDL_SetCursor
import org.lwjgl.sdl.SDLMouse.SDL_ShowCursor
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_CROSSHAIR
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_DEFAULT
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_EW_RESIZE
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_MOVE
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_NESW_RESIZE
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_NOT_ALLOWED
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_NS_RESIZE
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_NWSE_RESIZE
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_POINTER
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_PROGRESS
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_TEXT
import org.lwjgl.sdl.SDLMouse.SDL_SYSTEM_CURSOR_WAIT

/**
 * SDL3 answering the cursor contract, from the set the person's desktop theme supplies.
 *
 * Each shape is made once and kept. A cursor is a handle the windowing system owns, making one per hover would be a
 * handle leaked per widget crossed, and the pointer crosses widgets constantly.
 *
 * It takes the platform's CONTRACT rather than SDL's pump, so it would work against any other pump answering the
 * same contract. The root build fails if this module ever names another provider.
 */
class SdlCursors @JvmOverloads constructor(
    /**
     * The pump this stands on. Taken from the platform's own contract where the caller names none, which is what
     * the service lookup does: there is one pump in a process, so there is nothing to choose and nothing for an
     * application to hand over. A test that runs its own pump passes it.
     */
    private val platform: Platform = Platform.found,
) : Cursors, AutoCloseable {

    private val made = HashMap<CursorShape, Long>()
    private var showing: CursorShape? = null

    override fun show(shape: CursorShape) {
        check(platform.onMain()) { "the cursor is set on the platform's thread, see Platform.main" }
        if (shape == showing) return
        val cursor = made.getOrPut(shape) { SDL_CreateSystemCursor(sdlShape(shape)) }
        if (cursor == 0L) return
        SDL_SetCursor(cursor)
        showing = shape
    }

    override fun visible(visible: Boolean) {
        check(platform.onMain()) { "the cursor is hidden on the platform's thread, see Platform.main" }
        if (visible) SDL_ShowCursor() else SDL_HideCursor()
    }

    /** Lets go of every shape made. The cursors belong to the windowing system, which outlives this object. */
    override fun close() {
        made.values.forEach(::SDL_DestroyCursor)
        made.clear()
        showing = null
    }
}

/**
 * The contract's meaning in SDL's numbering.
 *
 * Pure and total, so it is read by a test that starts no windowing system: the part of this provider most likely to
 * carry a typo is also the part cheapest to check, and a wrong entry here draws the wrong cursor and throws nothing.
 */
internal fun sdlShape(shape: CursorShape): Int = when (shape) {
    CursorShape.Default -> SDL_SYSTEM_CURSOR_DEFAULT
    CursorShape.Pointer -> SDL_SYSTEM_CURSOR_POINTER
    CursorShape.Text -> SDL_SYSTEM_CURSOR_TEXT
    CursorShape.Wait -> SDL_SYSTEM_CURSOR_WAIT
    CursorShape.Progress -> SDL_SYSTEM_CURSOR_PROGRESS
    CursorShape.Crosshair -> SDL_SYSTEM_CURSOR_CROSSHAIR
    CursorShape.Move -> SDL_SYSTEM_CURSOR_MOVE
    CursorShape.NotAllowed -> SDL_SYSTEM_CURSOR_NOT_ALLOWED
    CursorShape.ResizeHorizontal -> SDL_SYSTEM_CURSOR_EW_RESIZE
    CursorShape.ResizeVertical -> SDL_SYSTEM_CURSOR_NS_RESIZE
    CursorShape.ResizeNorthWestSouthEast -> SDL_SYSTEM_CURSOR_NWSE_RESIZE
    CursorShape.ResizeNorthEastSouthWest -> SDL_SYSTEM_CURSOR_NESW_RESIZE
}
