package dev.hivens.activity.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/**
 * The activity API: what another module compiles against to read what the launcher is doing, act on it, and read what
 * the view shown has selected ([ActivityKeys]). The host answers it.
 */
object ActivityApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.activity"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type, a new
     * case of a sealed value or an enum included. Module builds stamp their manifests from the `nexira.activityApi`
     * Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The activity's keys, at the app level. */
object ActivityKeys {
    const val FEED_ID: String = "activity"
    const val PERFORM_ID: String = "activity.perform"
    const val SELECTION_ID: String = "activity.selection"

    /**
     * Everything the launcher is doing, installs, pack updates, content updates, a launch on its way, in one feed: a
     * surface showing what is happening has no business knowing which part of the launcher is behind it.
     */
    val Feed: SourceKey<List<Activity>> = SourceKey(FEED_ID, ScopeLevel.App)

    /** Does what an entry of [Feed] offers. An entry that is gone by then is left alone. */
    val Perform: CommandKey<ActivityRequest> = CommandKey(PERFORM_ID, ScopeLevel.App)

    /** What the view shown has selected, null while nothing is. */
    val Selection: SourceKey<Selection?> = SourceKey(SELECTION_ID, ScopeLevel.App)
}

/** What [ActivityKeys.Perform] is asked: the [action] the entry [key] offers. */
data class ActivityRequest(val key: String, val action: ActivityAction)
