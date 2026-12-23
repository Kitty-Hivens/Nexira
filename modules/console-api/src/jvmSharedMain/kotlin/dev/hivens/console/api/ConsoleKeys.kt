package dev.hivens.console.api

import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/** The console's keys, at the app level. Here rather than beside the settings, since the console is a JVM type. */
object ConsoleKeys {
    const val CONSOLE_ID: String = "console.game"
    const val VISIBLE_ID: String = "console.visible"
    const val SET_VISIBLE_ID: String = "console.visible.set"
    const val SHOW_ID: String = "console.show"
    const val SETTINGS_ID: String = "console.settings"
    const val UPDATE_SETTINGS_ID: String = "console.settings.update"

    /** The console: what the games and the launcher print, what is typed into it, and the commands it answers. */
    val Console: SourceKey<GameConsole> = SourceKey(CONSOLE_ID, ScopeLevel.App)

    /** Whether the console is asked to be on screen. Changed through [SetVisible]. */
    val Visible: SourceKey<Boolean> = SourceKey(VISIBLE_ID, ScopeLevel.App)

    /** Puts the console on screen or takes it off. */
    val SetVisible: CommandKey<Boolean> = CommandKey(SET_VISIBLE_ID, ScopeLevel.App)

    /** Puts the console on screen, as [SetVisible] does. For what runs a command it holds as data, a notice's button. */
    val Show: CommandKey<Unit> = CommandKey(SHOW_ID, ScopeLevel.App)

    /** How the console draws what the game prints, one choice for every surface that shows it. */
    val Settings: SourceKey<ConsoleSettings> = SourceKey(SETTINGS_ID, ScopeLevel.App)

    /** Makes this how the console draws, on every surface that shows it. Bounded values are clamped on the way in. */
    val UpdateSettings: CommandKey<ConsoleSettings> = CommandKey(UPDATE_SETTINGS_ID, ScopeLevel.App)
}
