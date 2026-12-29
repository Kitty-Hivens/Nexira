package dev.hivens.system.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.window.api.Window

/** The system API: what the system does for a module, in [SystemKeys], and host actions, machine facts and the screens, in [HostSystemKeys]. */
object SystemApi {
    const val ID: String = "nexira.system"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.systemApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     * 2.1: [HostSystemKeys.Screen].
     * 2.2: [HostActions.restart].
     * 2.3: [HostSystemKeys.Window].
     * 2.4: [HostSystemKeys.Screens].
     * 3.0: [HostSystemKeys.Window] is the window itself, which was its number. [SystemKeys] and [isWebAddress], which were
     *    the widget kernel's and the pack kit's. [HostActions.menuEntryInstalled].
     */
    val VERSION: ApiVersion = ApiVersion(3, 0)
}

/** The system keys, at app level apart from [Window]. */
object HostSystemKeys {
    const val ACTIONS_ID: String = "host.actions"
    const val FACTS_ID: String = "system.info"
    const val SCREEN_ID: String = "system.screen"
    const val SCREENS_ID: String = "system.screens"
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

    /** Every screen, the main one first. Empty where the host reports nothing. A window may be moved to any of them. */
    val Screens: SourceKey<List<ScreenFacts>> = SourceKey(SCREENS_ID, ScopeLevel.App)

    /** The window a widget is drawn in, at window level. Null in a preview, which stands in none. */
    val Window: SourceKey<Window?> = SourceKey(WINDOW_ID, ScopeLevel.Window)
}
