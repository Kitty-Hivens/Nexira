package dev.hivens.pack.content

import dev.hivens.manifest.FileData
import dev.hivens.manifest.fileManifestOf
import dev.hivens.manifest.flatten
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class InstanceScanTest {

    private val home: Path = Files.createTempDirectory("scan")
    private val dir: Path = home.resolve("instance").createDirectories()

    @AfterTest fun cleanUp() {
        Files.walk(home).use { all -> all.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
    }

    private fun place(rel: String, body: String = rel) {
        val file = dir.resolve(rel)
        file.parent.createDirectories()
        file.writeText(body)
    }

    private fun scanned(vararg paths: String) = scanInstanceState(dir, paths.toSet()).flatten()

    @Test fun `a switched-off mod and pack count at their own path`() {
        place("mods/a.jar.disabled", "a")
        place("resourcepacks/b.zip.disabled", "bb")

        val found = scanned("mods/a.jar", "resourcepacks/b.zip")

        assertEquals(setOf("mods/a.jar", "resourcepacks/b.zip"), found.keys)
        assertEquals(2L, found.getValue("resourcepacks/b.zip").size)
    }

    @Test fun `the file in use wins over its switched-off copy`() {
        place("mods/a.jar", "in use")
        place("mods/a.jar.disabled", "stale and longer")

        assertEquals("in use".length.toLong(), scanned("mods/a.jar").getValue("mods/a.jar").size)
    }

    @Test fun `a config has no off name, so its lookalike is not it`() {
        place("config/a.toml.disabled")

        assertEquals(emptySet(), scanned("config/a.toml").keys)
    }

    @Test fun `a path that leaves the instance is not read`() {
        home.resolve("outside.jar").writeText("x")

        assertEquals(emptySet(), scanned("mods/../../outside.jar").keys)
    }

    @Test fun `an update manages every name a declared file can be under`() {
        val data = FileData(sha1 = "0", size = 1)

        val managed = managedRealPaths(
            fileManifestOf(mapOf("mods/old.jar" to data)),
            fileManifestOf(mapOf("config/a.toml" to data)),
        )

        assertEquals(
            setOf("mods/old.jar", "mods/old.jar.new", "mods/old.jar.disabled", "config/a.toml", "config/a.toml.new"),
            managed,
        )
    }
}
