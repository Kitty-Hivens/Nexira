package dev.hivens.bench

import dev.hivens.draw.gl.GlDrawTargets
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.sound.SoundMixer
import dev.hivens.sound.api.SoundOut
import dev.hivens.sound.systemLines
import dev.hivens.textinput.sdl.SdlTextInput
import dev.hivens.toolkit.api.ToolkitRoot
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.village.VillageSource
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.sdl.SdlWindows
import java.time.Duration
import java.time.LocalDateTime
import kotlin.coroutines.EmptyCoroutineContext

/**
 * The bench on the SDL host, which is the first thing in this tree that the host actually carries.
 *
 * The same [Bench] the AWT entry point draws, in a window the launcher's own contracts opened. Nothing of the
 * interface changes, and that is the claim being tested: a toolkit is chosen, and what is drawn goes on being
 * ordinary Compose. The AWT entry point stays beside it on purpose, so the two can be put next to each other and the
 * cost of a frame compared, which is what the whole move was decided on.
 *
 * It is an assembly rather than a module: it names every provider it wants, the way a launcher's assembly will, and
 * nothing names it back.
 *
 * ```
 * ./gradlew :dev-tools:interface-bench:runSdl
 * ```
 *
 * Takes the same arguments as the AWT bench: `--at=`, `--open=`, `--mute`.
 */
fun main(args: Array<String>) {
    val start = args.firstOrNull { it.startsWith("--at=") }?.removePrefix("--at=")?.let(LocalDateTime::parse)
    val open = args.firstOrNull { it.startsWith("--open=") }?.removePrefix("--open=") ?: NOTHING
    val began = LocalDateTime.now()
    val clock: () -> LocalDateTime = if (start == null) LocalDateTime::now else { { start.plus(Duration.between(began, LocalDateTime.now())) } }
    VillageSource.clock = clock
    val mixer = if ("--mute" in args) null else SoundMixer(systemLines())

    val platform = SdlPlatform.start()
    val windows = SdlWindows(platform)
    val typing = SdlTextInput(platform)
    var root: ToolkitRoot? = null

    // Everything that touches a window goes on the platform's thread, and run() below is what turns it. Queueing the
    // opening rather than doing it here is what lets the loop own the thread from the first line.
    platform.main.dispatch(EmptyCoroutineContext) {
        val window = windows.open(
            WindowSpec(
                title = "Nexira interface bench (SDL)",
                width = 1600,
                height = 900,
                minWidth = 960,
                minHeight = 540,
                chrome = WindowChrome.System,
                surface = WindowSurface.OpenGL,
                visibility = WindowVisibility.Maximized,
            ),
        )
        // At the size the compositor gave, not the size asked for: a surface smaller than the window's framebuffer
        // draws into a corner of it, which reads as nothing having been drawn at all.
        val gave = window.state.value
        val target = GlDrawTargets().open(window.handle.id, gave.width, gave.height)
        val running = ComposeToolkit(platform).open(
            window,
            target,
            ComposeUi { Bench(clock, openAtStart = open, sound = mixer ?: SoundOut.Silent) },
        )
        root = running

        platform.listen { event ->
            if (event.window != null && event.window != window.handle) return@listen
            running.deliver(event)
            // Closing the window closes the bench: nothing else owns a window here, so there is nothing to go back to.
            if (event is PlatformEvent.CloseRequested || event is PlatformEvent.QuitRequested) platform.stop()
        }
        platform.onFrame { nanos ->
            running.draw(nanos)
            // Where the interface wants typing, the system is told. The two know nothing of each other and meet on
            // the platform's own words, which is the whole shape of the host.
            val caret = running.caret.value
            if (caret == null) typing.stop(window.handle) else typing.start(window.handle, caret)
        }
        platform.invalidate()
    }

    platform.run()
    root?.close()
    mixer?.close()
}
