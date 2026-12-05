package dev.hivens.module

import org.gradle.testfixtures.ProjectBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What the build writes into an artifact, read back by the loader's own reader.
 *
 * The one thing that can quietly break here is the two sides disagreeing: a build that writes a manifest nothing can
 * read looks like a build that works. Since the writer and the reader are now the same code, these tests are what
 * keeps them the same code, rather than a second description of the format.
 */
class WriteModuleManifestTest {

    private fun written(declare: ModuleDeclaration.() -> Unit): String {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(ModuleManifestPlugin::class.java)
        project.extensions.getByType(ModuleDeclaration::class.java).declare()
        val task = project.tasks.getByName("writeModuleManifest") as WriteModuleManifest
        task.write()
        return task.into.get().asFile.readText()
    }

    private fun read(text: String): ModuleManifest {
        val read = ModuleManifestFormat.read(ModuleManifestFormat.fields(text))
        assertIs<ModuleManifestFormat.Read.Manifest>(read, text)
        return read.manifest
    }

    @Test
    fun `what a build file declares is what a loader reads`() {
        val text = written {
            id.set("nexira.window.sdl")
            name.set("Window")
            entry.set("dev.hivens.window.sdl.Start")
            provides("nexira.window" to "1.0")
            requires("nexira.window.api" to "1.0", "nexira.platform" to "2.3")
            uses("nexira.cursor" to "1.1")
        }

        assertEquals(
            ModuleManifest(
                id = "nexira.window.sdl",
                version = ApiVersion(1, 0),
                name = "Window",
                provides = mapOf("nexira.window" to ApiVersion(1, 0)),
                requires = mapOf("nexira.window.api" to ApiVersion(1, 0), "nexira.platform" to ApiVersion(2, 3)),
                uses = mapOf("nexira.cursor" to ApiVersion(1, 1)),
                entry = "dev.hivens.window.sdl.Start",
            ),
            read(text),
        )
    }

    @Test
    fun `a module that declares only an id reads as one, and says so about itself`() {
        val manifest = read(written { id.set("nexira.sdl.keys") })
        assertEquals("nexira.sdl.keys", manifest.id)
        assertEquals(ApiVersion(1, 0), manifest.version)
        assertEquals("", manifest.name)
        assertEquals(emptyMap(), manifest.provides)
        // Its own id is what others depend on, which the graph takes from the manifest and not from `provides`.
        assertEquals(mapOf("nexira.sdl.keys" to ApiVersion(1, 0)), manifest.node().offers)
    }

    @Test
    fun `the file carries a line saying where it came from, and a comment is not a field`() {
        val text = written { id.set("nexira.a") }
        assertTrue(text.startsWith("#"), text)
        assertTrue("ModuleManifestPlugin" in text.lineSequence().first(), text)
        assertEquals(setOf("id", "version"), ModuleManifestFormat.fields(text).keys)
    }

    @Test
    fun `a declaration a loader would refuse fails the build that wrote it`() {
        // An id of the wrong shape, which the manifest itself refuses.
        assertFailsWith<IllegalArgumentException> { written { id.set("Nexira Window") } }
        // A version that is not major.minor, in either place one is written.
        assertTrue("not major.minor" in assertFailsWith<IllegalStateException> {
            written { id.set("nexira.a"); version.set("1") }
        }.message.orEmpty())
        assertTrue("not major.minor" in assertFailsWith<IllegalStateException> {
            written { id.set("nexira.a"); provides("nexira.b" to "one") }
        }.message.orEmpty())
        // A name that is both required and used, which cannot both be true.
        assertFailsWith<IllegalArgumentException> {
            written { id.set("nexira.a"); requires("nexira.b" to "1.0"); uses("nexira.b" to "1.0") }
        }
    }

    @Test
    fun `a project that applies the plugin and declares no id says so`() {
        assertTrue("declares no id" in assertFailsWith<IllegalStateException> { written { } }.message.orEmpty())
    }

    @Test
    fun `the file lands where a loader looks`() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(ModuleManifestPlugin::class.java)
        project.extensions.getByType(ModuleDeclaration::class.java).id.set("nexira.a")
        val task = project.tasks.getByName("writeModuleManifest") as WriteModuleManifest
        // Compared with one separator, because the path being checked against is a path INSIDE an artifact, where
        // the separator is always a slash, and the one being checked is the file system's, where on Windows it is
        // not. The file landed in the right place there all along and this said otherwise.
        val landed = task.into.get().asFile.invariantSeparatorsPath
        assertTrue(landed.endsWith(ModuleManifestFormat.PATH), landed)
    }
}
