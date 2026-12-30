package dev.hivens.launch.api

import kotlinx.coroutines.flow.StateFlow

/**
 * What [LaunchKeys.Launch] carries, for the services of another module, which read no key: what must not be done while a
 * game runs asks here.
 *
 * A service of the launch module at the app level: `services.find<CurrentLaunch>()`, null where the build carries no launch.
 */
interface CurrentLaunch {
    val view: StateFlow<LaunchView>

    /** Whether games are started offline, [LaunchDefaults.offline]: what a session is worth is then nobody's question. */
    val offline: Boolean get() = false
}
