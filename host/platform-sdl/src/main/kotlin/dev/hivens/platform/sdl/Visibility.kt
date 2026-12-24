package dev.hivens.platform.sdl

import dev.hivens.platform.api.WindowVisibility
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_FULLSCREEN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_MAXIMIZED
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_MINIMIZED

/**
 * How a window with SDL's [flags] stands. SDL keeps the states apart, so a maximized window that is made fullscreen has
 * both flags, and the one that says what is seen is taken.
 */
internal fun visibilityOf(flags: Long): WindowVisibility = when {
    flags and SDL_WINDOW_MINIMIZED != 0L -> WindowVisibility.Minimized
    flags and SDL_WINDOW_FULLSCREEN != 0L -> WindowVisibility.Fullscreen
    flags and SDL_WINDOW_MAXIMIZED != 0L -> WindowVisibility.Maximized
    else -> WindowVisibility.Normal
}
