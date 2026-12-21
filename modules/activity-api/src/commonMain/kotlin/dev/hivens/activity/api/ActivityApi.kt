package dev.hivens.activity.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/** The activity API: running work and the current selection, in [ActivityKeys]. The host answers it. */
object ActivityApi {
    const val ID: String = "nexira.activity"

    /**
     * A minor step only adds, a major step removes or changes, including a new enum or sealed case. Equal to the
     * `nexira.activityApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The activity keys, at app level. */
object ActivityKeys {
    const val FEED_ID: String = "activity"
    const val PERFORM_ID: String = "activity.perform"
    const val SELECTION_ID: String = "activity.selection"

    /** All activities in one feed: installs, pack updates, content updates, launches. */
    val Feed: SourceKey<List<Activity>> = SourceKey(FEED_ID, ScopeLevel.App)

    /** Runs an action an entry of [Feed] offers. Does nothing for an entry that is gone. */
    val Perform: CommandKey<ActivityRequest> = CommandKey(PERFORM_ID, ScopeLevel.App)

    /** The selection in the current view, or null. */
    val Selection: SourceKey<Selection?> = SourceKey(SELECTION_ID, ScopeLevel.App)
}

/** A request for [ActivityKeys.Perform]. */
data class ActivityRequest(val key: String, val action: ActivityAction)
