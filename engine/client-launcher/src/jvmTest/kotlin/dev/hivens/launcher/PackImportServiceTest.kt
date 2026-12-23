package dev.hivens.launcher

import dev.hivens.packs.api.ArchiveFault
import dev.hivens.packs.api.PackArchiveRefused
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import io.mockk.mockk
import kotlinx.coroutines.test.runTest

class PackImportServiceTest {

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() {
        temps.forEach { val _ = runCatching { Files.deleteIfExists(it) } }
    }

    private fun zipWith(vararg entries: String): Path {
        val f = Files.createTempFile("import-test", ".zip").also { temps.add(it) }
        ZipOutputStream(Files.newOutputStream(f)).use { zos ->
            entries.forEach { name ->
                zos.putNextEntry(ZipEntry(name)); zos.write("{}".toByteArray()); zos.closeEntry()
            }
        }
        return f
    }

    @Test
    fun `mrpack index is detected as Mrpack`() {
        assertEquals(
            PackArchiveKind.Mrpack,
            detectPackArchiveKind(zipWith("modrinth.index.json", "overrides/config/x.txt")),
        )
    }

    @Test
    fun `curseforge manifest is detected as CurseForge`() {
        assertEquals(
            PackArchiveKind.CurseForge,
            detectPackArchiveKind(zipWith("manifest.json", "overrides/mods/x.jar")),
        )
    }

    /** What a pack still being exported looks like: the entries are there and the end of the archive is not. */
    @Test
    fun `an archive cut short is refused as damaged`() = runTest {
        val whole = Files.readAllBytes(zipWith("modrinth.index.json", "overrides/config/x.txt"))
        val cut = Files.createTempFile("import-test", ".mrpack").also { temps.add(it) }
        Files.write(cut, whole.copyOf(whole.size / 2))

        val refused = assertFailsWith<PackArchiveRefused> { PackImportService(mockk(), mockk()).import(cut) }
        assertEquals(ArchiveFault.Damaged, refused.fault)
    }

    @Test
    fun `an archive whose contents do not read is refused as damaged`() {
        val bytes = Files.readAllBytes(zipWith("overrides/config/x.txt"))
        val name = "overrides/config/x.txt"
        // The first byte of the entry's deflated data, right after its local header and its name.
        bytes[30 + name.length] = 0x07
        val broken = Files.createTempFile("import-test", ".mrpack").also { temps.add(it) }
        Files.write(broken, bytes)

        val refused = assertFailsWith<PackArchiveRefused> {
            ZipFile(broken.toFile()).use { zip -> readingArchive(zip.name) { zip.getInputStream(zip.getEntry(name)).readBytes() } }
        }
        assertEquals(ArchiveFault.Damaged, refused.fault)
    }

    @Test
    fun `an archive that holds no pack is refused as one`() = runTest {
        val refused = assertFailsWith<PackArchiveRefused> { PackImportService(mockk(), mockk()).import(zipWith("readme.txt")) }
        assertEquals(ArchiveFault.NotAPack, refused.fault)
    }

    @Test
    fun `an archive with neither index is Unknown`() {
        assertEquals(PackArchiveKind.Unknown, detectPackArchiveKind(zipWith("readme.txt")))
    }

    @Test
    fun `the modrinth index wins when both indexes are present`() {
        assertEquals(
            PackArchiveKind.Mrpack,
            detectPackArchiveKind(zipWith("modrinth.index.json", "manifest.json")),
        )
    }
}
