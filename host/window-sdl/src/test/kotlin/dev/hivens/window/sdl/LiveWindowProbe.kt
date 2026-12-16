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
import org.junit.jupiter.api.Tag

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
@Tag("integration")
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

    /**
     * Putting a window away to a tray icon and bringing it back, which only a compositor can answer: whether it comes
     * back standing the way it stood is the system's memory, not ours.
     *
     * It compares how the window stood before and after rather than asking for one particular standing, because a
     * compositor that lays windows out itself never says a window is maximised at all. Measured on Hyprland: a
     * window opened with [WindowVisibility.Maximized] fills the screen and is reported Normal throughout, since the
     * compositor tiled it and told the client nothing. That is the right answer there, and an assertion naming
     * Maximized would be testing the compositor rather than this promise.
     */
    @Test
    fun `a window is taken off the desktop and comes back as it was, and says which screen it is on`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val opened = AtomicReference<dev.hivens.window.api.Window?>(null)
        val screenAtOpen = AtomicReference<Long?>(null)
        val before = AtomicReference<String>("")
        val backOnScreen = AtomicBoolean(false)
        val whileAway = AtomicReference<String>("")
        val whenBack = AtomicReference<String>("")

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = windows.open(
                    WindowSpec(title = "nexira-away-probe", width = 640, height = 400, visibility = WindowVisibility.Maximized),
                )
                opened.set(window)
                screenAtOpen.set(window.state.value.display)
            }
        }, 200, TimeUnit.MILLISECONDS)

        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                before.set(opened.get()?.state?.value?.let { "${it.visibility} ${it.width}x${it.height}" }.orEmpty())
                opened.get()?.visible(false)
            }
        }, 1_000, TimeUnit.MILLISECONDS)

        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                whileAway.set(opened.get()?.state?.value.toString())
                opened.get()?.visible(true)
            }
        }, 1_800, TimeUnit.MILLISECONDS)

        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val state = opened.get()?.state?.value
                whenBack.set(state?.let { "${it.visibility} ${it.width}x${it.height}" }.orEmpty())
                backOnScreen.set(state?.visible == true)
                opened.get()?.close()
            }
        }, 2_600, TimeUnit.MILLISECONDS)

        outside.schedule({ platform.stop() }, 3_200, TimeUnit.MILLISECONDS)
        platform.run()
        outside.shutdownNow()

        println("screen at open: ${screenAtOpen.get()}")
        println("before: ${before.get()}")
        println("while away: ${whileAway.get()}")
        println("when back:  ${whenBack.get()}")

        assertTrue(screenAtOpen.get() != null, "the window did not say which screen it was on")
        assertTrue("visible=false" in whileAway.get(), "the window was not taken off the desktop")
        assertTrue(backOnScreen.get(), "the window did not come back onto the desktop")
        assertEquals(before.get(), whenBack.get(), "the window came back standing differently from how it was put away")
    }
}
