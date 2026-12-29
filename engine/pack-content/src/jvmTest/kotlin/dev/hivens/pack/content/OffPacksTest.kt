package dev.hivens.pack.content

import dev.hivens.files.DirectoryLock
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The launcher switches no resource or shader pack, so one it left off by its name is given that name back. */
class OffPacksTest {

    private val dir: Path = createTempDirectory("off-packs")

    @AfterTest fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun file(path: String, text: String = path) {
        Files.createDirectories(dir.resolve(path).parent)
        Files.writeString(dir.resolve(path), text)
    }

    @Test fun `packs get their names back and stay off in the game`() {
        file("resourcepacks/a.zip.disabled")
        file("shaderpacks/s.zip.disabled")
        file("options.txt", "fov:0.5\nresourcePacks:[\"vanilla\",\"file/a.zip\",\"file/b.zip\"]\nlang:ru_ru\n")

        assertEquals(listOf("resourcepacks/a.zip", "shaderpacks/s.zip"), OffPacks.putBack(dir))

        assertEquals("resourcepacks/a.zip.disabled", dir.resolve("resourcepacks/a.zip").readText())
        assertTrue(Files.exists(dir.resolve("shaderpacks/s.zip")))
        assertEquals("fov:0.5\nresourcePacks:[\"vanilla\",\"file/b.zip\"]\nlang:ru_ru\n", dir.resolve("options.txt").readText())
        assertEquals(emptyList(), OffPacks.putBack(dir), "once")
    }

    @Test fun `shaders given back stay off with the mod that draws them, and other shaders stay on`() {
        listOf("one.zip", "Two words.zip").forEach { file("shaderpacks/$it.disabled") }
        file("optionsshaders.txt", "antialiasingLevel=0\nshaderPack=one.zip\n")
        file("config/iris.properties", "#a comment\nenableShaders=true\nshaderPack=Two words.zip\n")
        file("config/oculus.properties", "enableShaders=true\nshaderPack=mine.zip\n")

        assertEquals(2, OffPacks.putBack(dir).size)

        assertEquals("antialiasingLevel=0\nshaderPack=OFF\n", dir.resolve("optionsshaders.txt").readText())
        assertEquals("#a comment\nshaderPack=Two words.zip\nenableShaders=false\n", dir.resolve("config/iris.properties").readText())
        assertEquals("enableShaders=true\nshaderPack=mine.zip\n", dir.resolve("config/oculus.properties").readText())
    }

    @Test fun `a mod, a pack whose name is taken and a file that is no pack stay as they lie`() {
        listOf("mods/m.jar.disabled", "resourcepacks/a.zip", "resourcepacks/a.zip.disabled", "shaderpacks/s.zip.txt.disabled").forEach { file(it) }
        val options = "resourcePacks:[\"a.zip\"]\n"
        file("options.txt", options)

        assertEquals(emptyList(), OffPacks.putBack(dir))

        assertFalse(Files.exists(dir.resolve("mods/m.jar")))
        assertEquals("resourcepacks/a.zip", dir.resolve("resourcepacks/a.zip").readText())
        assertEquals(options, dir.resolve("options.txt").readText())
    }

    @Test fun `while an update holds the pack nothing is put back and nobody waits`() = runTest {
        file("resourcepacks/a.zip.disabled")
        DirectoryLock.withLock(dir) { assertEquals(emptyList(), OffPacks.putBackIfFree(dir)) }
        assertTrue(Files.exists(dir.resolve("resourcepacks/a.zip.disabled")))
        assertEquals(listOf("resourcepacks/a.zip"), OffPacks.putBackIfFree(dir))
    }

    @Test fun `a folder with neither packs nor options is left alone`() {
        assertEquals(emptyList(), OffPacks.putBack(dir))
        file("resourcepacks/a.zip.disabled")
        assertEquals(listOf("resourcepacks/a.zip"), OffPacks.putBack(dir))
        assertFalse(Files.exists(dir.resolve("options.txt")))
    }
}
