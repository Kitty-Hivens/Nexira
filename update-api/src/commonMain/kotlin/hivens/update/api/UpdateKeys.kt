package hivens.update.api

import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey

/** What a widget reads of the launcher's own update and what it may ask of it, at the app level. */
object UpdateKeys {
    const val STATE_ID: String = "update.state"
    const val CHECK_ID: String = "update.check.now"
    const val FETCH_ID: String = "update.fetch"
    const val RESTART_ID: String = "update.restart"

    /** The update as it is now, [UpdatePhase.Unavailable] where this launcher takes no update of its own. */
    val State: SourceKey<UpdateView> = SourceKey(STATE_ID, ScopeLevel.App)

    /** Asks the release sources now instead of at the planned time, and tries a failed update again at once. */
    val Check: CommandKey<Unit> = CommandKey(CHECK_ID, ScopeLevel.App)

    /** Fetches the update that is [UpdatePhase.Available], and keeps at it across restarts until it is made. */
    val Fetch: CommandKey<Unit> = CommandKey(FETCH_ID, ScopeLevel.App)

    /** Starts the launcher again on the set that is [UpdatePhase.Ready]. Does nothing in any other phase. */
    val Restart: CommandKey<Unit> = CommandKey(RESTART_ID, ScopeLevel.App)
}
