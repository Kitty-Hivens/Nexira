package dev.hivens.ui.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogType

/**
 * The console commands the host answers, which the console module cannot: the developer overlay's toggle and a restart
 * of the launcher. The console's own, `help` and the memory commands among them, are the module's.
 */
object ConsoleCommands {

    /**
     * [debugOverlayToggle] is null on a build without the debug overlay, and its
     * command is then absent rather than present and inert.
     *
     * [launcherIsBusy] and [restartWorld] are passed in rather than reached for
     * so the commands stay callable from a test that would rather not end the
     * process it is running in. [restartWorld] returns false when there is no
     * relaunchable binary, and on success it does not return at all.
     *
     * [launcherIsBusy] must cover the whole launch, not just a game that is
     * already up. The game's input attaches when the process spawns, so a check
     * built on it would call a two gigabyte install "idle" and let the restart
     * take the half-written pack directory with it.
     */
    fun host(
        debugOverlayToggle: (() -> Unit)? = null,
        launcherIsBusy: () -> Boolean = { false },
        restartWorld: () -> Boolean = { false },
    ): List<ConsoleCommand> = buildList {
        add(
            ConsoleCommand(
                name = "stop the everything!",
                summary = "",
                aliases = listOf("stop everything", "restart the reality"),
                listed = false,
            ) { print ->
                when {
                    // A launch owns this process from the first prepare step: the
                    // download, the hashing and the unpack all run here, and a
                    // restart in the middle of them leaves a half written pack
                    // behind. The game itself would survive, its bookkeeping
                    // would not.
                    launcherIsBusy() -> {
                        print("a launch is in progress. reality is load bearing right now", LogType.WARN)
                    }
                    else -> {
                        print("stopping everything. reality restarts in a moment", LogType.WARN)
                        if (!restartWorld()) {
                            print("reality is not relaunchable from here, so it stays as it is", LogType.INFO)
                        }
                    }
                }
            },
        )
        if (debugOverlayToggle != null) {
            add(
                ConsoleCommand(
                    name = "uidebug",
                    summary = "toggle the ui debug overlay (same as F9)",
                    aliases = listOf("ui-debug"),
                    offThread = false,
                ) { _ -> debugOverlayToggle() },
            )
        }
    }

    /** Adds the host's commands to [console] until the handle is closed, which a shell does as it goes. */
    fun addTo(
        console: GameConsole,
        debugOverlayToggle: (() -> Unit)?,
        launcherIsBusy: () -> Boolean,
        restartWorld: () -> Boolean,
    ): AutoCloseable {
        val handles = host(debugOverlayToggle, launcherIsBusy, restartWorld).map(console::addCommand)
        return AutoCloseable { handles.forEach { it.close() } }
    }
}
