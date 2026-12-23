package dev.hivens.launch.api

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderVersionOption

/**
 * What a pack can be made to run on: the versions of Minecraft and the loaders the modules brought in.
 *
 * A service of the launch module at the app level: `services.find<RuntimeChoices>()`, null where a document does not
 * bring the launch in. Asked over the network, and a failure is thrown.
 */
interface RuntimeChoices {
    /** The id of every version of Minecraft there is, newest first, snapshots among them. */
    suspend fun gameVersions(): List<String>

    /** The loaders something installs for [gameVersion]. Asks nothing over the network. */
    fun loaders(gameVersion: String): List<LoaderChoice>

    /** The builds [loader] publishes for [gameVersion], newest first. Empty for a loader that has no listing. */
    suspend fun loaderVersions(loader: String, gameVersion: String): List<LoaderVersionOption>
}
