package dev.hivens.source.modrinth

import dev.hivens.services.LevelServices
import io.mockk.every
import io.mockk.mockk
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

/** A `.mrpack` is told by its index, whatever its file is called. */
class MrpackFormatTest {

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
    fun `an archive with the index at its root is one, and one without is not`() {
        val format = MrpackFormat.open(mockk<LevelServices> { every { get(MrpackInstaller::class) } returns mockk<MrpackInstaller>() })
        assertTrue(format.holds(file("modrinth.index.json" to "{}")))
        assertFalse(format.holds(file("manifest.json" to "{}")))
        assertFalse(format.holds(file("nested/modrinth.index.json" to "{}")))
    }
}
