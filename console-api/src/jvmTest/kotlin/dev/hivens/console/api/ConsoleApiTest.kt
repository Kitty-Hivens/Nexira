package dev.hivens.console.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class ConsoleApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.consoleApi")) { "the build did not pass nexira.consoleApi" }
        assertEquals(ConsoleApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(ConsoleKeys.CONSOLE_ID, ConsoleKeys.Console.id)
        assertEquals(ConsoleKeys.VISIBLE_ID, ConsoleKeys.Visible.id)
        assertEquals(ConsoleKeys.SET_VISIBLE_ID, ConsoleKeys.SetVisible.id)
        assertEquals(ConsoleKeys.SETTINGS_ID, ConsoleKeys.Settings.id)
        assertEquals(ConsoleKeys.UPDATE_SETTINGS_ID, ConsoleKeys.UpdateSettings.id)
        listOf(ConsoleKeys.Console.level, ConsoleKeys.Visible.level, ConsoleKeys.SetVisible.level, ConsoleKeys.Settings.level, ConsoleKeys.UpdateSettings.level)
            .forEach { assertEquals(ScopeLevel.App, it) }
    }

    @Test
    fun `settings out of bounds are clamped into them`() {
        val wild = ConsoleSettings(fontSize = 99, maxInMemoryLines = 1).coerced()
        assertEquals(ConsoleSettings.MAX_FONT_SIZE, wild.fontSize)
        assertEquals(ConsoleSettings.MIN_IN_MEMORY_LINES, wild.maxInMemoryLines)
    }

    @Test
    fun `a command answers to its name and aliases, trimmed and in lower case`() {
        val command = ConsoleCommand("Mem Full", "", aliases = listOf(" MF ")) {}
        assertEquals(listOf("mem full", "mf"), command.keys)
    }
}
