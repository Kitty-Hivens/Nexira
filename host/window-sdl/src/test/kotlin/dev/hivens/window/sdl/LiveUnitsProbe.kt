package dev.hivens.window.sdl

import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.FrameArea
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.WindowSpec
import org.junit.jupiter.api.Tag
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayContentScale
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayForWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowDisplayScale
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowPixelDensity
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowSize
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowSizeInPixels
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_MOTION
import org.lwjgl.sdl.SDLEvents.SDL_PushEvent
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.system.MemoryStack
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Which UNITS a window speaks in, measured against a real compositor on a screen that scales.
 *
 * This cannot be answered by reasoning about the code and it cannot be answered on an unscaled screen, where every
 * unit happens to be every other unit. A windowing system has two of them: the desktop's own, which is what a window
 * is asked for and what a pointer is reported in, and the screen's pixels, which is what is drawn. They are the same
 * number on an ordinary screen and differ by the screen's scale on a dense one, so a launcher that mixes them is
 * correct on the machine it was written on and wrong on every Retina Mac and every scaled desktop.
 *
 * It asserts nothing. The numbers are the point, and which of them is right is a decision about the contract rather
 * than something a windowing system can be wrong about. Run it on a scaled screen or it proves nothing:
 * ```
 * swaymsg output HEADLESS-1 mode 2560x1440 scale 2
 * XDG_RUNTIME_DIR=/run/user/1000/nxsway WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :window-sdl:test --tests '*LiveUnitsProbe' -i
 * ```
 * and drive a press at a known place from outside while it runs:
 * ```
 * swaymsg seat seat0 cursor set 100 100
 * swaymsg seat seat0 cursor press button1
 * ```
 */
@Tag("integration")
class LiveUnitsProbe {

    @Test
    fun `what a window is asked for, what it reports, and what a pointer is reported in`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val opened = AtomicReference<dev.hivens.window.api.Window?>(null)
        val lastMove = AtomicReference("nothing moved over the window")
        val lastPress = AtomicReference("nothing was pressed in the window")
        val lastHitTest = AtomicReference("the compositor asked about no point")
        val asked = 640 to 400

        platform.listen { event ->
            when (event) {
                is PlatformEvent.PointerMoved -> lastMove.set("${event.x} x ${event.y}")
                is PlatformEvent.PointerButtonChanged -> lastPress.set("${event.x} x ${event.y} down=${event.down}")
                else -> Unit
            }
        }

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = windows.open(
                    WindowSpec(
                        title = "nexira-units-probe",
                        width = asked.first,
                        height = asked.second,
                        chrome = WindowChrome.Own,
                    ),
                )
                opened.set(window)
                // Read the INSTANT the window exists, which is the question the creation path turns on: a size asked
                // for in pixels can only be turned into the desktop's units with this number, and if the system does
                // not know it yet then nothing can be converted before the window is made.
                val fresh = SDL_GetWindowFromID(window.handle.id.toInt())
                println("pixel density the moment the window exists: ${SDL_GetWindowPixelDensity(fresh)}")
                println("display scale the moment the window exists: ${SDL_GetWindowDisplayScale(fresh)}")
                // Asked of the content only inside a bar, so the whole window is one.
                window.frame(FramePart("all", FrameArea(0f, 0f, 100_000f, 100_000f)))
                window.takesPress { x, y ->
                    lastHitTest.set("$x x $y")
                    true
                }
            }
        }, 200, TimeUnit.MILLISECONDS)

        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = opened.get() ?: return@dispatch
                val pointer = SDL_GetWindowFromID(window.handle.id.toInt())
                val screens = platform.displays()
                MemoryStack.stackPush().use { stack ->
                    val pointWidth = stack.mallocInt(1)
                    val pointHeight = stack.mallocInt(1)
                    val pixelWidth = stack.mallocInt(1)
                    val pixelHeight = stack.mallocInt(1)
                    SDL_GetWindowSize(pointer, pointWidth, pointHeight)
                    SDL_GetWindowSizeInPixels(pointer, pixelWidth, pixelHeight)
                    println("--- units ---")
                    println("screens: " + screens.joinToString { "${it.name} scale ${it.scale} bounds ${it.bounds}" })
                    println("asked for:                 ${asked.first} x ${asked.second}")
                    println("window says points:        ${pointWidth[0]} x ${pointHeight[0]}")
                    println("window says pixels:        ${pixelWidth[0]} x ${pixelHeight[0]}")
                    println("window pixel density:      ${SDL_GetWindowPixelDensity(pointer)}")
                    println("window display scale:      ${SDL_GetWindowDisplayScale(pointer)}")
                    println("display content scale:     ${SDL_GetDisplayContentScale(SDL_GetDisplayForWindow(pointer))}")
                    println("the contract's own state:  ${window.state.value.width} x ${window.state.value.height}")
                    println("the contract's own scale:  ${window.state.value.scale}")
                    println("pointer moved to:          ${lastMove.get()}")
                    println("pointer pressed at:        ${lastPress.get()}")
                    println("hit test asked about:      ${lastHitTest.get()}")
                    println("-------------")
                }
                window.close()
            }
        }, 6_000, TimeUnit.MILLISECONDS)

        outside.schedule({ platform.stop() }, 6_600, TimeUnit.MILLISECONDS)
        platform.run()
        outside.shutdownNow()
    }

    /**
     * A pointer reported at a known place arrives in the contract's own units, measured against a real screen that
     * scales.
     *
     * The event is pushed onto the windowing system's own queue rather than driven by a cursor, because a headless
     * compositor has no pointer to drive and because what is being checked is the translation and not the
     * compositor: a pushed event goes through the same single path every real one does. What makes the check worth
     * anything is the SCREEN being real and scaled, since that is where the number to convert by comes from.
     *
     * On an ordinary screen this proves nothing, and says so rather than passing quietly.
     */
    @Test
    fun `a pointer arrives in pixels, whatever units the system reported it in`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val seen = AtomicReference<Pair<Float, Float>?>(null)
        val density = AtomicReference(1f)
        val atX = 100f
        val atY = 50f

        platform.listen { event ->
            if (event is PlatformEvent.PointerMoved) seen.set(event.x to event.y)
        }

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
                val window = windows.open(WindowSpec(title = "nexira-pointer-units", width = 640, height = 400))
                val pointer = SDL_GetWindowFromID(window.handle.id.toInt())
                density.set(SDL_GetWindowPixelDensity(pointer))
                val event = SDL_Event.calloc()
                try {
                    event.type(SDL_EVENT_MOUSE_MOTION)
                    event.motion().windowID(window.handle.id.toInt())
                    event.motion().x(atX)
                    event.motion().y(atY)
                    SDL_PushEvent(event)
                } finally {
                    event.free()
                }
            }
        }, 200, TimeUnit.MILLISECONDS)

        outside.schedule({ platform.stop() }, 2_000, TimeUnit.MILLISECONDS)
        platform.run()
        outside.shutdownNow()

        val got = seen.get()
        val scale = density.get()
        println("the system was told $atX x $atY at density $scale, the contract reported $got")
        assertNotNull(got, "no pointer event came back at all")
        assertTrue(scale > 1f, "this screen does not scale, so it cannot tell the two units apart: run it on one that does")
        assertEquals(atX * scale, got.first, "the pointer's x did not arrive in the window's pixels")
        assertEquals(atY * scale, got.second, "the pointer's y did not arrive in the window's pixels")
    }
}
