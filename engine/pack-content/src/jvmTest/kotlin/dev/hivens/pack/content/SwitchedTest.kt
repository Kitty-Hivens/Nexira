package dev.hivens.pack.content

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The files of a pack under their own names and their off ones. */
class SwitchedTest {
    private val dir: Path = createTempDirectory("switched")
    private val switched = Switched(dir)

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
    }

    private fun put(path: String) {
        val file = dir.resolve(path)
        Files.createDirectories(file.parent)
        file.writeText(path)
    }

    @Test
    fun `each file gets the name its value asks for, with the bytes it had`() {
        listOf("mods/a.jar", "mods/b.jar.disabled", "resourcepacks/c.zip").forEach(::put)
        assertEquals(emptyList(), switched.apply(mapOf("mods/a.jar" to false, "mods/b.jar" to true, "resourcepacks/c.zip" to false)))
        assertEquals("mods/a.jar", dir.resolve("mods/a.jar.disabled").readText())
        assertEquals("mods/b.jar.disabled", dir.resolve("mods/b.jar").readText())
        assertTrue(dir.resolve("resourcepacks/c.zip.disabled").exists())
        assertFalse(dir.resolve("mods/a.jar").exists())
    }

    @Test
    fun `a file with no off name, one that is missing and one under both names are left as they are`() {
        listOf("config/x.json", "mods/both.jar", "mods/both.jar.disabled").forEach(::put)
        assertEquals(emptyList(), switched.apply(mapOf("config/x.json" to false, "mods/gone.jar" to false, "mods/both.jar" to false)))
        assertTrue(dir.resolve("config/x.json").exists())
        assertTrue(dir.resolve("mods/both.jar").exists() && dir.resolve("mods/both.jar.disabled").exists())
    }

    @Test
    fun `a pack is on or off as it lies, and a mod is the build's to say`() {
        listOf("resourcepacks/on.zip", "resourcepacks/off.zip.disabled", "mods/off.jar.disabled").forEach(::put)
        assertEquals(true, switched.placed("resourcepacks/on.zip"))
        assertEquals(false, switched.placed("resourcepacks/off.zip"))
        assertNull(switched.placed("resourcepacks/gone.zip"))
        assertNull(switched.placed("mods/off.jar"))
    }

    @Test
    fun `a path that leads out of the pack is refused`() {
        assertFailsWith<Exception> { switched.apply(mapOf("mods/../../out.jar" to false)) }
    }
}
