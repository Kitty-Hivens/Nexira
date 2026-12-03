package dev.hivens.system.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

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
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The system's keys, at the app level. */
object HostSystemKeys {
    const val ACTIONS_ID: String = "host.actions"
    const val FACTS_ID: String = "system.info"

    /** What the host the launcher runs on can do for it, asked before it is offered. [NoHostActions] where it offers nothing. */
    val Actions: SourceKey<HostActions> = SourceKey(ACTIONS_ID, ScopeLevel.App)

    /** The machine's system, runtime, processor and memory, read once a run. [MachineFacts.unknown] until read. */
    val Facts: SourceKey<MachineFacts> = SourceKey(FACTS_ID, ScopeLevel.App)
}
