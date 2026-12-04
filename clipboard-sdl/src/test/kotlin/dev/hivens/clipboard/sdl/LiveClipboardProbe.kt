package dev.hivens.clipboard.sdl

import dev.hivens.platform.sdl.SdlPlatform
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A real clipboard, on the desktop's own data device.
 *
 * A fixture could prove a string goes in and comes back out of a field. It could not prove that the string survives
 * the trip through the compositor, which is where an encoding is lost: the text here is Cyrillic on purpose, because
 * a path that mangles it carries ASCII perfectly.
 *
 * Opt-in, as the other live probes are, and it REPLACES whatever is on the clipboard of the session it runs in,
 * which is why it must be pointed at the nested one:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :clipboard-sdl:test --tests '*LiveClipboardProbe' -i
 * ```
 */
class LiveClipboardProbe {

    @Test
    fun `text goes to the desktop's clipboard and comes back as it was`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val sent = "Нексира: проверка буфера"
        val back = AtomicReference<String?>(null)
        val had = AtomicReference(false)
        val failure = AtomicReference<Throwable?>(null)

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val clipboard = SdlClipboard(platform)
                    clipboard.put(sent)
                    had.set(clipboard.hasText())
                    back.set(clipboard.text())
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 1_500, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("reaching the desktop's clipboard threw", it) }
        println("clipboard read back: ${back.get()}")
        assertTrue(had.get(), "the clipboard said it holds no text right after text was put on it")
        assertEquals(sent, back.get(), "what came back is not what went in")
    }
}
