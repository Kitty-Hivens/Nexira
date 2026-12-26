package dev.hivens.loader.forge

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What Forge and NeoForge make of mods, which a pack of either goes by. */
class ForgeModsTest {

    /** The needs of a jar made for Forge alone were asked of a NeoForge pack that no longer reads them. */
    @Test
    fun `neoforge reads forge manifests until it has one of its own`() {
        for (shared in listOf("1.20.1", "1.20.4", "")) assertEquals(listOf("neoforge", "forge"), NeoForgeLoader.mods(shared).manifests, shared)
        for (own in listOf("1.20.5", "1.21.1", "26.3")) assertEquals(listOf("neoforge"), NeoForgeLoader.mods(own).manifests, own)
        assertEquals(listOf("forge"), ForgeModernLoader.mods("1.21.1").manifests)
        assertEquals(listOf("forge"), ForgeLegacyLoader.mods("1.12.2").manifests)
    }

    @Test
    fun `neoforge runs forge mods on the version it was forked at and on no other`() {
        assertEquals(listOf("neoforge", "forge"), NeoForgeLoader.mods("1.20.1").builds)
        assertEquals(listOf("neoforge"), NeoForgeLoader.mods("1.20.2").builds)
        assertEquals(listOf("forge"), ForgeModernLoader.mods("1.20.1").builds)
    }

    /** Structurize carries mXparser in the second of the two, and without it the library was removed at every launch. */
    @Test
    fun `the libraries of a mod come out of its root and its libraries folder, up to 1-12-2`() {
        assertEquals(listOf("", "META-INF/libraries/"), ForgeLegacyLoader.mods("1.12.2").unpacks?.folders)
        assertNull(ForgeModernLoader.mods("1.20.1").unpacks)
    }

    @Test
    fun `the loader and its language providers are not mods to install`() {
        assertTrue(ForgeModernLoader.mods("1.20.1").satisfies.containsAll(setOf("forge", "javafml")))
        assertTrue(NeoForgeLoader.mods("1.21.1").satisfies.containsAll(setOf("neoforge", "javafml", "mixinextras")))
    }
}
