package dev.hivens.console

import dev.hivens.console.api.ConsoleApi
import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.LogType
import dev.hivens.i18n.api.Translator
import dev.hivens.launcher.platform.PlatformPaths
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The console looks a typed line up by exact match, so a duplicate or a capitalised key is not a compile error, it is
 * a command that silently shadows another or never fires at all. These assertions are the only place that catches
 * either for the console's own commands.
 */
class BuiltInCommandsTest {

    private val dir = Files.createTempDirectory("console-commands-")
    private val console = GameConsoleService(
        PlatformPaths(osName = "linux", home = dir, bootstrapDataDir = { null }, env = { if (it == "NEXIRA_DATA_DIR") dir.toString() else null }),
    )
    // Every word a command shows is read from the table, so the test sees the keys and the
    // words check (scripts/check-words.py) is what proves each of them is translated.
    private val commands = BuiltInCommands.of(console, Translator.KEYS.strings(ConsoleApi.ID)).also { all -> all.forEach { val _ = console.addCommand(it) } }

    @AfterTest
    fun tearDown() {
        runBlocking { console.close() }
        dir.toFile().deleteRecursively()
    }

    private fun capture(command: ConsoleCommand): List<String> {
        val out = mutableListOf<String>()
        command.run { text, _ -> out += text }
        return out
    }

    @Test
    fun `every key is unique and lowercase`() {
        val keys = commands.flatMap { it.keys }
        assertEquals(keys.size, keys.toSet().size, "two commands share a key: $keys")
        assertTrue(keys.all { it == it.lowercase() }, "the console lowercases the typed line before matching")
        assertTrue(keys.all { it == it.trim() && it.isNotEmpty() })
    }

    @Test
    fun `help lists every listed command the console answers, one added later among them, and admits it is not the whole story`() {
        val _ = console.addCommand(ConsoleCommand("later", "added by someone else") {})
        val text = capture(commands.single { it.name == "help" }).joinToString("\n")
        (commands.filter { it.listed }.map { it.name } + "later").forEach { assertTrue(it in text, "help omits $it") }
        assertTrue("console.cmd.more" in text, "the unlisted commands deserve a hint")
    }

    @Test
    fun `the unlisted commands stay out of help but still answer`() {
        val help = capture(commands.single { it.name == "help" }).joinToString("\n")
        val hidden = commands.filter { !it.listed }
        assertTrue(hidden.isNotEmpty())
        hidden.forEach { assertFalse(it.name in help, "${it.name} should not be advertised") }
        val out = capture(hidden.single { "stop the reality!" in it.keys })
        assertTrue(out.any { "console.reality.stopped" in it }, out.toString())
        assertTrue(out.any { "console.reality.resumed" in it }, out.toString())
    }

    @Test
    fun `every built-in command may leave the thread that typed it`() {
        assertTrue(commands.all { it.offThread }, "they read /proc or collect, which must not happen on the ui thread")
    }

    @Test
    fun `mem reports on the jvm running the test`() {
        val out = capture(commands.single { it.name == "mem" })
        assertTrue(out.any { it.contains("heap") }, out.toString())
        assertTrue(out.any { it.contains("gc") }, out.toString())
    }

    @Test
    fun `mem gc names the live set it just measured`() {
        val out = capture(commands.single { it.name == "mem gc" })
        assertTrue(out.any { "console.mem.holds" in it }, out.toString())
    }

    @Test
    fun `a command that throws says so in the console instead of vanishing`() {
        val out = mutableListOf<Pair<String, LogType>>()
        val exploding = ConsoleCommand(name = "boom", summary = "") { error("nothing to report") }
        runReporting(exploding) { text, type -> out += text to type }
        assertEquals(LogType.ERROR, out.single().second)
        assertTrue("boom failed" in out.single().first, out.toString())
        assertTrue("nothing to report" in out.single().first, out.toString())
    }

    @Test
    fun `the console severity of the joke is a warning and the rest is plain`() {
        val types = mutableListOf<LogType>()
        commands.single { "stop the reality!" in it.keys }.run { _, type -> types += type }
        assertEquals(LogType.WARN, types.first(), "stopping the world is worth a colour")
        assertTrue(types.drop(1).all { it == LogType.INFO })
    }
}
