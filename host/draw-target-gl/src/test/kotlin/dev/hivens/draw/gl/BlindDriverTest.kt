package dev.hivens.draw.gl

import org.junit.jupiter.api.Tag
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLHints.SDL_HINT_VIDEO_DRIVER
import org.lwjgl.sdl.SDLHints.SDL_SetHint
import org.lwjgl.sdl.SDLInit.SDL_INIT_VIDEO
import org.lwjgl.sdl.SDLInit.SDL_Init
import org.lwjgl.sdl.SDLInit.SDL_Quit
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A video driver that presents nothing is not a GPU to draw on.
 *
 * Not a live probe: the dummy driver needs no display, no GPU and no session, so this runs wherever the tests do,
 * which is the point. Two packaged release legs died on this exact condition, saying the GPU could be drawn on and
 * then failing to open the OpenGL window they had asked for, and nothing in the tree stated the rule.
 *
 * The driver is named through SDL's own hint rather than the environment, which a process cannot set for itself.
 * The hint is read as the video system starts, so it is set before [SDL_Init] and the subsystem is started here
 * rather than borrowed: the answer has to be read off a video system whose driver is known, which is exactly what
 * the launcher has when it asks and what the probe in a child of its own does not.
 */
@Tag("integration")
class BlindDriverTest {

    @BeforeTest
    fun startVideoOnTheDummyDriver() {
        SDL_SetHint(SDL_HINT_VIDEO_DRIVER, "dummy")
        check(SDL_Init(SDL_INIT_VIDEO)) { "SDL did not start its video system: ${SDL_GetError()}" }
    }

    @AfterTest
    fun stop() {
        SDL_Quit()
    }

    @Test
    fun `the dummy driver is what the video system came up on`() {
        assertEquals("dummy", SDL_GetCurrentVideoDriver(), "the rest of this file means nothing on another driver")
    }

    @Test
    fun `a driver that shows nothing answers no GPU drawing`() {
        assertFalse(
            GlDrawTargets.usable(),
            "a driver that presents nothing has no window to put OpenGL in, so the launcher must draw by hand",
        )
    }
}
