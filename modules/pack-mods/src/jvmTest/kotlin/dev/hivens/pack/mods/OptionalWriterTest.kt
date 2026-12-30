package dev.hivens.pack.mods

import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.BuildReader
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.SourcePackWork
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OptionalWriterTest {
    private val sandbox: Path = Files.createTempDirectory("optional-writer")
    private val packRepository = spyk<PackRepository>()
    private val contents = mockk<BuildReader>()

    @AfterTest
    fun tearDown() = sandbox.toFile().deleteRecursively().let { }

    private fun writer(scope: CoroutineScope): OptionalWriter {
        val source = object : SourcePackWork {
            override val contents = this@OptionalWriterTest.contents
        }
        return OptionalWriter(packRepository, PackWorks { source }, sandbox, scope)
    }

    private fun packInstance(id: String) = PackInstance(
        id = id, packRef = PackReference(PackOrigin("Shelf"), "pack", "2026.05.01.1"), displayName = id, instanceDirName = id,
        createdAtEpoch = 0L, pinnedPackVersion = "2026.05.01.1",
    ).also { Files.createDirectories(sandbox.resolve("instances").resolve(id)) }

    /**
     * A toggle owns one field and must write only that one.
     *
     * The record the Content tab holds was captured when it rendered. An apply
     * committing in between moves the pinned version and both manifests, and writing
     * the captured copy back whole put all three back to the build the update had
     * just left, so a checkbox silently undid an update.
     */
    @Test
    fun `an optional-content flip does not write back the build the update just left`() = runTest {
        val stale = packInstance("i-toggle")
        // What the registry holds by the time the flip lands: the apply has moved on.
        val applied = stale.copy(
            packRef = stale.packRef.copy(version = "2026.06.01.1"),
            pinnedPackVersion = "2026.06.01.1",
        )
        val puts = mutableListOf<PackInstance>()
        coEvery { packRepository.get("i-toggle") } returns applied
        coEvery { contents.read(any(), "2026.06.01.1") } returns BuildContents(emptyList())
        coJustRun { packRepository.put(capture(puts)) }

        assertTrue(writer(this).choose(stale, BuildContents(emptyList()), listOf(ContentToggle("modrinth:abc", enabled = false))).await())

        val written = puts.single()
        assertEquals("2026.06.01.1", written.pinnedPackVersion, "the flip must not roll the pin back")
        assertEquals("2026.06.01.1", written.packRef.version, "nor the reference it was applied to")
        assertEquals(
            listOf(ContentToggle("modrinth:abc", enabled = false)),
            written.optionalContent,
            "and the field the toggle does own is the one that changed",
        )
    }

    /** The names the choice was made on are gone with the build, so nothing was renamed and the mod loaded though it was off. */
    @Test
    fun `a mod switched while its pack was updated is switched under the name the new build gives it`() = runTest {
        fun build(file: String) = BuildContents(listOf(BuildEntry("mods/$file", key = "modrinth:a", sha1 = file, size = 1, optional = true)))
        val seen = packInstance("i-moved")
        val updated = seen.copy(packRef = seen.packRef.copy(version = "2"), pinnedPackVersion = "2")
        val puts = mutableListOf<PackInstance>()
        coEvery { packRepository.get(seen.id) } answers { puts.lastOrNull() ?: updated }
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { contents.read(any(), "2") } returns build("a-2.jar")
        val mods = Files.createDirectories(sandbox.resolve("instances").resolve(seen.instanceDirName).resolve("mods"))
        Files.writeString(mods.resolve("a-2.jar"), "a-2.jar")

        assertTrue(writer(this).choose(seen, build("a-1.jar"), listOf(ContentToggle("modrinth:a", enabled = false))).await())

        assertTrue(Files.exists(mods.resolve("a-2.jar.disabled")))
        assertFalse(Files.exists(mods.resolve("a-2.jar")))
    }

    /** The switch stayed where the player put it and the record kept a choice no file had taken. */
    @Test
    fun `a choice the files do not take goes back on the record and is told to have failed`() = runTest {
        val pack = packInstance("i-refused").copy(optionalContent = listOf(ContentToggle("out", enabled = true)))
        val puts = mutableListOf<PackInstance>()
        coEvery { packRepository.get(pack.id) } answers { puts.lastOrNull() ?: pack }
        coJustRun { packRepository.put(capture(puts)) }
        val build = BuildContents(listOf(BuildEntry("mods/../../out.jar", key = "out", sha1 = "x", size = 1, optional = true)))

        val written = writer(this).choose(pack, build, listOf(ContentToggle("out", enabled = false)))

        assertEquals(false, written.await())
        assertEquals(pack.optionalContent, puts.last().optionalContent)
    }
}
