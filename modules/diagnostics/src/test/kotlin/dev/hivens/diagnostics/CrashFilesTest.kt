package dev.hivens.diagnostics

import dev.hivens.actions.ActionRing
import dev.hivens.diagnostics.api.CrashReports
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The report of a crash is all that is left of a launcher that died, so what is in it is pinned. */
class CrashFilesTest {

    private val home: Path = Files.createTempDirectory("crash-files-test-")
    private val reports = CrashFiles { home }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        home.deleteRecursively()
        ActionRing.clear()
    }

    @Test
    fun `it is what the class path answers`() {
        val _ = assertIs<CrashFiles>(CrashReports.found)
    }

    @Test
    fun `a report says what was thrown, where and on what, in a file of its own`() {
        ActionRing.clear()
        ActionRing.record("Launching: Industrial")
        val file = reports.write(IllegalStateException("kaboom-marker")).file

        assertEquals(home.resolve("crash-reports"), file.parent, "the folder is made where it is not there")
        assertTrue(file.name.startsWith("crash-") && file.name.endsWith(".txt"), file.name)
        val text = file.readText()
        listOf("Nexira Crash Report", "IllegalStateException: kaboom-marker", Thread.currentThread().name, "Launching: Industrial", "Max RAM")
            .forEach { assertTrue(it in text, "$it in\n$text") }
    }

    @Test
    fun `a report with no action before it says so`() {
        ActionRing.clear()
        assertTrue("(none recorded)" in reports.write(RuntimeException("x")).file.readText())
    }

    @Test
    fun `a report lands where the data folder is at the time`() {
        var data = home.resolve("before")
        val moving = CrashFiles { data }
        data = home.resolve("after")
        assertEquals(home.resolve("after/crash-reports"), moving.write(RuntimeException("x")).file.parent)
    }

    @Test
    fun `neither a token nor the home folder an exception echoes reaches the file or the address`() {
        val token = "a3f19c7b42e08d5169bc0724fe3a81d0"
        val account = System.getProperty("user.home")
        val report = reports.write(IllegalStateException("GET https://example.invalid/api?accessToken=$token failed, see $account/x.json"))

        listOf(report.file.readText(), report.issueUrl).forEach {
            assertFalse(token in it, "a live token leaves with the report")
            assertFalse(account in it, "the account's name leaves with the report")
        }
        assertTrue("IllegalStateException" in report.file.readText(), "what is taken out does not take the diagnosis with it")
    }
}
