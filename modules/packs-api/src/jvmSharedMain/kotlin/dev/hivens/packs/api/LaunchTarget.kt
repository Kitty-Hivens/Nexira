package dev.hivens.packs.api

/** Where a game goes by itself once it is up, in place of its menu. */
sealed interface LaunchTarget {
    /** The server at [address], exactly as the pack's own list has it: the game finds the entry by this text. */
    data class Server(val address: String) : LaunchTarget

    /** The world in the folder [folder] of the pack's `saves`. */
    data class World(val folder: String) : LaunchTarget
}

/** The pack [packId] to start, and where its game goes. */
data class LaunchIntoRequest(val packId: String, val target: LaunchTarget)

/** Which kinds of [LaunchTarget] the version of the game of a pack can be started into. */
data class LaunchTargets(val server: Boolean = false, val world: Boolean = false)
