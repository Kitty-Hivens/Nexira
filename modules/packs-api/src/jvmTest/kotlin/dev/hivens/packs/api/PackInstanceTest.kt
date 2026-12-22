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
}
