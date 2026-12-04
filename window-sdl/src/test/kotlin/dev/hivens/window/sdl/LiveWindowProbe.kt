package dev.hivens.window.sdl

import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowRegion
import dev.hivens.window.api.WindowSpec
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A window opened against a real compositor, which no fixture stands in for: a window manager decides the size it
 * actually gives, when focus arrives and whether a borderless window is allowed at all.
 *
 * Opt-in, as the pump's probe is. Without `NEXIRA_SDL_PROBE` it does nothing, so CI never asks for a display.
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :window-sdl:test --tests '*LiveWindowProbe' -i
 * ```
 */
class LiveWindowProbe {

    @Test
    fun `a window opens, says what size it got, follows a resize and leaves when closed`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val opened = AtomicReference<dev.hivens.window.api.Window?>(null)
        val sized = AtomicBoolean(false)
        val resized = AtomicBoolean(false)
        val hitTests = AtomicInteger()
        val listedWhileOpen = AtomicInteger(-1)
        val listedAfterClose = AtomicInteger(-1)

        // Everything that touches a window belongs on the platform's thread, so the whole run is handed to it and
        // the test thread only waits for the loop to end.
        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = windows.open(
                    WindowSpec(title = "nexira-window-probe", width = 640, height = 400, chrome = WindowChrome.None),
                )
                opened.set(window)
                listedWhileOpen.set(windows.all.value.size)
                sized.set(window.state.value.width > 0 && window.state.value.height > 0)
                // A frame the interface draws: the top strip moves the window, the bottom right corner resizes it.
                window.hitTest { x, y ->
                    hitTests.incrementAndGet()
                    when {
                        y < 32 -> WindowRegion.Drag
                        x > 600 && y > 360 -> WindowRegion.BottomRight
                        else -> WindowRegion.Content
                    }
                }
                window.title("nexira-window-probe renamed")
                window.show(WindowVisibility.Normal)
                window.resize(900, 560)
            }
        }, 200, TimeUnit.MILLISECONDS)

        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = opened.get() ?: return@dispatch
                resized.set(window.state.value.width >= 880)
                window.close()
                listedAfterClose.set(windows.all.value.size)
            }
        }, 1_800, TimeUnit.MILLISECONDS)

        outside.schedule({ platform.stop() }, 2_600, TimeUnit.MILLISECONDS)
        platform.run()
        outside.shutdownNow()

        val window = opened.get()
        println("opened: ${window != null}, size at open: ${sized.get()}, after resize: ${resized.get()}")
        println("listed while open: ${listedWhileOpen.get()}, after close: ${listedAfterClose.get()}")
        println("hit tests the compositor asked: ${hitTests.get()}")

        val got = checkNotNull(window) { "no window opened" }
        assertTrue(sized.get(), "the window reported no size of its own after opening")
        assertEquals(1, listedWhileOpen.get(), "an open window is not in the list")
        assertEquals(0, listedAfterClose.get(), "a closed window stayed in the list")
        assertTrue(resized.get(), "the window did not follow a resize, state was ${got.state.value}")
    }
}
