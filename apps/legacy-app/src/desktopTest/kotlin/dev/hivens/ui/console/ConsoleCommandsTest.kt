package dev.hivens.ui.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.GameConsole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The console looks a typed line up by exact match, so a duplicate or a capitalised key is not a compile error, it is
 * a command that silently shadows another or never fires at all. These assertions are the only place that catches
 * either for the host's own commands.
 */
class ConsoleCommandsTest {

    private fun capture(command: ConsoleCommand): List<String> {
        val out = mutableListOf<String>()
        command.run { text, _ -> out += text }
        return out
    }

    private fun commands(
        withOverlay: Boolean = false,
        launcherIsBusy: Boolean = false,
        restartWorld: () -> Boolean = { false },
    ) = ConsoleCommands.host(
        debugOverlayToggle = if (withOverlay) ({ }) else null,
        launcherIsBusy = { launcherIsBusy },
        restartWorld = restartWorld,
    )

    @Test
    fun `every key is unique and lowercase`() {
        val keys = commands(withOverlay = true).flatMap { it.keys }
        assertEquals(keys.size, keys.toSet().size, "two commands share a key: $keys")
        assertTrue(keys.all { it == it.lowercase() }, "the console lowercases the typed line before matching")
        assertTrue(keys.all { it == it.trim() && it.isNotEmpty() })
    }

    @Test
    fun `stopping everything restarts the process when there is a binary to restart`() {
        var restarts = 0
        val command = commands(restartWorld = { restarts += 1; true }).single { "stop the everything!" in it.keys }
        val out = capture(command)
        assertEquals(1, restarts)
        assertTrue(out.any { "reality restarts" in it }, out.toString())
        assertTrue(out.none { "not relaunchable" in it }, "the world did restart")
    }

    @Test
    fun `a dev run says so instead of pretending it restarted`() {
        val command = commands(restartWorld = { false }).single { "stop the everything!" in it.keys }
        assertTrue(capture(command).any { "not relaunchable" in it })
    }

    @Test
    fun `a launch in progress outranks the joke`() {
        var restarts = 0
        val command = commands(launcherIsBusy = true, restartWorld = { restarts += 1; true }).single { "stop the everything!" in it.keys }
        val out = capture(command)
        assertEquals(0, restarts, "the download and the unpack run in this process, not in the game's")
        assertTrue(out.any { "load bearing" in it }, out.toString())
    }

    @Test
    fun `the overlay command is absent on a build without the overlay`() {
        assertTrue(commands(withOverlay = false).none { it.name == "uidebug" })
        assertTrue(commands(withOverlay = true).any { it.name == "uidebug" })
    }

    @Test
    fun `the overlay command toggles exactly once per invocation, on the thread that typed it`() {
        var toggles = 0
        val command = ConsoleCommands.host(debugOverlayToggle = { toggles += 1 }).single { it.name == "uidebug" }
        command.run { _, _ -> }
        assertEquals(1, toggles)
        assertEquals(false, command.offThread, "the overlay toggle writes compose state")
    }

    @Test
    fun `the host's commands come and go with the handle`() {
        val added = mutableListOf<ConsoleCommand>()
        val console = object : GameConsole by FakeConsole() {
            override fun addCommand(command: ConsoleCommand): AutoCloseable {
                added += command
                return AutoCloseable { added -= command }
            }
        }
        val handle = ConsoleCommands.addTo(console, debugOverlayToggle = {}, launcherIsBusy = { false }, restartWorld = { false })
        assertEquals(setOf("stop the everything!", "uidebug"), added.map { it.name }.toSet())
        handle.close()
        assertTrue(added.isEmpty())
    }
}
