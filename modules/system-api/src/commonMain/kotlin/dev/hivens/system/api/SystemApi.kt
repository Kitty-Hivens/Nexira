package dev.hivens.system.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/**
 * The system API: what another module compiles against to read the system the launcher runs on, what its host can do
 * for it ([HostSystemKeys.Actions]) and the machine's facts ([HostSystemKeys.Facts]).
 */
object SystemApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.system"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.systemApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     * 2.1: [HostSystemKeys.Screen], what the main screen is, which only the host knows.
     * 2.2: [HostActions.restart], starting the launcher again as it is, for the launcher's own update.
     */
    val VERSION: ApiVersion = ApiVersion(2, 2)
}

/** The system's keys, at the app level. */
object HostSystemKeys {
    const val ACTIONS_ID: String = "host.actions"
    const val FACTS_ID: String = "system.info"
    const val SCREEN_ID: String = "system.screen"

    /** What the host the launcher runs on can do for it, asked before it is offered. [NoHostActions] where it offers nothing. */
    val Actions: SourceKey<HostActions> = SourceKey(ACTIONS_ID, ScopeLevel.App)

    /** The machine's system, runtime, processor and memory, read once a run. [MachineFacts.unknown] until read. */
    val Facts: SourceKey<MachineFacts> = SourceKey(FACTS_ID, ScopeLevel.App)

    /**
     * The main screen in pixels, as the host reports it. [ScreenFacts.unknown] where it reports nothing.
     *
     * Apart from [Facts] although both are readouts of the machine, because they come from different places and one of
     * them cannot answer for the other: the facts are read off the system once a run, on a thread of their own, and the
     * screen can only be asked of the windowing system, on the one thread it allows. A single key would have made the
     * module that reads /proc reach for a window.
     */
    val Screen: SourceKey<ScreenFacts> = SourceKey(SCREEN_ID, ScopeLevel.App)
}
