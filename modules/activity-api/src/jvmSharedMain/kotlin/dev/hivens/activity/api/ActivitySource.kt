package dev.hivens.activity.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.SourceKey

/**
 * Where a module keeps the list of its own work: the app source at [key], which the module declares and answers itself,
 * see [ActivityReport]. Read for as long as somebody reads [ActivityKeys.Feed].
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name, and a module compiled
 * into the launcher lists it among its contributions.
 */
interface ActivitySource : ModuleContribution {
    val key: SourceKey<List<ActivityReport>>
}
