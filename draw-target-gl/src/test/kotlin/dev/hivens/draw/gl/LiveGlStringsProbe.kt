package dev.hivens.draw.gl

import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLInit.SDL_INIT_VIDEO
import org.lwjgl.sdl.SDLInit.SDL_Init
import org.lwjgl.sdl.SDLInit.SDL_Quit
import org.lwjgl.sdl.SDLVideo.SDL_CreateWindow
import org.lwjgl.sdl.SDLVideo.SDL_DestroyWindow
import org.lwjgl.sdl.SDLVideo.SDL_GL_CreateContext
import org.lwjgl.sdl.SDLVideo.SDL_GL_DestroyContext
import org.lwjgl.sdl.SDLVideo.SDL_GL_GetProcAddress
import org.lwjgl.sdl.SDLVideo.SDL_GL_MakeCurrent
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_HIDDEN
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_OPENGL
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import kotlin.test.Test

/**
 * What this machine's OpenGL actually ANSWERS, read before anything is handed to Skia.
 *
 * Written because the launcher died on a virtual X server inside Skia's own assembly of its interface, walking into
 * a string that was not there, and twice I guessed at which string and was wrong twice. A guess costs a build and a
 * run; this costs the same and answers instead. It asks the same questions Skia asks, in the same order, through the
 * same loader, and prints what comes back.
 *
 * ```
 * NEXIRA_SDL_PROBE=1 xvfb-run -a ./gradlew :draw-target-gl:test --tests '*LiveGlStringsProbe' -i
 * ```
 */
class LiveGlStringsProbe {

    @Test
    fun `what this machine answers about its OpenGL`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        check(SDL_Init(SDL_INIT_VIDEO)) { "SDL did not start: ${SDL_GetError()}" }
        try {
            println("video driver: ${SDL_GetCurrentVideoDriver()}")
            val window = SDL_CreateWindow("", 1, 1, SDL_WINDOW_OPENGL or SDL_WINDOW_HIDDEN)
            check(window != 0L) { "no window: ${SDL_GetError()}" }
            try {
                val context = SDL_GL_CreateContext(window)
                check(context != 0L) { "no context: ${SDL_GetError()}" }
                try {
                    println("made current: ${SDL_GL_MakeCurrent(window, context)}")
                    println("glGetString  resolves: ${SDL_GL_GetProcAddress("glGetString") != 0L}")
                    println("glGetStringi resolves: ${SDL_GL_GetProcAddress("glGetStringi") != 0L}")
                    println("glGetIntegerv resolves: ${SDL_GL_GetProcAddress("glGetIntegerv") != 0L}")
                    println("GL_VERSION:    ${quoted(glString(GL_VERSION))}")
                    println("GL_VENDOR:     ${quoted(glString(GL_VENDOR))}")
                    println("GL_RENDERER:   ${quoted(glString(GL_RENDERER))}")
                    val extensions = glString(GL_EXTENSIONS)
                    println("GL_EXTENSIONS: ${if (extensions == null) "NOTHING, which is what Skia walks into" else "${extensions.length} characters"}")
                } finally {
                    SDL_GL_DestroyContext(context)
                }
            } finally {
                SDL_DestroyWindow(window)
            }
        } finally {
            SDL_Quit()
        }
    }

    private fun quoted(s: String?) = if (s == null) "NOTHING" else "\"$s\""

    /** One of OpenGL's own strings, asked for the way Skia asks: through the loader the windowing system gives. */
    private fun glString(name: Int): String? {
        val fn = SDL_GL_GetProcAddress("glGetString")
        if (fn == 0L) return null
        val handle = Linker.nativeLinker().downcallHandle(
            MemorySegment.ofAddress(fn),
            FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_INT),
        )
        val answer = handle.invokeExact(name) as MemorySegment
        if (answer.address() == 0L) return null
        return answer.reinterpret(Long.MAX_VALUE).getString(0)
    }

    private companion object {
        const val GL_VENDOR = 0x1F00
        const val GL_RENDERER = 0x1F01
        const val GL_VERSION = 0x1F02
        const val GL_EXTENSIONS = 0x1F03
    }
}
