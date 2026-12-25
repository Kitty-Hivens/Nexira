package dev.hivens.launch.api

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderVersionOption

/**
 * What a pack can be made to run on: the versions of Minecraft and the loaders the modules brought in, and the Java they take.
 *
 * A service of the launch module at the app level: `services.find<RuntimeChoices>()`, null where a document does not
 * bring the launch in. Asked over the network where nothing else is said, and a failure is thrown.
 */
interface RuntimeChoices {
    /** The id of every version of Minecraft there is, newest first, snapshots among them. */
    suspend fun gameVersions(): List<String>

    /** The loaders something installs for [gameVersion]. Asks nothing over the network. */
    fun loaders(gameVersion: String): List<LoaderChoice>

    /**
     * The Java a launch of [gameVersion] with [loader] in [loaderVersion] takes, null for no loader: the one the loader is
     * made for where it names one, then the one [declared] by the author of the pack, then the game version's. Asks nothing
     * over the network, so before a loader was fetched for the first time it is the loader's best word.
     */
    suspend fun javaMajor(gameVersion: String, loader: String?, loaderVersion: String = "", declared: Int? = null): Int

    /** The builds [loader] publishes for [gameVersion], newest first. Empty for a loader that has no listing. */
    suspend fun loaderVersions(loader: String, gameVersion: String): List<LoaderVersionOption>
}
