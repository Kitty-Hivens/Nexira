package dev.hivens.notices.api

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/** The notices' keys, at the app level. Here rather than beside the values, since the board is a JVM type. */
object NoticesKeys {
    const val BOARD_ID: String = "notifications.center"
    const val HISTORY_ID: String = "notifications.archive"
    const val DO_NOT_DISTURB_ID: String = "notifications.dnd"
    const val SET_DO_NOT_DISTURB_ID: String = "notifications.dnd.set"
    const val CLEAR_HISTORY_ID: String = "notifications.clear"
    const val DISMISS_HISTORY_ID: String = "notifications.dismiss"

    /** The board notices are posted on and drawn from. */
    val Board: SourceKey<Notices> = SourceKey(BOARD_ID, ScopeLevel.App)

    /** Every notice posted, newest first, kept across runs. */
    val History: SourceKey<List<PersistedNotification>> = SourceKey(HISTORY_ID, ScopeLevel.App)

    /** Whether the popups are muted. The notices are still posted and kept in [History]. Changed through [SetDoNotDisturb]. */
    val DoNotDisturb: SourceKey<Boolean> = SourceKey(DO_NOT_DISTURB_ID, ScopeLevel.App)

    /** Mutes the popups or lets them show again, kept across runs. */
    val SetDoNotDisturb: CommandKey<Boolean> = CommandKey(SET_DO_NOT_DISTURB_ID, ScopeLevel.App)

    /** Empties [History]. */
    val ClearHistory: CommandKey<Unit> = CommandKey(CLEAR_HISTORY_ID, ScopeLevel.App)

    /** Takes the entries named out of [History], the others staying as they are. */
    val DismissHistory: CommandKey<Set<PersistedNotification>> = CommandKey(DISMISS_HISTORY_ID, ScopeLevel.App)
}
