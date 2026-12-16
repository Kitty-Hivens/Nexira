package dev.hivens.draw.software

import org.jetbrains.skia.ColorType
import org.junit.jupiter.api.Tag
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_ABGR8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_ARGB8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_RGB565
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_XBGR8888
import org.lwjgl.sdl.SDLPixels.SDL_PIXELFORMAT_XRGB8888
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The one place this provider can be wrong in a way nobody notices until they look at the colours.
 *
 * A window's surface is named for the order of the channels in an integer, and Skia names its types for the order
 * of the BYTES, which on every machine the launcher runs on is the reverse. Get it wrong and red and blue swap,
 * which reads as a theme gone wrong rather than as a format nobody read.
 */
@Tag("integration")
class ColorTypeOfTest {

    @Test
    fun `a window that names its channels from the top is read as bytes from the bottom`() {
        assertEquals(ColorType.BGRA_8888, colorTypeOf(SDL_PIXELFORMAT_XRGB8888))
        assertEquals(ColorType.BGRA_8888, colorTypeOf(SDL_PIXELFORMAT_ARGB8888))
    }

    @Test
    fun `and the other order the same way round`() {
        assertEquals(ColorType.RGBA_8888, colorTypeOf(SDL_PIXELFORMAT_XBGR8888))
        assertEquals(ColorType.RGBA_8888, colorTypeOf(SDL_PIXELFORMAT_ABGR8888))
    }

    @Test
    fun `a format this cannot draw into is refused, not guessed at`() {
        val refused = assertFailsWith<IllegalStateException> { colorTypeOf(SDL_PIXELFORMAT_RGB565) }
        assertTrue("pixel format" in refused.message.orEmpty(), refused.message.orEmpty())
        assertTrue(SDL_PIXELFORMAT_RGB565.toString() in refused.message.orEmpty(), "it says which one")
    }
}
