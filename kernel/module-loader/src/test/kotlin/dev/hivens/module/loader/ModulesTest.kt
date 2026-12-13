package dev.hivens.module.loader

import dev.hivens.module.ApiVersion
import dev.hivens.module.ModuleManifest
import dev.hivens.module.ModuleManifestFormat
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Artifacts read as modules, which is the line between a module and a directory on the classpath.
 *
 * The thing worth proving is that nothing here knows what any of these modules are FOR. It reads what each says
 * about itself and binds a name to whoever provides it, and that is all a loader may know.
 */
class ModulesTest {

    private val dir: Path = Files.createTempDirectory("nexira-modules")

    @AfterTest
    fun clean() {
        Files.walk(dir).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
    }

    private fun jar(name: String, manifest: ModuleManifest?): Path {
        val at = dir.resolve("$name.jar")
        ZipOutputStream(Files.newOutputStream(at)).use { zip ->
            zip.putNextEntry(ZipEntry("a/Class.class"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
            if (manifest != null) {
                zip.putNextEntry(ZipEntry(ModuleManifestFormat.PATH))
                zip.write(ModuleManifestFormat.text(manifest).encodeToByteArray())
                zip.closeEntry()
            }
        }
        return at
    }

    private fun manifest(id: String, provides: String? = null, requires: List<String> = emptyList()) = ModuleManifest(
        id = id,
        version = ApiVersion(1, 0),
        provides = provides?.let { mapOf(it to ApiVersion(1, 0)) }.orEmpty(),
        requires = requires.associateWith { ApiVersion(1, 0) },
    )

    @Test
    fun `a contract is bound to whoever provides it, whatever the module is called`() {
        val api = jar("api", manifest("nexira.window.api", provides = "nexira.window.api"))
        val sdl = jar("sdl", manifest("nexira.window.sdl", provides = "nexira.window", requires = listOf("nexira.window.api")))
        val user = jar("shell", manifest("nexira.shell", requires = listOf("nexira.window")))

        val loaded = Modules.read(listOf(user, sdl, api))

        assertEquals(listOf("nexira.window.api", "nexira.window.sdl", "nexira.shell"), loaded.graph.order)
        assertEquals("nexira.window.sdl", loaded.graph.providerOf("nexira.window"), "the name, not the module, is what was required")
    }

    /** A second provider of one name does not fight the first: the first owns it and the other waits, named. */
    @Test
    fun `two providers of one contract do not both run`() {
        val first = jar("first", manifest("nexira.window.sdl", provides = "nexira.window"))
        val second = jar("second", manifest("nexira.window.awt", provides = "nexira.window"))
        val loaded = Modules.read(listOf(first, second))
        assertEquals("nexira.window.sdl", loaded.graph.providerOf("nexira.window"))
        assertTrue(loaded.graph.order.containsAll(listOf("nexira.window.sdl", "nexira.window.awt")))
    }

    @Test
    fun `a module whose contract nobody provides waits, and says which name is missing`() {
        val loaded = Modules.read(listOf(jar("shell", manifest("nexira.shell", requires = listOf("nexira.window")))))
        assertEquals(emptyList(), loaded.graph.order)
        assertTrue("nexira.window" in loaded.graph.waiting.getValue("nexira.shell").toString())
    }

    /** An ordinary library is not a fault, and a broken module is not a dead launcher. */
    @Test
    fun `a jar with no manifest is a library and a broken one is named`() {
        val library = jar("library", null)
        val broken = dir.resolve("broken.jar").also { it.writeText("not a zip at all") }
        val good = jar("good", manifest("nexira.good", provides = "nexira.good"))

        val loaded = Modules.read(listOf(library, broken, good))

        assertIs<Modules.Found.NotAModule>(loaded.found.single { it.at == library })
        val why = assertIs<Modules.Found.Unreadable>(loaded.found.single { it.at == broken }).why
        assertTrue(why.isNotBlank(), "a broken artifact must say what is wrong with it")
        assertEquals(listOf("nexira.good"), loaded.graph.order, "one bad artifact does not stop the rest")
    }

    /** A module is a module from a directory too, so a developer's own build loads like an installed one. */
    @Test
    fun `a directory carrying a manifest is a module`() {
        val unpacked = dir.resolve("unpacked").also { it.createDirectories() }
        unpacked.resolve(ModuleManifestFormat.PATH).also { it.parent.createDirectories() }
            .writeText(ModuleManifestFormat.text(manifest("nexira.unpacked", provides = "nexira.unpacked")))
        val loaded = Modules.read(listOf(unpacked))
        assertEquals(listOf("nexira.unpacked"), loaded.graph.order)
    }

    /** Switched off is a reason, not an absence: what needed it says so by name. */
    @Test
    fun `a module switched off stops what required it, with the reason`() {
        val api = jar("api", manifest("nexira.window.sdl", provides = "nexira.window"))
        val user = jar("shell", manifest("nexira.shell", requires = listOf("nexira.window")))
        val loaded = Modules.read(listOf(api, user), off = setOf("nexira.window.sdl"))
        assertEquals(emptyList(), loaded.graph.order)
        assertTrue("nexira.window.sdl" in loaded.graph.waiting.getValue("nexira.shell").toString())
    }
}
