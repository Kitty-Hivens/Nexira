package dev.hivens.app.files

import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.information.api.AppInformationApi
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SystemAppFilesTest {
    private val home: Path = Files.createTempDirectory("app-files")

    private fun files(os: String, name: String = "Nexira", vararg env: Pair<String, String>) = SystemAppFiles(name, os, home) { env.toMap()[it] }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = home.deleteRecursively()

    @Test
    fun `each system has its own place, under the name the application goes by`() {
        val data = home.resolve("data")
        assertEquals(data.resolve("Nexira"), files("Windows 11", env = arrayOf("LOCALAPPDATA" to data.toString())).folder)
        assertEquals(home.resolve("AppData").resolve("Local").resolve("Nexira"), files("Windows 10").folder)
        listOf("Mac OS X", "Darwin").forEach { assertEquals(home.resolve("Library").resolve("Application Support").resolve("Nexira"), files(it).folder) }
        assertEquals(data.resolve("nexira"), files("Linux", env = arrayOf("XDG_DATA_HOME" to data.toString())).folder)
        assertEquals(home.resolve(".local").resolve("share").resolve("nexira"), files("Linux").folder)
    }

    @Test
    fun `an application of another name keeps apart from this one in all three ways`() {
        home.resolve(".nexira.conf").writeText("data-dir=${home.resolve("theirs")}")
        val other = files("Linux", "Other", "NEXIRA_DATA_DIR" to home.resolve("theirs").toString())
        assertEquals(home.resolve(".local").resolve("share").resolve("other"), other.folder)
        assertEquals(home.resolve("own"), files("Linux", "Other", "OTHER_DATA_DIR" to home.resolve("own").toString()).folder)
    }

    @Test
    fun `the environment wins over what the person chose, and a blank one says nothing`() {
        home.resolve(".nexira.conf").writeText("data-dir=${home.resolve("chosen")}")
        assertEquals(home.resolve("chosen"), files("Linux").folder)
        assertEquals(home.resolve("chosen"), files("Linux", env = arrayOf("NEXIRA_DATA_DIR" to "  ")).folder)
        assertEquals(home.resolve("env"), files("Linux", env = arrayOf("NEXIRA_DATA_DIR" to home.resolve("env").toString())).folder)
    }

    /** One object lives through the start, and the start is when the folder changes. A kept answer wrote into the old one. */
    @Test
    fun `the same object answers the new folder once the move is made`() {
        val files = files("Linux")
        val old = files.folder.createDirectories()
        old.resolve("accounts.json").writeText("kept")
        val target = home.resolve("elsewhere")
        assertTrue(files.moveTo(target))
        assertEquals(old, files.folder, "nothing moves until the next start")
        files.finishMove()
        assertEquals(target.toAbsolutePath(), files.folder)
        assertEquals("kept", files.folder.resolve("accounts.json").readText())
        assertFalse(old.exists())
    }

    @Test
    fun `the contract finds it, and the module says what it stands on`() {
        assertIs<SystemAppFiles>(AppFiles.found)
        assertEquals(mapOf(AppFilesApi.ID to AppFilesApi.VERSION), AppFilesModule.provides)
        assertEquals(setOf(AppInformationApi.ID), AppFilesModule.requires.keys)
        assertEquals(setOf("en", "ru", "de", "ja"), AppFilesModule.strings.tables.keys)
    }
}
