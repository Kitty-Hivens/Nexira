package dev.hivens.loader.fabric

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What Fabric and its forks make of mods, which a pack of one goes by. */
class FabricModsTest {

    @Test
    fun `quilt reads fabric manifests behind its own`() {
        assertEquals(listOf("quilt", "fabric"), QuiltLoader.mods("1.21.1").manifests)
        assertEquals(listOf("fabric"), FabricLoader.mods("1.21.1").manifests)
        assertEquals(listOf("fabric"), LegacyFabricLoader.mods("1.8.9").manifests)
    }

    @Test
    fun `quilt runs fabric mods, its own first`() {
        assertEquals(listOf("quilt", "fabric"), QuiltLoader.mods("1.21.1").builds)
        assertEquals(listOf("legacy-fabric"), LegacyFabricLoader.mods("1.8.9").builds)
    }

    @Test
    fun `each has a mark of its own, placed by the six numbers of a matrix`() {
        for (each in listOf(FabricLoader, QuiltLoader, LegacyFabricLoader)) {
            assertTrue(each.look.mark.isNotEmpty(), each.id)
            assertTrue(each.look.mark.all { it.matrix?.size == 6 }, each.id)
        }
    }

    /** Without it an archive of either would be refused as a loader nobody brought. */
    @Test
    fun `fabric and quilt go by their names in an mrpack too`() {
        assertEquals(setOf("fabric-loader"), FabricLoader.alsoCalled)
        assertEquals(setOf("quilt-loader"), QuiltLoader.alsoCalled)
    }

    @Test
    fun `mixinextras is the loader's`() {
        for (each in listOf(FabricLoader, QuiltLoader, LegacyFabricLoader)) assertTrue("mixinextras" in each.mods("1.21.1").satisfies, each.id)
    }
}
