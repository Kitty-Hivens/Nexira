package dev.hivens.input.sdl

import dev.hivens.input.api.Pointer
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.sdl.SdlWindows
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * Reading real devices through a real window, which is the only honest check of this provider.
 *
 * A fixture can prove the table maps a key to a place. It cannot prove that the place is where SDL keeps that key's
 * state, that the pointer is reported in the window's own pixels, or that taking the pointer is a thing this
 * compositor allows. Those are answered by asking SDL, with a window open, or not at all.
 *
 * Opt-in, as the other live probes are, and run against the nested compositor rather than somebody's own screen:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :input-sdl:test --tests '*LiveInputProbe' -i
 * ```
 */
@Tag("integration")
class LiveInputProbe {

    @Test
    fun `the keyboard and the pointer answer through a real window`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val failure = AtomicReference<Throwable?>(null)
        val held = AtomicReference<Set<PlatformKey>>(emptySet())
        val where = AtomicReference<Pointer?>(null)
        val took = AtomicReference<Boolean?>(null)
        val gaveBack = AtomicReference<Boolean?>(null)
        val stateRead = AtomicReference(false)

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val window = windows.open(
                        WindowSpec(title = "nexira-input-probe", width = 700, height = 460, visibility = WindowVisibility.Normal),
                    )
                    val input = SdlInput(platform)
                    // Nothing is being pressed by anybody, so the answer is the empty set rather than a failure. That
                    // it answered at all is what proves the state array was read, since a null would answer empty too.
                    held.set(input.keysDown())
                    stateRead.set(!input.isDown(PlatformKey.A) && !input.isDown(PlatformKey.Unknown))
                    where.set(input.pointer(window.handle))
                    // A compositor may refuse to hand over the pointer, which is its right. What must hold either way
                    // is that asking afterwards agrees with what happened, rather than with what was asked for.
                    input.capture(window.handle, true)
                    took.set(input.captured(window.handle))
                    input.capture(window.handle, false)
                    gaveBack.set(input.captured(window.handle))
                    window.close()
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, 2_000, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("reading the input devices on the SDL host threw", it) }
        println("keys held: ${held.get()}, pointer: ${where.get()}")
        println("pointer taken: ${took.get()}, given back: ${gaveBack.get()}")

        assertTrue(stateRead.get(), "the keyboard state was not readable, so nothing here could answer")
        assertEquals(emptySet(), held.get(), "keys read as held while nobody was pressing any")
        assertTrue(where.get() != null, "the pointer answered nothing")
        // Giving it back has to work wherever taking it did. A compositor that refuses to take it leaves both false,
        // which is a refusal and not a failure; one that takes it and will not give it back is a trapped pointer.
        assertEquals(false, gaveBack.get(), "the pointer was taken and not given back")
    }
}
