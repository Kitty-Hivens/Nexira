package dev.hivens.ui.host

import dev.hivens.core.data.ModuleStore
import dev.hivens.core.data.NewerBuildData
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A module's files as the host hands them: its own folder and the entries it claimed, written into and nothing else,
 * the host's files from before the modules read where it carries something over, and a newer build's file named by
 * the module.
 */
class LauncherFilesTest {

    private val root: Path = Files.createTempDirectory("launcher-files")
    private val data: Path = root.resolve("data").createDirectories()
    private val outside: Path = root.resolve("outside").createDirectories()
    private val files = LauncherFiles(data, "test.module", { setOf("themes.json") })

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        NewerBuildData.reset()
        root.deleteRecursively()
    }

    @Test
    fun `a file in the module's own folder is written, its folders made`() {
        files.publish(files.own.resolve("nested").resolve("file.json"), "{}")
        assertEquals("{}", data.resolve("modules").resolve("test.module").resolve("nested").resolve("file.json").readText())
    }

    @Test
    fun `an entry the module claimed is written where an older build reads it`() {
        files.publish(files.claimed("themes.json"), "{}")
        assertEquals("{}", data.resolve("themes.json").readText())
    }

    @Test
    fun `an entry the module did not claim is none of its files`() {
        assertFailsWith<IllegalArgumentException> { files.claimed("accounts.json") }
        assertFailsWith<IllegalArgumentException> { files.publish(data.resolve("accounts.json"), "{}") }
        assertFailsWith<IllegalArgumentException> { files.publish(data.resolve("modules").resolve("another").resolve("file.json"), "{}") }
        assertFalse(data.resolve("accounts.json").exists())
    }

    @Test
    fun `a file outside the module's files is refused, however it is spelled`() {
        assertFailsWith<IllegalArgumentException> { files.publish(outside.resolve("file.json"), "{}") }
        assertFailsWith<IllegalArgumentException> { files.publish(files.own.resolve("..").resolve("..").resolve("..").resolve("outside").resolve("file.json"), "{}") }
        assertFailsWith<IllegalArgumentException> { files.publish(files.own, "{}") }
        assertFalse(outside.resolve("file.json").exists())
    }

    @Test
    fun `a link in the module's files that leads out of them is refused, a folder or the file itself`() {
        files.own.createDirectories()
        Files.createSymbolicLink(files.own.resolve("away"), outside)
        Files.createSymbolicLink(data.resolve("themes.json"), outside.resolve("theirs.json"))
        Files.writeString(outside.resolve("theirs.json"), "kept")

        assertFailsWith<IllegalArgumentException> { files.publish(files.own.resolve("away").resolve("file.json"), "{}") }
        assertFailsWith<IllegalArgumentException> { files.publish(files.claimed("themes.json"), "{}") }
        assertFalse(outside.resolve("file.json").exists())
        assertEquals("kept", outside.resolve("theirs.json").readText())
    }

    @Test
    fun `the host's files from before the modules are handed over to read, and only those`() {
        assertEquals(data.resolve("customization.json"), files.carried("customization.json"))
        assertNull(files.carried("settings.json"))
    }

    @Test
    fun `a file a newer build wrote is put on record under the module and the name it gives it`() {
        NewerBuildData.reset()
        files.newerBuild(files.claimed("themes.json"), "test.file")
        assertEquals(setOf(ModuleStore("test.module", "test.file")), NewerBuildData.modulesWithReason().keys)
        assertTrue(NewerBuildData.affected().isEmpty())
    }
}
