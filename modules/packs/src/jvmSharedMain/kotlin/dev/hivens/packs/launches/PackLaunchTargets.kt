package dev.hivens.packs.launches

import dev.hivens.packs.api.LaunchTargets
import dev.hivens.packs.api.PackInstance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * What the game of each of [packs] can be started into, by pack id, as [known] answers for its version of Minecraft. A
 * version it answered for is not asked about again, and one it knows nothing of is with the next change of the packs,
 * which every launch is.
 */
internal fun packLaunchTargets(packs: Flow<List<PackInstance>>, known: suspend (gameVersion: String) -> LaunchTargets?): Flow<Map<String, LaunchTargets>> {
    val answered = HashMap<String, LaunchTargets>()
    suspend fun targetsOf(pack: PackInstance): LaunchTargets {
        val version = pack.cachedManifest?.minecraftVersion?.takeIf { it.isNotBlank() } ?: return UNREAD
        return answered[version] ?: known(version)?.also { answered[version] = it } ?: UNREAD
    }
    return packs.map { all -> all.associate { it.id to targetsOf(it) } }.distinctUntilChanged()
}

/** For a version whose file was not read yet. All but the oldest take a server, and the launch reads the file before it decides. */
private val UNREAD = LaunchTargets(server = true)
