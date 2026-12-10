package dev.hivens.launch.api

import dev.hivens.scope.SourceKey

/**
 * Every key the launch module answers: the id as a constant, for `needs` and for the document, and the typed key a
 * widget reads.
 *
 * At the app level, because the launcher runs one launch at a time and two windows watch the same one. A widget that
 * needs it stands misplaced anywhere a document does not name the launch module.
 *
 * There is no command here. What a launch is for is a pack, so asking for one to start, or to stop, is a pack
 * command: the packs module knows which pack, who plays it, and what to say when it is not installed.
 */
object LaunchKeys {
    const val LAUNCH_ID: String = "launch.state"

    /** What the one launch the launcher runs at a time is doing, from preparing to the game's exit. */
    val Launch: SourceKey<LaunchView> = SourceKey(LAUNCH_ID)
}
