package dev.hivens.console

import dev.hivens.console.api.ConsoleSettings
import dev.hivens.console.api.HighlightRule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalPathApi::class)
class KeptConsoleSettingsTest {

    private val dir: Path = Files.createTempDirectory("console-settings")
    private val file: Path = dir.resolve(ConsoleModule.SETTINGS_FILE)

    @AfterTest
    fun cleanUp() = dir.deleteRecursively()

    private fun kept() = KeptConsoleSettings(file) { content -> file.writeText(content()) }

    @Test
    fun `with no file on disk the defaults stand, and nothing changed is nothing written`() {
        val kept = kept()
        assertEquals(ConsoleSettings(), kept.value.value)
        kept.update(kept.value.value.copy())
        assertFalse(Files.exists(file))
    }

    // Settings adds a rule and the console's gear flips a switch. On copies of their own, the second undid the first.
    @Test
    fun `an edit is live at once, is what the next one starts from, and is there for the next start`() {
        val kept = kept()
        kept.update(kept.value.value.copy(highlightRules = listOf(HighlightRule(pattern = "OutOfMemory"))))
        kept.update(kept.value.value.copy(wrapText = false))
        val both = ConsoleSettings(highlightRules = listOf(HighlightRule(pattern = "OutOfMemory")), wrapText = false)
        assertEquals(both, kept.value.value)
        assertEquals(both, kept().value.value)
    }

    @Test
    fun `the steps of a drag are one write while it waits, of the last of them, and the next change asks again`() {
        val queued = ArrayList<() -> String>()
        val kept = KeptConsoleSettings(file) { queued += it }
        (13..16).forEach { kept.update(kept.value.value.copy(fontSize = it)) }
        assertEquals(1, queued.size)
        file.writeText(queued.single()())
        assertEquals(16, kept().value.value.fontSize)

        kept.update(kept.value.value.copy(fontSize = 9))
        assertEquals(2, queued.size)
    }

    @Test
    fun `bounded values are clamped on the way in`() {
        val kept = kept()
        kept.update(ConsoleSettings(fontSize = 400, maxInMemoryLines = 10))
        assertEquals(ConsoleSettings.MAX_FONT_SIZE, kept.value.value.fontSize)
        assertEquals(ConsoleSettings.MIN_IN_MEMORY_LINES, kept.value.value.maxInMemoryLines)
    }

    @Test
    fun `a file that cannot be read stands for the defaults`() {
        file.writeText("{ not json")
        assertEquals(ConsoleSettings(), kept().value.value)
    }
}
