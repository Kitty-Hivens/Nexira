package dev.hivens.bench

import dev.hivens.miniapp.miniApp
import dev.hivens.sound.SoundMixer
import dev.hivens.sound.api.SoundOut
import dev.hivens.sound.audioLines
import dev.hivens.village.VillageSource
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
 * What it stands on is [miniApp], the small application every bench here is drawn in, so this names no window, no
 * provider and no loop.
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
    val mixer = if ("--mute" in args) null else SoundMixer(audioLines())

    miniApp("Nexira interface bench (SDL)") { Bench(clock, openAtStart = open, sound = mixer ?: SoundOut.Silent) }

    mixer?.close()
}
