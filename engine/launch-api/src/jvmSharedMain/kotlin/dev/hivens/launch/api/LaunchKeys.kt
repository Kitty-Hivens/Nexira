package dev.hivens.launch.api

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange

/**
 * Every key the launch module answers: the id as a constant, for `needs` and for the document, and the typed key a
 * widget reads.
 *
 * At the app level, because the launcher runs one launch at a time and two windows watch the same one. A widget that
 * needs it stands misplaced in a build without the launch module.
 *
 * No command starts or stops one. What a launch is for is a pack, so asking for one to start, or to stop, is a pack
 * command: the packs module knows which pack, who plays it, and what to say when it is not installed.
 */
object LaunchKeys {
    const val LAUNCH_ID: String = "launch.state"

    /** What the one launch the launcher runs at a time is doing, from preparing to the game's exit. */
    val Launch: SourceKey<LaunchView> = SourceKey(LAUNCH_ID)

    const val LOADERS_ID: String = "launch.loaders"

    /**
     * Every mod loader the modules brought in, whatever Minecraft it is for, in the order they are offered: its name, its
     * mark and its colour. One that is not among them is shown by the id a record names it by.
     */
    val Loaders: SourceKey<List<LoaderChoice>> = SourceKey(LOADERS_ID, ScopeLevel.App)

    const val DEFAULTS_ID: String = "launch.defaults"
    const val UPDATE_DEFAULTS_ID: String = "launch.defaults.update"

    /** What a game is launched with where its pack sets nothing of its own. */
    val Defaults: SourceKey<LaunchDefaults> = SourceKey(DEFAULTS_ID, ScopeLevel.App)

    /** Changes them: `update { it.copy(memoryMb = 4096) }`. The next launch reads the change, a running game does not. */
    val UpdateDefaults: CommandKey<SettingsChange<LaunchDefaults>> = CommandKey(UPDATE_DEFAULTS_ID, ScopeLevel.App)
}
