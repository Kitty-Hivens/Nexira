package dev.hivens.launcher.util

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a loader picks up out of `mods/`, and what a jar says it carries for FML to lay out. */
class ModArchivesTest {

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun jar(containedDeps: String?, entries: Map<String, String> = emptyMap()): Path {
        val file = Files.createTempDirectory("jar").also { temps.add(it) }.resolve("mod.jar")
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            containedDeps?.let { mainAttributes.putValue("ContainedDeps", it) }
        }
        JarOutputStream(Files.newOutputStream(file), manifest).use { out ->
            entries.forEach { (name, text) -> out.putNextEntry(ZipEntry(name)); out.write(text.toByteArray()); out.closeEntry() }
        }
        return file
    }

    @Test
    fun `a jar or a zip loads whatever the case, anything else does not`() {
        assertTrue(ModArchives.isLoadable("cool.jar"))
        assertTrue(ModArchives.isLoadable("COOL.JAR"))
        assertTrue(ModArchives.isLoadable("legacy.zip"), "Forge 1.7.10 discovers zips")
        assertFalse(ModArchives.isLoadable("cool.jar.disabled"))
        assertFalse(ModArchives.isLoadable("readme.txt"))
        assertFalse(ModArchives.isLoadable("jar"))
    }

    /** The attribute is one long list, and a manifest wraps at 72 bytes in the middle of a name. */
    @Test
    fun `contained dependencies survive the manifest's line wrapping`() {
        val names = (1..12).map { "scala-library-component-number-$it-2.11.1.jar" }
        assertEquals(names.toSet(), ModArchives.containedDeps(jar(names.joinToString(" "))))
    }

    @Test
    fun `a contained name that points anywhere but the jar's root is dropped`() {
        val deps = ModArchives.containedDeps(jar("good.jar ../evil.jar sub/x.jar win\\y.jar   spaced.jar"))
        assertEquals(setOf("good.jar", "spaced.jar"), deps)
    }

    @Test
    fun `a jar that declares nothing, has no manifest or is not a jar carries nothing`() {
        assertEquals(emptySet(), ModArchives.containedDeps(jar(null)))
        val notAJar = Files.createTempDirectory("jar").also { temps.add(it) }.resolve("broken.jar")
        Files.writeString(notAJar, "not a zip")
        assertEquals(emptySet(), ModArchives.containedDeps(notAJar))
        assertEquals(emptySet(), ModArchives.containedDeps(notAJar.resolveSibling("missing.jar")))
    }

    @Test
    fun `a contained copy is read from the jar's root, and an absent one is null`() {
        val file = jar("dep.jar", mapOf("dep.jar" to "DEP-BYTES"))
        assertEquals("DEP-BYTES", ModArchives.readContained(file, "dep.jar") { it.readBytes().decodeToString() })
        assertNull(ModArchives.readContained(file, "other.jar") { it.readBytes() })
    }

    @Test
    fun `reading a contained copy out of what is not a jar fails loudly`() {
        val notAJar = Files.createTempDirectory("jar").also { temps.add(it) }.resolve("broken.jar")
        Files.writeString(notAJar, "not a zip")
        assertFailsWith<java.io.IOException> { ModArchives.readContained(notAJar, "dep.jar") { it.readBytes() } }
    }
}
