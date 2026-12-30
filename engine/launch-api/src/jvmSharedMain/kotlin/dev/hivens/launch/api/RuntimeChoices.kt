package dev.hivens.launch.api

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.api.loader.ScreenSwitch
import java.nio.file.Path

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
     * What [loader] makes of mods on [gameVersion]. `vanilla` runs none, one no module brought runs the builds under its
     * own name, and null or a blank is a loader nobody named: every manifest counts, and what any loader brought answers
     * itself is not missing.
     */
    fun mods(loader: String?, gameVersion: String): LoaderMods

    /** The window [loader] opens on [gameVersion] while mods load, null where it opens none or is not brought in. */
    fun loadingScreen(loader: String?, gameVersion: String): ScreenSwitch?

    /**
     * The Java a launch of [gameVersion] with [loader] in [loaderVersion] takes, null for no loader: the one the loader is
     * made for where it names one, then the one [declared] by the author of the pack, then the game version's. Asks nothing
     * over the network, so before a loader was fetched for the first time it is the loader's best word.
     */
    suspend fun javaMajor(gameVersion: String, loader: String?, loaderVersion: String = "", declared: Int? = null): Int

    /** The heap in MB the next launch of the instance in [instanceDir] takes where neither its pack nor the defaults set one. */
    suspend fun automaticHeapMb(instanceDir: Path): Int

    /** The builds [loader] publishes for [gameVersion], newest first. Empty for a loader that has no listing. */
    suspend fun loaderVersions(loader: String, gameVersion: String): List<LoaderVersionOption>
}
