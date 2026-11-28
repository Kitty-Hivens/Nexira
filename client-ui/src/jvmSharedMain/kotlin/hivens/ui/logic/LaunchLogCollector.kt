package hivens.ui.logic

import hivens.core.data.LauncherLogType
import hivens.core.launch.LaunchError
import hivens.core.launch.LaunchLogEvent
import hivens.i18n.api.Strings
import hivens.ui.utils.GameConsoleService
import hivens.ui.utils.LogType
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
 * Drains the launch events into [GameConsoleService] with localized text, for the whole run of the process, whatever
 * the interface draws: a document without the launcher's pages, or one being drawn again after a crash, misses no line.
 * [words] are the launcher's words in the language in use, read at each event, so a language switched at runtime takes
 * hold on the next line.
 *
 * Severity mapping: `LauncherLogType` is the wire enum from `client-core`, `LogType` is the UI enum the console renders.
 */
class LaunchLogCollector(
    private val events: SharedFlow<LaunchLogEvent>,
    private val gameConsole: GameConsoleService,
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
            is LaunchLogEvent.AppBanner -> gameConsole.append("${s.text("appName")}...", LogType.INFO)
            is LaunchLogEvent.TargetServer -> gameConsole.append(
                "-> ${event.name}" + if (event.offline) " [OFFLINE]" else "",
                LogType.INFO,
            )
            is LaunchLogEvent.OfflineSkipAuth -> gameConsole.append(s.text("stateOfflineSkipAuth"), LogType.WARN)
            is LaunchLogEvent.UnboundOffline -> gameConsole.append(s.text("stateUnboundOffline"), LogType.INFO)
            is LaunchLogEvent.AuthSucceeded -> gameConsole.append(s.text("authSuccess", event.uuid), LogType.INFO)
            is LaunchLogEvent.NoPassword -> gameConsole.append(s.text("stateNoPassword"), LogType.WARN)
            is LaunchLogEvent.AuthFailed -> gameConsole.append(
                "${s.text("stateAuthFail")}: ${event.message ?: ""}",
                LogType.WARN,
            )
            is LaunchLogEvent.ForeignContentRemoved -> gameConsole.append(
                s.text("stateForeignContentRemoved", event.paths.size, event.paths.joinToString(", ")),
                LogType.WARN,
            )
            is LaunchLogEvent.InstanceUnverified -> gameConsole.append(
                s.text("notifInstanceUnverifiedBody"),
                LogType.WARN,
            )
            is LaunchLogEvent.TwoFactorDetected -> Unit  // marked by TwoFactorMarks, nothing to print
            is LaunchLogEvent.OfflineSkipSync -> gameConsole.append(s.text("stateOfflineSkipSync"), LogType.INFO)
            is LaunchLogEvent.Launching -> gameConsole.append(s.text("stateLaunching"), LogType.INFO)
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
                    gameConsole.append(event.text, uiType)
                }
            }
            is LaunchLogEvent.Error -> gameConsole.append(localizeError(event.reason, s), LogType.ERROR)
        }
    }
}

/**
 * Localizes a [LaunchError] for the console pane. Private (not shared) so the
 * console copy can diverge from the notification driver's phrasing. Strings are
 * passed in (not read from a global) so the caller controls the locale snapshot.
 */
private fun localizeError(error: LaunchError, s: Strings): String = when (error) {
    is LaunchError.ExitCode             -> s.text("stateExitCode", error.code)
    is LaunchError.Internal             -> s.text("stateError", error.message)
    is LaunchError.ContentChangedDuringLaunch -> s.text("stateContentChanged")
    is LaunchError.OfflineNoClient      -> s.text("stateOfflineNoClient")
    is LaunchError.TwoFactorExpired     -> s.text("auth2faExpired")
    is LaunchError.AuthlibUnavailable   -> s.text("stateAuthlibUnavailable", error.mcVersion)
    is LaunchError.MissingAuthProvider  -> s.text("stateMissingAuthProvider", error.providerKey)
    is LaunchError.InstanceBusy         -> s.text("notifReasonInstanceBusy")
}
