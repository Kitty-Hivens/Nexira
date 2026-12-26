package dev.hivens.launch

import dev.hivens.accounts.sessions.api.SignInFailure


/**
 * One-shot launch-flow events emitted by the launch orchestrator for the UI's
 * console pane to consume -- backend produces semantic events, UI translates
 * them to localized text and routes them into the console widget.
 *
 * High-volume [ProcessOutput] events (game stdout / stderr) flow through the
 * same channel; the orchestrator's `SharedFlow` is configured with a bounded
 * buffer and `DROP_OLDEST` so a Forge / NeoForge startup storm cannot
 * back-pressure the launch coroutine. Loss-under-pressure is acceptable -- the
 * in-memory console buffer is itself capped.
 *
 * Reuses [LauncherLogType] for severity so no new enum is introduced.
 */
sealed class LaunchLogEvent {
    /**
     * Opens a new per-session game-output log file and adds the divider.
     * Carries the launch target's stable id + display label so the
     * console can name the session file per-pack (game-output-<id>-*.log)
     * and scope the PackDetail Logs tab to its own pack's sessions.
     * Null id falls back to an unscoped session file.
     */
    data class SessionStarted(
        val targetId: String? = null,
        val targetLabel: String? = null,
    ) : LaunchLogEvent()

    /** First info line for a new session: `"<AppName>..."`. */
    data object AppBanner : LaunchLogEvent()

    /** Target server announcement: `"-> <name>"`, optionally with offline tag. */
    data class TargetServer(val name: String, val offline: Boolean) : LaunchLogEvent()

    data object OfflineSkipAuth : LaunchLogEvent()

    /**
     * The pack names no server, so the launch goes ahead without a session token.
     * Distinct from [OfflineSkipAuth]: the user did not switch offline mode on, and
     * a player signed in to an account is owed the reason the game shows offline.
     */
    data object UnboundOffline : LaunchLogEvent()

    data class AuthSucceeded(val uuid: String) : LaunchLogEvent()

    /**
     * The provider gave no session, so the launch goes on without one. [cause]
     * separates what the UI has to phrase differently.
     */
    data class AuthFailed(
        val message: String?,
        val cause: SignInFailure = SignInFailure.Unknown,
    ) : LaunchLogEvent()

    /**
     * Files removed from `mods/` before spawn because the pack does not name them.
     * Carries the relative paths so the console can list exactly what went, rather
     * than leaving the user to guess why a mod they added is not loading.
     */
    data class ForeignContentRemoved(val paths: List<String>) : LaunchLogEvent()

    /**
     * The instance carries no roster, so nothing could vouch for what is in it and
     * the launch goes ahead without a session token. Distinct from
     * [OfflineSkipAuth]: the user did not choose this, and the way out (sync the
     * pack) is not something they can guess from an offline notice.
     */
    data object InstanceUnverified : LaunchLogEvent()

    /** The launch goes ahead without the sounds and languages of Minecraft [version], whose assets have a layout nothing here builds. */
    data class NoSounds(val version: String) : LaunchLogEvent()

    /** The game was started with a token, and a server is going to refuse the join because of [cause]. */
    data class JoinWillFail(val cause: JoinObstacle) : LaunchLogEvent()

    data object Launching : LaunchLogEvent()

    /** A single line from the spawned game process's stdout or stderr. */
    data class ProcessOutput(val text: String, val severity: LauncherLogType) : LaunchLogEvent()

    /**
     * Terminal-state error has just been announced via [LaunchState.Error].
     * Emitted alongside the state change so the UI's console pane can show
     * the localized reason; backend stays free of i18n. The console is no
     * longer auto-shown on error -- the right-panel notification carries
     * the diagnosis and a "Show console" action the user invokes when
     * (and only when) they want the full log.
     */
    data class Error(val reason: LaunchError) : LaunchLogEvent()
}

/** What keeps a server from accepting the session a game was started with. */
enum class JoinObstacle {
    /** What the provider of the session needs in the game is switched off. */
    SwitchedOff,

    /** What the provider of the session needs in the game is not in this build or could not be unpacked. */
    NotPrepared,
}
