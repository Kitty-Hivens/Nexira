package dev.hivens.bench

import dev.hivens.app.windows.AppWindows
import dev.hivens.audio.libsound.LibsoundOutput
import dev.hivens.draw.gl.GlDrawTargets
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.sound.SoundMixer
import dev.hivens.sound.api.SoundOut
import dev.hivens.sound.audioLines
import dev.hivens.textinput.sdl.SdlTextInput
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.village.VillageSource
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.sdl.SdlWindows
import java.time.Duration
import java.time.LocalDateTime

/**
 * The bench on the SDL host, which is the first thing in this tree that the host actually carries.
 *
 * The same [Bench] the AWT entry point draws, in a window the launcher's own contracts opened. Nothing of the
 * interface changes, and that is the claim being tested: a toolkit is chosen, and what is drawn goes on being
 * ordinary Compose. The AWT entry point stays beside it on purpose, so the two can be put next to each other and the
 * cost of a frame compared, which is what the whole move was decided on.
 *
 * It is an assembly rather than a module: it names every provider it wants, the way a launcher's assembly will, and
 * nothing names it back. What it does NOT do any more is run the loop itself. Pumping, routing an event to a window,
 * drawing, telling the system where typing is and ending when the window closes are what every consumer of the host
 * would otherwise write again, and they live in `:app-windows`.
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
    val output = if ("--mute" in args) null else LibsoundOutput()
    val mixer = output?.let { SoundMixer(audioLines(it)) }

    val platform = SdlPlatform.start()
    val app = AppWindows(
        platform = platform,
        windows = SdlWindows(platform),
        targets = GlDrawTargets(),
        toolkit = ComposeToolkit(platform),
        typing = SdlTextInput(platform),
    )

    app.run {
        open(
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
            ComposeUi { Bench(clock, openAtStart = open, sound = mixer ?: SoundOut.Silent) },
        )
    }

    mixer?.close()
    output?.close()
}
