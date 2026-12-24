package dev.hivens.system.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/** The system API: host actions, machine facts and the main screen, in [HostSystemKeys]. */
object SystemApi {
    const val ID: String = "nexira.system"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.systemApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     * 2.1: [HostSystemKeys.Screen].
     * 2.2: [HostActions.restart].
     * 2.3: [HostSystemKeys.Window].
     */
    val VERSION: ApiVersion = ApiVersion(2, 3)
}

/** The system keys, at app level apart from [Window]. */
object HostSystemKeys {
    const val ACTIONS_ID: String = "host.actions"
    const val FACTS_ID: String = "system.info"
    const val SCREEN_ID: String = "system.screen"
    const val WINDOW_ID: String = "system.window"

    /** What the host can do. [NoHostActions] where it offers nothing. */
    val Actions: SourceKey<HostActions> = SourceKey(ACTIONS_ID, ScopeLevel.App)

    /** System, runtime, processor and memory, read once per run. [MachineFacts.unknown] until read. */
    val Facts: SourceKey<MachineFacts> = SourceKey(FACTS_ID, ScopeLevel.App)

    /**
     * The main screen, as the host reports it. [ScreenFacts.unknown] where it reports nothing. Separate from [Facts]: the
     * screen comes from the windowing system on its thread, the facts from the operating system on another.
     */
    val Screen: SourceKey<ScreenFacts> = SourceKey(SCREEN_ID, ScopeLevel.App)

    /**
     * The number the windowing system knows this window by, at window level, for what has to stand over it. Null on a phone,
     * which numbers none.
     */
    val Window: SourceKey<Long?> = SourceKey(WINDOW_ID, ScopeLevel.Window)
}
