package hivens.console.api

import hivens.widget.model.ApiVersion
import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey

/**
 * The console API: what another module compiles against to show the game's console and to read and change how it
 * draws what the game prints ([ConsoleKeys]). The host answers it.
 */
object ConsoleApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.console"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.consoleApi` Gradle property, which a test holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/** The console's keys, at the app level. */
object ConsoleKeys {
    const val VISIBLE_ID: String = "console.visible"
    const val SET_VISIBLE_ID: String = "console.visible.set"
    const val SETTINGS_ID: String = "console.settings"
    const val UPDATE_SETTINGS_ID: String = "console.settings.update"

    /** Whether the console is asked to be on screen. Changed through [SetVisible]. */
    val Visible: SourceKey<Boolean> = SourceKey(VISIBLE_ID, ScopeLevel.App)

    /** Puts the console on screen or takes it off. */
    val SetVisible: CommandKey<Boolean> = CommandKey(SET_VISIBLE_ID, ScopeLevel.App)

    /** How the console draws what the game prints, one choice for every surface that shows it. */
    val Settings: SourceKey<ConsoleSettings> = SourceKey(SETTINGS_ID, ScopeLevel.App)

    /** Makes this how the console draws, on every surface that shows it. Bounded values are clamped on the way in. */
    val UpdateSettings: CommandKey<ConsoleSettings> = CommandKey(UPDATE_SETTINGS_ID, ScopeLevel.App)
}
