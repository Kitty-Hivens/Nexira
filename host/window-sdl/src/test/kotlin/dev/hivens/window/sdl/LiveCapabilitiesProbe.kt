package dev.hivens.window.sdl

import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowSpec
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Tag

/**
 * Reads what a real compositor declares and opens a window after it, which shows that the probe's requests leave the
 * connection SDL draws on intact.
 *
 * Opt-in, like the other live probes: without `NEXIRA_SDL_PROBE` it does nothing. On stock Hyprland 0.57 it prints
 * maximize and fullscreen and no minimize.
 */
@Tag("integration")
class LiveCapabilitiesProbe {

    @Test
    fun `the declared actions are read and a window still opens and closes`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return
        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val allows = AtomicReference<Any?>(null)
        platform.main.dispatch(EmptyCoroutineContext) {
            val window = windows.open(WindowSpec(title = "capabilities probe", width = 320, height = 200))
            allows.set(window.state.value.allows)
            println("window allows: ${window.state.value.allows}")
            window.close()
            platform.stop()
        }
        platform.run()
        assertNotNull(allows.get())
    }
}
