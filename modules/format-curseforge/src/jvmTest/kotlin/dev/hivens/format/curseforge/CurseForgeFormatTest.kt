package dev.hivens.format.curseforge

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** An export is told from the many other archives with a manifest in them. */
class CurseForgeFormatTest {

    private val dir: Path = Files.createTempDirectory("format")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    private fun file(vararg entries: Pair<String, String>): Path = Files.createTempFile(dir, "pack", ".zip").also { at ->
        ZipOutputStream(Files.newOutputStream(at)).use { zip ->
            entries.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
        }
    }

    @Test
    fun `an export names a version of Minecraft in its manifest`() {
        assertTrue(CurseForgeFormat.isExport(file("manifest.json" to """{"minecraft":{"version":"1.20.1"},"manifestType":"minecraftModpack"}""")))
    }

    @Test
    fun `another archive with a manifest is none, and neither is one without`() {
        assertFalse(CurseForgeFormat.isExport(file("manifest.json" to """{"manifest_version":3,"name":"a browser extension"}""")))
        assertFalse(CurseForgeFormat.isExport(file("manifest.json" to "not json at all")))
        assertFalse(CurseForgeFormat.isExport(file("readme.txt" to "hello")))
    }
}
