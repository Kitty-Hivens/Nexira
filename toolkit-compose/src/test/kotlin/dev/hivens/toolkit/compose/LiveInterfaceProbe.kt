package dev.hivens.toolkit.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.draw.gl.GlDrawTargets
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.toolkit.api.CaretArea
import dev.hivens.toolkit.api.ToolkitRoot
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.sdl.SdlWindows
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The whole host, end to end: an SDL3 window, a GL context, Skia, and a Compose interface in it taking real events.
 *
 * This is the one check no fixture replaces. The frame test proves Compose draws; this proves it draws THROUGH the
 * stack the launcher will actually run on, where the graphics context belongs to a thread, the events come off one
 * pump, and a resize arrives from a window manager rather than from a call.
 *
 * Opt-in, as the other live probes are, and run against the nested compositor rather than somebody's own screen:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :toolkit-compose:test --tests '*LiveInterfaceProbe' -i
 * ```
 */
class LiveInterfaceProbe {

    @Test
    fun `a Compose interface runs in an SDL window and follows its events`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return

        val platform = SdlPlatform.start()
        val driver = platform.windowingSystem
        val windows = SdlWindows(platform)
        val frames = AtomicInteger()
        val failure = AtomicReference<Throwable?>(null)
        val root = AtomicReference<ToolkitRoot?>(null)
        val seen = ConcurrentHashMap<String, Int>()
        val state = AtomicReference("")
        // Read while the interface RUNS, not after it stops. The caret belongs to an input method session, and the
        // session ends with the window: reading it afterwards reads the shutdown, which is how this probe first
        // reported a working host as broken.
        val caret = AtomicReference<CaretArea?>(null)

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val window = windows.open(
                        WindowSpec(
                            title = "nexira-toolkit-probe",
                            width = 900,
                            height = 600,
                            surface = WindowSurface.OpenGL,
                            visibility = WindowVisibility.Normal,
                        ),
                    )
                    // At the size the compositor gave, not the size asked for: a surface smaller than the window's
                    // framebuffer draws into a corner of it, which looks like nothing was drawn at all.
                    val gave = window.state.value
                    val target = GlDrawTargets().open(window.handle.id, gave.width, gave.height)
                    val running = ComposeToolkit(platform).open(window, target, ComposeUi { ProbeInterface() })
                    root.set(running)
                    platform.listen { event ->
                        seen.merge(event::class.simpleName ?: "?", 1, Int::plus)
                        if (event.window == null || event.window == window.handle) running.deliver(event)
                    }
                    platform.onFrame { nanos ->
                        running.draw(nanos)
                        frames.incrementAndGet()
                        state.set(window.state.value.toString())
                        running.caret.value?.let(caret::set)
                    }
                    platform.invalidate()
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)
        // Long enough to prove the interface lives, and longer when somebody wants to look at it or photograph it.
        val hold = System.getenv("NEXIRA_SDL_PROBE_HOLD")?.toLongOrNull()?.coerceIn(1_000L, 120_000L) ?: 3_400L
        // Asks for frames for a while, so an interface that only ever draws once is told apart from one that lives.
        for (at in 400L until hold step 200L) outside.schedule({ platform.invalidate() }, at, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, hold, TimeUnit.MILLISECONDS)

        platform.run()
        outside.shutdownNow()
        root.get()?.close()

        failure.get()?.let { throw AssertionError("running a Compose interface on the SDL host threw", it) }
        // Named rather than inferred. "Native Wayland" is the whole reason for the host move, and an SDL that fell
        // back to X11 would still open a window, still draw and still pass every assertion below.
        println("windowing system: $driver")
        println("frames drawn: ${frames.get()}, caret while running: ${caret.get()}")
        println("window state: ${state.get()}")
        println("events seen: ${seen.toSortedMap()}")
        assertTrue(frames.get() >= 3, "only ${frames.get()} frames were drawn")
        // The whole point of the host move. An SDL that fell back to X11 would open a window, draw into it and pass
        // every other assertion here, so the one thing it cannot be allowed to do quietly is fall back.
        if (System.getenv("WAYLAND_DISPLAY") != null) {
            assertEquals("wayland", driver, "SDL fell back to $driver on a Wayland session, so this is XWayland again")
        }
        assertTrue(
            caret.get() != null,
            "the focused text field never reported a caret, so an input method would have nowhere to put its candidates",
        )
    }
}

/** Something with text in it, because text is where a host's input path either works or quietly does not. */
@Composable
private fun ProbeInterface() {
    Box(Modifier.fillMaxSize().background(Color(0xFF101018))) {
        val typed = rememberTextFieldState()
        val focus = remember { FocusRequester() }
        Column(Modifier.align(Alignment.Center).background(Color(0xCC202038)).padding(24.dp)) {
            BasicText("Compose on SDL3", style = TextStyle(color = Color.White, fontSize = 22.sp))
            BasicTextField(
                state = typed,
                textStyle = TextStyle(color = Color.White, fontSize = 26.sp),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier
                    .padding(top = 12.dp)
                    .border(2.dp, Color.White)
                    .padding(10.dp)
                    .focusRequester(focus),
            )
        }
        // Once, and never again. Asking a second time tears down the input method session the first one started,
        // which is worth knowing: a focus request is not idempotent here.
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
