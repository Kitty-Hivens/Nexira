package dev.hivens.launcher.update

import dev.hivens.manifest.FileData
import dev.hivens.manifest.fileManifestOf
import dev.hivens.manifest.flatten
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What an update measures an instance by: only the paths the builds declare, a switched-off file at its own name. */
class InstanceScanTest {

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun instance(): Path = Files.createTempDirectory("scan").also { temps.add(it) }.resolve("client").also { Files.createDirectories(it) }

    private fun put(root: Path, rel: String, text: String): Path =
        root.resolve(rel).also { Files.createDirectories(it.parent); Files.writeString(it, text) }

    private fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    @Test
    fun `only the declared paths are hashed, and an absent one is left out`() {
        val root = instance()
        put(root, "mods/a.jar", "A")
        put(root, "config/c.toml", "C")
        put(root, "saves/world/level.dat", "WORLD")

        val scanned = scanInstanceState(root, setOf("mods/a.jar", "config/c.toml", "mods/gone.jar")).flatten()

        assertEquals(setOf("mods/a.jar", "config/c.toml"), scanned.keys)
        assertEquals(FileData(sha1 = sha1("A"), size = 1), scanned["mods/a.jar"])
    }

    @Test
    fun `a mod or a pack archive switched off is read at its canonical path`() {
        val root = instance()
        put(root, "mods/opt.jar.disabled", "OPT")
        put(root, "resourcepacks/faithful.zip.disabled", "RP")
        put(root, "config/opt.toml.disabled", "NOT A TOGGLE")

        val scanned = scanInstanceState(root, setOf("mods/opt.jar", "resourcepacks/faithful.zip", "config/opt.toml")).flatten()

        assertEquals(sha1("OPT"), scanned["mods/opt.jar"]?.sha1)
        assertEquals(sha1("RP"), scanned["resourcepacks/faithful.zip"]?.sha1)
        assertFalse("config/opt.toml" in scanned, "only a mod or a pack archive can be off by its name")
    }

    @Test
    fun `the enabled file wins over a stale switched-off copy`() {
        val root = instance()
        put(root, "mods/opt.jar", "ON")
        put(root, "mods/opt.jar.disabled", "OLD")
        assertEquals(sha1("ON"), scanInstanceState(root, setOf("mods/opt.jar")).flatten()["mods/opt.jar"]?.sha1)
    }

    @Test
    fun `a declared path that climbs out of the instance is not read`() {
        val root = instance()
        put(root.parent, "secret.txt", "OUTSIDE")
        put(root.parent, "mods-outside/x.jar.disabled", "OUTSIDE")

        val scanned = scanInstanceState(root, setOf("../secret.txt", "mods/../../mods-outside/x.jar")).flatten()

        assertTrue(scanned.isEmpty(), "read from outside the instance: $scanned")
    }

    @Test
    fun `the managed paths carry each file's conflict copy and, for a mod or a pack, its off name`() {
        val baseline = fileManifestOf(mapOf("mods/old.jar" to FileData(sha1 = "1")))
        val target = fileManifestOf(
            mapOf(
                "mods/new.jar" to FileData(sha1 = "2"),
                "config/a.toml" to FileData(sha1 = "3"),
                "shaderpacks/s.zip" to FileData(sha1 = "4"),
                "shaderpacks/nested/s.zip" to FileData(sha1 = "5"),
            ),
        )

        val managed = managedRealPaths(baseline, target)

        assertEquals(
            setOf(
                "mods/old.jar", "mods/old.jar.new", "mods/old.jar.disabled",
                "mods/new.jar", "mods/new.jar.new", "mods/new.jar.disabled",
                "config/a.toml", "config/a.toml.new",
                "shaderpacks/s.zip", "shaderpacks/s.zip.new", "shaderpacks/s.zip.disabled",
                "shaderpacks/nested/s.zip", "shaderpacks/nested/s.zip.new",
            ),
            managed,
        )
        assertEquals(managedRealPaths(null, target), managed - setOf("mods/old.jar", "mods/old.jar.new", "mods/old.jar.disabled"))
    }

    @Test
    fun `which paths can be switched off by name`() {
        assertTrue(hasOffName("mods/a.jar"))
        assertTrue(hasOffName("mods/1.7.10/lib.jar"))
        assertTrue(hasOffName("resourcepacks/pack.ZIP"))
        assertFalse(hasOffName("resourcepacks/folder/pack.zip"))
        assertFalse(hasOffName("config/mods/a.jar"))
        assertFalse(hasOffName("options.txt"))
    }
}
