package dev.hivens.draw.gl

import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.sdl.SdlWindows
import org.jetbrains.skia.Color
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * Skia drawing into a real window through a real GL context, which is the whole point of this provider and the one
 * thing no fixture can stand in for: a driver that refuses the context, a stencil buffer the window did not get or
 * an origin the wrong way up all look like working code until a frame is actually asked for.
 *
 * Opt-in, as the other live probes are:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :draw-target-gl:test --tests '*LiveDrawProbe' -i
 * ```
 */
@Tag("integration")
class LiveDrawProbe {

    @Test
    fun `a window gets a GL context, Skia draws into it, and a resize is followed`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val drawn = AtomicInteger()
        val failure = AtomicReference<Throwable?>(null)
        val sizeAfterResize = AtomicReference("")

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                runCatching {
                    val window = windows.open(
                        WindowSpec(
                            title = "nexira-draw-probe",
                            width = 480,
                            height = 320,
                            surface = WindowSurface.OpenGL,
                            visibility = WindowVisibility.Normal,
                        ),
                    )
                    // At the size the compositor actually gave, not the size asked for. A surface smaller than the
                    // window's framebuffer still draws, into a corner of it, which looks like nothing was drawn at
                    // all until somebody goes looking in the other corner.
                    val gave = window.state.value
                    val target = GlDrawTargets().open(window.handle.id, gave.width, gave.height)
                    // Three frames of something that would show a wrong origin or a missing stencil: a band across
                    // the top and a clipped circle under it.
                    repeat(3) { n ->
                        target.frame { canvas ->
                            canvas.drawRect(Rect.makeXYWH(0f, 0f, target.width.toFloat(), 48f), Paint().apply { color = Color.makeRGB(40, 60, 110) })
                            canvas.save()
                            canvas.clipRect(Rect.makeXYWH(20f, 80f, 200f, 120f))
                            canvas.drawCircle(120f, 140f, 90f, Paint().apply { color = Color.makeRGB(220, 170, 90) })
                            canvas.restore()
                            drawn.incrementAndGet()
                        }
                        if (n == 1) {
                            target.resize(gave.width / 2, gave.height / 2)
                            sizeAfterResize.set("${target.width}x${target.height}")
                        }
                    }
                    target.close()
                    window.close()
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 2_200, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("drawing through the GL target threw", it) }
        println("frames drawn: ${drawn.get()}, size after resize: ${sizeAfterResize.get()}")
        assertTrue(drawn.get() >= 3, "only ${drawn.get()} frames reached the canvas")
        assertTrue(sizeAfterResize.get().isNotEmpty(), "the target never reported a size after the resize")
        assertTrue(
            sizeAfterResize.get() != "${'$'}{drawn.get()}",
            "the target did not follow the resize, it says ${'$'}{sizeAfterResize.get()}",
        )
    }
}
