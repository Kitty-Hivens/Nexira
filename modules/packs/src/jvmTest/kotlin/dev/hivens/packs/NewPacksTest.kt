package dev.hivens.packs

import dev.hivens.launcher.PackImportService
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.packs.api.CreatePackRequest
import dev.hivens.packs.api.ImportPackRequest
import dev.hivens.packs.api.PackArchive
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.widget.api.PickedCopies
import io.mockk.coEvery
import io.mockk.mockk
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** A pack made from nothing and one out of a file, as the packs' commands ask for them. */
class NewPacksTest {

    private val dir: Path = Files.createTempDirectory("new-packs")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    private val made = PackInstance(id = "made", packRef = PackReference(PackOrigin.Local, "made"), displayName = "Made", instanceDirName = "made", createdAtEpoch = 0)

    private fun CoroutineScope.actions(creator: LocalPackCreator = mockk(), imports: PackImportService = mockk()) = LauncherPackActions(
        controller = mockk(),
        host = mockk(),
        installService = PackInstallService({ _, _, _ -> error("not a catalogue install") }, this),
        operations = mockk(),
        updater = mockk(),
        hub = mockk(),
        instances = mockk(),
        packs = mockk(),
        sources = mockk(),
        creator = creator,
        imports = imports,
        iconOf = { null },
        copies = PickedCopies.scratch(dir),
    )

    private suspend fun LauncherPackActions.end(key: String) = installs.first { it[key]?.phase.let { at -> at != null && at !is InstallPhase.Running } }.getValue(key)

    @Test
    fun `a pack is made as the request says, under the key it chose`() = runBlocking {
        val creator = mockk<LocalPackCreator>()
        coEvery { creator.create("Mine", "1.20.1", "fabric", "0.16", any(), any()) } returns made
        val actions = actions(creator = creator)
        actions.create(CreatePackRequest("my-key", "Mine", "1.20.1", "fabric", "0.16"))
        val end = actions.end("my-key")
        assertEquals("Mine", end.title)
        assertEquals(InstallPhase.Succeeded("made"), end.phase)
    }

    @Test
    fun `a file with no path is copied for its import and the copy goes after it`() = runBlocking {
        var read: Path? = null
        val imports = mockk<PackImportService>()
        coEvery { imports.import(any(), any(), any()) } answers {
            read = firstArg<Path>().also { assertEquals("content", Files.readString(it)) }
            made
        }
        val actions = actions(imports = imports)
        actions.import(
            ImportPackRequest("from-phone", object : PackArchive {
                override val name = "pack.mrpack"
                override val path: String? = null
                override fun openStream(): InputStream = "content".byteInputStream()
            }),
        )
        assertEquals(InstallPhase.Succeeded("made"), actions.end("from-phone").phase)
        assertFalse(Files.exists(checkNotNull(read)))
    }
}
