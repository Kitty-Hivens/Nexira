package dev.hivens.activity.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The activity API: the work under way, what is selected in a window, and how a module tells of its own work. */
object ActivityApi {
    const val ID: String = "nexira.activity"

    /**
     * A minor step only adds, a major step removes or changes, including a new enum or sealed case. Equal to the
     * `nexira.activityApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     *
     * 3.0: a module tells of its work through an `ActivitySource`, and what can be done to it is an [ActivityCall]. A
     * selection is data, published and acted on per window. `ActivityKind.Sync` and `ActivityAction.Pause` are gone, which
     * nothing reported, and `ActivityKind.Other` is new.
     */
    val VERSION: ApiVersion = ApiVersion(3, 0)
}

object ActivityKeys {
    const val FEED_ID: String = "activity"
    const val PERFORM_ID: String = "activity.perform"
    const val SELECTION_ID: String = "activity.selection"
    const val ACT_ON_SELECTION_ID: String = "activity.selection.act"

    /** All the work under way and just ended, whichever module it is of. */
    val Feed: SourceKey<List<Activity>> = SourceKey(FEED_ID, ScopeLevel.App)

    /** Runs an action an entry of [Feed] offers. Does nothing for an entry that is gone or no longer offers it. */
    val Perform: CommandKey<ActivityRequest> = CommandKey(PERFORM_ID, ScopeLevel.App)

    /** What the view shown in this window has selected, or null. Published by the view. */
    val Selection: SourceKey<Selection?> = SourceKey(SELECTION_ID, ScopeLevel.Window)

    /** Acts on [Selection]. Answered by the view that published it. */
    val ActOnSelection: CommandKey<SelectionRequest> = CommandKey(ACT_ON_SELECTION_ID, ScopeLevel.Window)
}

/** A request for [ActivityKeys.Perform]. */
data class ActivityRequest(val key: String, val action: ActivityAction)
