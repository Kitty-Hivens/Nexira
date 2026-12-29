package dev.hivens.update.api

import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.scope.SourceKey

/** What a widget reads of the launcher's own update and what it may ask of it, at the app level. */
object UpdateKeys {
    const val STATE_ID: String = "update.state"
    const val CHECK_ID: String = "update.check.now"
    const val FETCH_ID: String = "update.fetch"
    const val RESTART_ID: String = "update.restart"
    const val DETAILS_ID: String = "update.details"
    const val DETAILS_ASKED_ID: String = "update.details.asked"
    const val SETTINGS_ID: String = "update.settings"
    const val UPDATE_SETTINGS_ID: String = "update.settings.update"
    const val ORIGIN_ID: String = "update.origin"

    /** The update as it is now, [UpdatePhase.Unavailable] where this launcher takes no update of its own. */
    val State: SourceKey<UpdateView> = SourceKey(STATE_ID, ScopeLevel.App)

    /** Asks the release sources now instead of at the planned time, and tries a failed update again at once. */
    val Check: CommandKey<Unit> = CommandKey(CHECK_ID, ScopeLevel.App)

    /**
     * Fetches the update that is [UpdatePhase.Available], and keeps at it across restarts until it is made. One that is
     * [UpdatePhase.RolledBack] is made ready once more.
     */
    val Fetch: CommandKey<Unit> = CommandKey(FETCH_ID, ScopeLevel.App)

    /** Starts the launcher again on the set that is [UpdatePhase.Ready]. Does nothing in any other phase. */
    val Restart: CommandKey<Unit> = CommandKey(RESTART_ID, ScopeLevel.App)

    /** Asks for the update's details, which whatever draws the update shows: a line on a home screen, a notice, a panel. */
    val ShowDetails: CommandKey<Unit> = CommandKey(DETAILS_ID, ScopeLevel.App)

    /**
     * How many times [ShowDetails] was fired this run, which whatever draws the update follows: each step up is one ask,
     * and the count a drawer first reads is asks it did not see.
     */
    val DetailsAsked: SourceKey<Int> = SourceKey(DETAILS_ASKED_ID, ScopeLevel.App)

    /** What the person chose about the update, as stored. */
    val Settings: SourceKey<LauncherUpdateSettings> = SourceKey(SETTINGS_ID, ScopeLevel.App)

    /** Changes what the person chose: `update { it.copy(mode = LauncherUpdateMode.Ask) }`. */
    val UpdateSettings: CommandKey<SettingsChange<LauncherUpdateSettings>> = CommandKey(UPDATE_SETTINGS_ID, ScopeLevel.App)

    /** Which launcher runs, the installed one or a set an update made. It does not change while it runs. */
    val Origin: SourceKey<LauncherOrigin> = SourceKey(ORIGIN_ID, ScopeLevel.App)
}
