package dev.hivens.platform.sdl

import dev.hivens.platform.api.PlatformEvent
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import org.junit.jupiter.api.Tag
import org.lwjgl.sdl.SDLVideo.SDL_CreateWindow
import org.lwjgl.sdl.SDLVideo.SDL_DestroyWindow
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_RESIZABLE
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The pump against a real windowing system, which nothing else here can stand in for: a window that is created,
 * focused and resized by a compositor reports what no fixture knows how to fake, and a loop that sleeps is only
 * sleeping if something is actually waiting on a socket.
 *
 * Opt-in. Without `NEXIRA_SDL_PROBE` set it does nothing, so an ordinary build and CI never ask for a display. Run
 * it against the nested compositor rather than a real session:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :platform-sdl:test --tests '*LivePumpProbe' -i
 * ```
 */
@Tag("integration")
class LivePumpProbe {

    @Test
    fun `the pump starts, reports what the compositor does, runs work on its thread and stops`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val seen = CopyOnWriteArrayList<PlatformEvent>()
        val frames = java.util.concurrent.atomic.AtomicInteger()
        val ranOnMain = java.util.concurrent.atomic.AtomicBoolean(false)
        val wasOnMainThread = java.util.concurrent.atomic.AtomicBoolean(false)

        platform.listen { seen.add(it) }
        platform.onFrame { frames.incrementAndGet() }

        val window = SDL_CreateWindow("nexira-pump-probe", 640, 400, SDL_WINDOW_RESIZABLE)
        check(window != 0L) { "no window" }

        // From another thread: the work has to land on the loop's thread, and the loop has to wake for it.
        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            CoroutineScope(platform.main).launch {
                wasOnMainThread.set(platform.onMain())
                ranOnMain.set(true)
            }
        }, 300, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.invalidate() }, 600, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 2_500, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()
        SDL_DestroyWindow(window)

        println("probe saw ${seen.size} events: " + seen.map { it::class.simpleName }.distinct())
        println("frames drawn: ${frames.get()}")

        assertTrue(ranOnMain.get(), "work handed to the platform's dispatcher never ran, so the loop did not wake")
        assertTrue(wasOnMainThread.get(), "the work ran, but not on the loop's thread")
        assertTrue(frames.get() >= 1, "invalidate asked for a frame and none was drawn")
        assertTrue(seen.isNotEmpty(), "a window was created and the compositor reported nothing about it")
        assertTrue(
            frames.get() < 50,
            "the loop drew ${frames.get()} frames in two and a half seconds while one was asked for: it is not sleeping",
        )
    }
}
