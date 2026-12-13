package dev.hivens.ui.bootstrap

import dev.hivens.files.writeUtf8
import dev.hivens.input.api.Input
import dev.hivens.platform.api.PlatformKey
import java.nio.file.Files
import java.nio.file.Path

/**
 * Resolution, before the services, of "boot straight into recovery instead of the shell",
 * for the case where the launcher starts wrong but does not crash (a corrupt
 * layout, a module that hangs a surface) -- so the crash-loop latch never fires.
 * Any of three signals enters recovery:
 *   - the NEXIRA_RECOVERY env var (a truthy value),
 *   - the --recovery program argument,
 *   - a one-shot marker file written by the in-app "restart into recovery"
 *     action, consumed (deleted) here so it fires exactly once.
 * Defensive by construction: a read failure just means "no recovery".
 */
object RecoveryEntry {

    /**
     * The one-shot marker under the data directory: "boot into recovery once", written by the in-app restart action
     * and consumed here. This is the only thing that writes it or reads it, so the name is its own.
     */
    const val MARKER_FILE: String = "recovery.request"

    private val TRUTHY = setOf("1", "true", "yes", "on")

    fun resolve(dataDir: Path, args: Array<String>, holdKey: () -> Boolean = ::shiftHeld): Boolean {
        val fromEnv = System.getenv("NEXIRA_RECOVERY")?.trim()?.lowercase() in TRUTHY
        val fromArg = args.any { it == "--recovery" }
        // Always consume the marker (clears a stale one) before short-circuiting.
        val fromMarker = consumeMarker(dataDir)
        if (fromEnv || fromArg || fromMarker) return true
        return holdKey()
    }

    /**
     * Whether a shift key is held as the launcher starts, asked of the input contract rather than of a windowing
     * system this has no business naming. It used to open an X connection of its own through libX11, which answered
     * nothing at all on a Wayland session without XWayland: a client cannot ask what is held before it has a surface
     * in the focus, by design, and there is no protocol that lets it.
     *
     * Asked after the windowing system is open, which is where [resolve] is called from, and false where the
     * assembly brought no provider.
     */
    private fun shiftHeld(): Boolean = runCatching { Input.found?.isDown(PlatformKey.Shift) }.getOrNull() ?: false

    /** Arm the next boot to enter recovery -- the in-app "restart into recovery" writes
     *  this, then relaunches; [resolve] consumes it on the fresh process. */
    fun requestOnNextBoot(dataDir: Path) {
        val _ = runCatching { writeUtf8(dataDir.resolve(MARKER_FILE), "") }
    }

    /** True if the marker existed; delete it so recovery fires once, not every boot. */
    private fun consumeMarker(dataDir: Path): Boolean = runCatching {
        val marker = dataDir.resolve(MARKER_FILE)
        if (Files.isRegularFile(marker)) {
            Files.deleteIfExists(marker)
            true
        } else {
            false
        }
    }.getOrDefault(false)
}
