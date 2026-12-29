package dev.hivens.packs.launches

import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

/** What the packs can be started into, over a launch that has read the files of some versions. */
class PackLaunchTargetsTest {

    private fun pack(id: String, gameVersion: String?) = PackInstance(
        id = id, packRef = PackReference(PackOrigin("Shelf"), id, "1"), displayName = id, instanceDirName = id, createdAtEpoch = 0,
        cachedManifest = gameVersion?.let { CachedManifestSnapshot(minecraftVersion = it, loaderName = "vanilla", loaderVersion = "", javaMajor = 8) },
    )

    @Test
    fun `each pack goes by its version, asked about once, and one whose file was not read has a server until it is`() = runTest {
        val asked = mutableListOf<String>()
        val read = mutableMapOf("1.12.2" to LaunchTargets(server = true))
        val packs = listOf(pack("a", "1.12.2"), pack("b", "1.21.1"), pack("c", "1.12.2"), pack("d", null))
        val seen = packLaunchTargets(flowOf(packs, packs.take(2), packs.take(2))) { version ->
            asked += version
            read[version].also { if (it == null) read[version] = LaunchTargets(server = true, world = true) }
        }.toList()

        val server = LaunchTargets(server = true)
        assertEquals(listOf(mapOf("a" to server, "b" to server, "c" to server, "d" to server), mapOf("a" to server, "b" to LaunchTargets(server = true, world = true))), seen)
        assertEquals(listOf("1.12.2", "1.21.1", "1.21.1"), asked)
    }
}
