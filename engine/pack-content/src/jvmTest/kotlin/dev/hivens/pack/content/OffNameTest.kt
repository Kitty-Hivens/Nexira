package dev.hivens.pack.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OffNameTest {

    @Test fun `a file has two names and each leads to the other`() {
        assertEquals("a.jar.disabled", OffName.of("a.jar"))
        assertEquals("a.jar.disabled", OffName.other("a.jar"))
        assertEquals("a.jar", OffName.other("a.jar.disabled"))
        assertEquals("a.jar", OffName.own("a.jar.disabled"))
        assertEquals("a.jar", OffName.own("a.jar"))
        assertTrue(OffName.isOff("a.jar.disabled"))
        assertFalse(OffName.isOff("a.jar"))
        assertEquals(setOf("a.jar", "a.jar.disabled", "b.jar", "b.jar.disabled"), OffName.both(listOf("a.jar", "b.jar")))
    }

    @Test fun `mods and the packs the game lists can be switched off`() {
        assertTrue(OffName.appliesTo("mods/a.jar"))
        assertTrue(OffName.appliesTo("mods/1.7.10/a.jar"))
        assertTrue(OffName.appliesTo("resourcepacks/a.zip"))
        assertTrue(OffName.appliesTo("shaderpacks/A.ZIP"))
    }

    @Test fun `a config and a part of an unpacked pack cannot`() {
        assertFalse(OffName.appliesTo("config/a.toml"))
        assertFalse(OffName.appliesTo("resourcepacks/unpacked/a.zip"))
        assertFalse(OffName.appliesTo("shaderpacks/a.zip.txt"))
        assertFalse(OffName.isPackArchive("mods/a.zip"), "a mod is not a pack the game lists")
    }
}
