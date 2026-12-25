package dev.hivens.pack.page.settings

import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import kotlin.test.Test
import kotlin.test.assertEquals

class PackLoaderSectionTest {

    private val pack = PackInstance(
        id = "1",
        packRef = PackReference(PackOrigin.Local, "mine", null),
        displayName = "Mine",
        instanceDirName = "mine",
        createdAtEpoch = 0L,
        notes = "kept",
        cachedManifest = CachedManifestSnapshot(
            minecraftVersion = "1.20.1",
            loaderName = "forge",
            loaderVersion = "47.2.0",
            javaMajor = 17,
        ),
    )

    @Test
    fun `a new version is written trimmed onto the record, and nothing else moves`() {
        val changed = withLoader(pack, "forge", " 47.3.0 ")
        assertEquals("47.3.0", changed.cachedManifest?.loaderVersion)
        assertEquals("forge", changed.cachedManifest?.loaderName)
        assertEquals("1.20.1", changed.cachedManifest?.minecraftVersion)
        assertEquals(pack.copy(cachedManifest = changed.cachedManifest), changed)
    }

    @Test
    fun `vanilla is stored by name and carries no version`() {
        val changed = withLoader(pack, null, "47.2.0")
        assertEquals("vanilla", changed.cachedManifest?.loaderName)
        assertEquals("", changed.cachedManifest?.loaderVersion)
    }

    @Test
    fun `a loader left on its latest stays blank for the next launch to pin`() {
        assertEquals("", withLoader(pack, "neoforge", "").cachedManifest?.loaderVersion)
    }

    @Test
    fun `the author's Java stays with the loader it was named for`() {
        val named = pack.copy(cachedManifest = pack.cachedManifest?.copy(javaDeclared = true))
        val own = requireNotNull(named.cachedManifest).loaderName
        assertEquals(true, withLoader(named, own, "1.0").cachedManifest?.javaDeclared, "another build of the same loader")
        assertEquals(false, withLoader(named, "somethingelse", "1.0").cachedManifest?.javaDeclared)
        assertEquals(false, withLoader(named, null, "").cachedManifest?.javaDeclared)
        assertEquals(null, withLoader(pack, own, "1.0").cachedManifest?.javaDeclared, "a record that does not hold whose word it is stays so")
        assertEquals(false, withLoader(pack, "somethingelse", "1.0").cachedManifest?.javaDeclared)
    }
}
