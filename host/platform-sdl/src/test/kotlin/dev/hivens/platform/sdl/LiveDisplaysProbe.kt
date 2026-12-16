package dev.hivens.platform.sdl

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * What the screens really are, which only a windowing system can say.
 *
 * A fixture can prove the list is read in order. It cannot prove that the usable area is smaller than the screen
 * where a panel sits on it, that a dense screen reports a scale above one, that the pixels it holds per unit are
 * reported at all, or that exactly one screen is the main one. Those are the answers a window opening where it was left depends on.
 *
 * Opt-in, as the other live probes are:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :platform-sdl:test --tests '*LiveDisplaysProbe' -i
 * ```
 */
@Tag("integration")
class LiveDisplaysProbe {

    @Test
    fun `the screens answer with their bounds, usable area, scale and pixel density`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val seen = AtomicReference<List<String>>(emptyList())
        val failure = AtomicReference<Throwable?>(null)
        val count = AtomicReference(0)
        val primaries = AtomicReference(0)
        val sane = AtomicReference(false)

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val displays = platform.displays()
                    count.set(displays.size)
                    primaries.set(displays.count { it.primary })
                    seen.set(
                        displays.map {
                            "${it.name} ${it.bounds} work=${it.workArea} scale=${it.scale}" +
                                " pixels=${it.pixelDensity} ${it.refreshHz} Hz primary=${it.primary}"
                        },
                    )
                    // The usable area is inside the screen it belongs to, always: a panel takes from it, nothing
                    // adds to it. A provider that mixed the two rectangles up would show exactly here.
                    sane.set(
                        displays.all {
                            it.bounds.width > 0 && it.bounds.height > 0 &&
                                it.workArea.width in 1..it.bounds.width && it.workArea.height in 1..it.bounds.height &&
                                it.scale > 0f && it.pixelDensity > 0f
                        },
                    )
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 1_500, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("asking the windowing system for its screens threw", it) }
        seen.get().forEach(::println)
        assertTrue(count.get() > 0, "the windowing system reported no screen at all")
        assertTrue(sane.get(), "a screen reported a usable area that is not inside it, or a scale or pixel density of zero")
        assertTrue(primaries.get() == 1, "exactly one screen is the main one, this said ${primaries.get()}")
    }
}
