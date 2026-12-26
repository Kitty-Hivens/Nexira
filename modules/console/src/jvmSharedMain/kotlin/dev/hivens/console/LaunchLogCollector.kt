package dev.hivens.console

import dev.hivens.launch.JoinObstacle
import dev.hivens.launch.LauncherLogType
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.console.api.LogType
import dev.hivens.i18n.api.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

// Launcher-emitted provisioning progress: an allowlisted leading word
// + "<current>/<total>[: detail]". Capture group 1 is the collapse slot
// key. The word is allowlisted (not any [A-Za-z]+) on purpose: game /
// mod stdout prints bare progress like "Loading 5/100" or "Baking 4/16"
// that would otherwise be folded into a slot AND dropped from the
// archive (appendOrUpdate does not mirror to the session file). Only
// the launcher's own streams belong here; add new prefixes as they are
// introduced launcher-side.
private val PROGRESS_LINE = Regex("""^(Runtime) \d+/\d+(:.*)?$""")

/**
 * Drains the launch events into [GameConsoleService] with localized text, from the moment the console is made for as
 * long as the app runs, whatever the interface draws: a document without the launcher's pages, or one being drawn again
 * after a crash, misses no line. [words] are the console module's words in the language in use, read at each event, so
 * a language switched at runtime takes hold on the next line, and [loaderName] how a loader writes its name, by its id.
 *
 * Severity mapping: `LauncherLogType` is the wire enum from `client-core`, `LogType` is the console API's.
 */
internal class LaunchLogCollector(
    private val events: SharedFlow<LaunchLogEvent>,
    private val gameConsole: GameConsoleService,
    private val loaderName: (String) -> String,
    private val words: () -> Strings,
) {
    /** Starts draining on [scope], until it is cancelled. */
    fun start(scope: CoroutineScope) {
        scope.launch { events.collect(::write) }
    }

    private fun write(event: LaunchLogEvent) {
        val s = words()
        when (event) {
            is LaunchLogEvent.SessionStarted -> gameConsole.startSession(event.targetId, event.targetLabel)
            is LaunchLogEvent.AppBanner -> gameConsole.print("${s.text("console.banner")}...", LogType.INFO)
            is LaunchLogEvent.TargetServer -> gameConsole.print(
                "-> ${event.name}" + if (event.offline) " [OFFLINE]" else "",
                LogType.INFO,
            )
            is LaunchLogEvent.OfflineSkipAuth -> gameConsole.print(s.text("console.offline.skip.auth"), LogType.WARN)
            is LaunchLogEvent.UnboundOffline -> gameConsole.print(s.text("console.unbound.offline"), LogType.INFO)
            is LaunchLogEvent.AuthSucceeded -> gameConsole.print(s.text("console.auth.success", event.uuid), LogType.INFO)
            is LaunchLogEvent.AuthFailed -> gameConsole.print(
                "${s.text("console.auth.fail")}: ${event.message ?: ""}",
                LogType.WARN,
            )
            is LaunchLogEvent.ForeignContentRemoved -> gameConsole.print(
                s.text("console.foreign.content.removed", event.paths.size, event.paths.joinToString(", ")),
                LogType.WARN,
            )
            is LaunchLogEvent.InstanceUnverified -> gameConsole.print(
                s.text("console.instance.unverified"),
                LogType.WARN,
            )
            is LaunchLogEvent.NoSounds -> gameConsole.print(s.text("console.no.sounds", event.version), LogType.WARN)
            is LaunchLogEvent.JoinWillFail -> gameConsole.print(
                s.text(
                    when (event.cause) {
                        JoinObstacle.SwitchedOff -> "console.join.switched.off"
                        JoinObstacle.NotPrepared -> "console.join.not.prepared"
                    },
                ),
                LogType.WARN,
            )
            is LaunchLogEvent.Launching -> gameConsole.print(s.text("console.launching"), LogType.INFO)
            is LaunchLogEvent.ProcessOutput -> {
                val uiType = when (event.severity) {
                    LauncherLogType.INFO  -> LogType.INFO
                    LauncherLogType.WARN  -> LogType.WARN
                    LauncherLogType.ERROR -> LogType.ERROR
                }
                // Collapse high-frequency provisioning progress ("Runtime 256/1342: <hash>") into a single mutable
                // line instead of one console entry per item. The format is the launcher's own (game stdout starts
                // with "[Thread/LEVEL]:", never "Runtime N/M"), so matching it is unambiguous. The captured slot key
                // is the leading word, so a future "Asset N/M" or "Library N/M" stream folds the same way.
                val progress = PROGRESS_LINE.matchEntire(event.text)
                if (progress != null) {
                    gameConsole.appendOrUpdate("progress.${progress.groupValues[1]}", event.text, uiType)
                } else {
                    gameConsole.print(event.text, uiType)
                }
            }
            is LaunchLogEvent.Error -> gameConsole.print(localizeError(event.reason, s, loaderName), LogType.ERROR)
        }
    }
}

/**
 * Localizes a [LaunchError] for the console pane. Private (not shared) so the
 * console copy can diverge from the notification driver's phrasing. Strings are
 * passed in (not read from a global) so the caller controls the locale snapshot.
 */
private fun localizeError(error: LaunchError, s: Strings, loaderName: (String) -> String): String = when (error) {
    is LaunchError.ExitCode             -> s.text("console.exit.code", error.code)
    is LaunchError.Internal             -> s.text("console.error", error.message)
    is LaunchError.ContentChangedDuringLaunch -> s.text("console.content.changed")
    is LaunchError.OfflineNoClient      -> s.text("console.offline.no.client")
    is LaunchError.NoNatives            ->
        if (error.loaders.isEmpty()) s.text("console.no.natives.no.loader") else s.text("console.no.natives", error.loaders.joinToString(", ", transform = loaderName))
    is LaunchError.NoWindow             -> s.text("console.no.window")
    is LaunchError.MissingAuthProvider  -> s.text("console.missing.auth.provider", error.providerName, error.licence)
    is LaunchError.InstanceBusy         -> s.text("console.instance.busy")
}
