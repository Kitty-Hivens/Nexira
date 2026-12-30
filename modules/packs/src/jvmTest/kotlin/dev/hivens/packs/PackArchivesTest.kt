package dev.hivens.packs

import dev.hivens.module.api.TakenContribution
import dev.hivens.packs.api.ArchiveFault
import dev.hivens.packs.api.PackArchiveRefused
import dev.hivens.packs.api.PackFormat
import dev.hivens.packs.api.PackFormatContribution
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.readingArchive
import dev.hivens.services.LevelServices
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** A file is imported by the format that holds it, whoever brings the format. */
class PackArchivesTest {

    private val dir: Path = Files.createTempDirectory("pack-archives")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    private fun file(name: String, vararg entries: String): Path = dir.resolve(name).also { at ->
        ZipOutputStream(Files.newOutputStream(at)).use { zip -> entries.forEach { zip.putNextEntry(ZipEntry(it)); zip.write("{}".toByteArray()); zip.closeEntry() } }
    }

    /** A format whose packs have [index] in them. The pack it makes carries its [id]. */
    private open class Indexed(override val id: String, override val endings: List<String>, private val index: String) : PackFormatContribution {
        override val label: String = id

        override fun open(services: LevelServices): PackFormat = object : PackFormat {
            override fun holds(file: Path): Boolean = readingArchive(file.fileName.toString()) { ZipFile(file.toFile()).use { it.getEntry(index) != null } }

            override suspend fun install(file: Path, onReserveDir: (Path) -> Unit, progress: (Int, Int, String) -> Unit): PackInstance =
                PackInstance(id = id, packRef = PackReference(PackOrigin.Local, id), displayName = id, instanceDirName = id, createdAtEpoch = 0)
        }
    }

    private val one = Indexed("one", listOf("one"), "one.json")
    private val two = Indexed("two", listOf("zip"), "two.json")

    private fun archives(vararg formats: PackFormatContribution) =
        PackArchives(MutableStateFlow(formats.map { TakenContribution("module.${it.id}", it, mockk()) }))

    @Test
    fun `what is inside decides, and not the name`() = runTest {
        assertEquals("one", archives(two, one).import(file("a.zip", "one.json")).id)
        assertEquals("two", archives(two, one).import(file("a.one", "two.json")).id)
    }

    @Test
    fun `of two formats that hold a file the one with its ending is taken`() = runTest {
        assertEquals("one", archives(two, one).import(file("a.one", "one.json", "two.json")).id)
        assertEquals("two", archives(one, two).import(file("a.zip", "one.json", "two.json")).id)
    }

    @Test
    fun `a file no format holds is no pack, and neither is any where none is brought`() = runTest {
        assertEquals(ArchiveFault.NotAPack, assertFailsWith<PackArchiveRefused> { archives(one, two).import(file("a.zip", "readme.txt")) }.fault)
        assertEquals(ArchiveFault.NotAPack, assertFailsWith<PackArchiveRefused> { archives().import(file("b.zip", "one.json")) }.fault)
    }

    /** What a pack still being exported looks like: the entries are there and the end of the archive is not. */
    @Test
    fun `an archive cut short is refused as damaged`() = runTest {
        val whole = Files.readAllBytes(file("a.one", "one.json", "config/x.txt"))
        val cut = Files.write(dir.resolve("cut.one"), whole.copyOf(whole.size / 2))
        assertEquals(ArchiveFault.Damaged, assertFailsWith<PackArchiveRefused> { archives(one).import(cut) }.fault)
    }

    @Test
    fun `an archive whose contents do not read is refused as damaged`() {
        val name = "config/x.txt"
        val bytes = Files.readAllBytes(file("a.one", name))
        // The first byte of the entry's deflated data, right after its local header and its name.
        bytes[30 + name.length] = 0x07
        val broken = Files.write(dir.resolve("broken.one"), bytes)
        val refused = assertFailsWith<PackArchiveRefused> {
            ZipFile(broken.toFile()).use { zip -> readingArchive(zip.name) { zip.getInputStream(zip.getEntry(name)).readBytes() } }
        }
        assertEquals(ArchiveFault.Damaged, refused.fault)
    }

    @Test
    fun `a format that breaks does not keep the others from the file`() = runTest {
        val broken = object : Indexed("broken", listOf("one"), "one.json") {
            override fun open(services: LevelServices): PackFormat = error("out of order")
        }
        assertEquals("one", archives(broken, one).import(file("a.one", "one.json")).id)
    }

    @Test
    fun `the endings are those of every format, each once`() {
        val taken = listOf(one, two, Indexed("three", listOf("zip", "three"), "x")).map { TakenContribution("m", it as PackFormatContribution, mockk<LevelServices>()) }
        assertEquals(listOf("one", "zip", "three"), PackArchives.endingsOf(taken))
    }
}
