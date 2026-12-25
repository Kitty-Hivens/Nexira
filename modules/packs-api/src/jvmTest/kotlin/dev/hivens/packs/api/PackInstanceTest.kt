package dev.hivens.packs.api

import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PackInstanceTest {

    private val json = Json { encodeDefaults = true }

    private fun pack(pinned: String?, installedFrom: String?) = PackInstance(
        id = "1",
        packRef = PackReference(PackOrigin("Mirror"), "industrial", installedFrom),
        displayName = "Industrial",
        instanceDirName = "industrial-1",
        createdAtEpoch = 0L,
        pinnedPackVersion = pinned,
    )

    @Test
    fun `a pack is on the build recorded last, else on the one it was installed from`() {
        assertEquals("1.1", pack("1.1", "1.0").installedVersion)
        assertEquals("1.0", pack(null, "1.0").installedVersion)
        assertNull(pack(null, null).installedVersion)
    }

    @Test
    fun `a pack's files are in its own folder under the data folder`() {
        val data = Path.of("data")

        assertEquals(data.resolve("instances/industrial-1"), pack(null, null).folderIn(data))
        assertEquals(InstanceFolders.under(data), pack(null, null).folderIn(data).parent)
    }

    /** Saved records are read by launchers of other versions, so what is worked out stays out of them. */
    @Test
    fun `the build a pack is on is not written into its record`() {
        val written = json.encodeToString(PackInstance.serializer(), pack("1.1", "1.0"))

        assertFalse("installedVersion" in written, written)
    }

    /** The field came after the packs did, and every record from before it reads as null. */
    @Test
    fun `a Java kept before anybody wrote whose word it is, is the author's where the source always names one`() {
        val before = json.decodeFromString(CachedManifestSnapshot.serializer(), """{"minecraftVersion":"1.16.5","loaderName":"forge","loaderVersion":"36","javaMajor":17}""")
        val kept = pack("1.1", "1.0").copy(cachedManifest = before)
        val works = PackWorks { origin -> object : SourcePackWork { override val namesJava = origin.id == "Mirror" } }
        assertNull(before.declaredJava)

        assertEquals(17, kept.runsOnBy(works)?.declaredJava)
        assertEquals(17, kept.copy(packRef = kept.packRef.copy(origin = PackOrigin.Local), forkedFrom = kept.packRef).runsOnBy(works)?.declaredJava, "detached from that source")
        assertNull(kept.copy(packRef = kept.packRef.copy(origin = PackOrigin("Modrinth"))).runsOnBy(works)?.declaredJava, "a source that names none")
        assertNull(kept.runsOnBy(null)?.declaredJava, "the source is not here to ask")
        assertNull(kept.copy(cachedManifest = before.copy(javaDeclared = false)).runsOnBy(works)?.declaredJava, "what is written stands")
    }
}
