package dev.hivens.platform.sdl

import dev.hivens.platform.api.WindowVisibility
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_BORDERLESS
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_FULLSCREEN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_MAXIMIZED
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_MINIMIZED
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a window stands, by the flags SDL keeps for it. */
class VisibilityTest {

    @Test
    fun `each state is read by its flag, and no flag is a window like any other`() {
        assertEquals(WindowVisibility.Normal, visibilityOf(SDL_WINDOW_BORDERLESS))
        assertEquals(WindowVisibility.Minimized, visibilityOf(SDL_WINDOW_MINIMIZED))
        assertEquals(WindowVisibility.Maximized, visibilityOf(SDL_WINDOW_MAXIMIZED))
        assertEquals(WindowVisibility.Fullscreen, visibilityOf(SDL_WINDOW_FULLSCREEN))
    }

    @Test
    fun `a maximized window made fullscreen is fullscreen, and maximized again once it leaves`() {
        assertEquals(WindowVisibility.Fullscreen, visibilityOf(SDL_WINDOW_MAXIMIZED or SDL_WINDOW_FULLSCREEN))
        assertEquals(WindowVisibility.Maximized, visibilityOf(SDL_WINDOW_MAXIMIZED))
    }

    @Test
    fun `a window put away is minimized whatever it was before`() {
        assertEquals(WindowVisibility.Minimized, visibilityOf(SDL_WINDOW_MINIMIZED or SDL_WINDOW_MAXIMIZED or SDL_WINDOW_FULLSCREEN))
    }
}
