package dev.hivens.clipboard.sdl

import dev.hivens.platform.sdl.SdlPlatform
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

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
@Tag("integration")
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

    /**
     * What a read costs on the thread the pump runs on, which is the one that draws every window.
     *
     * The question it answers: X11 and Wayland keep no clipboard of their own, so a read is the owning application
     * being asked for the bytes. If that round trip is slow, a paste holds up the whole interface, and nothing above
     * can help because the call belongs on this one thread. Nobody here had measured it, so the launcher's clipboard
     * design was being argued from protocol knowledge rather than from a number.
     *
     * Reads only. It puts nothing on the clipboard, so it does not disturb the session it runs in and can be pointed
     * at a live desktop with whatever is on it.
     */
    @Test
    fun `what a clipboard read costs on the pump's thread`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val said = AtomicReference<String?>(null)
        val failure = AtomicReference<Throwable?>(null)

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val clipboard = SdlClipboard(platform)
                    // One of each first, because the first call of anything pays for what it loads.
                    clipboard.hasText()
                    clipboard.text()
                    val asked = LongArray(20) { timed { clipboard.hasText() } }
                    val read = LongArray(20) { timed { clipboard.text() } }
                    said.set(
                        "hasText  " + report(asked) + "\n" +
                            "text     " + report(read) + "\n" +
                            "held     " + (clipboard.text()?.length ?: 0) + " characters",
                    )
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 2_500, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("reading the desktop's clipboard threw", it) }
        println("=== a clipboard read on the pump's thread ===")
        println(said.get())
    }

    private inline fun timed(body: () -> Unit): Long {
        val started = System.nanoTime()
        body()
        return System.nanoTime() - started
    }

    private fun report(times: LongArray): String {
        val sorted = times.sorted()
        fun us(n: Long) = "%.1f".format(n / 1000.0)
        return "best ${us(sorted.first())}us  median ${us(sorted[sorted.size / 2])}us  worst ${us(sorted.last())}us"
    }
}
