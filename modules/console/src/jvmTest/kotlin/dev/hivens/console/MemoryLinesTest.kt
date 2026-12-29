package dev.hivens.console

import dev.hivens.console.api.ConsoleApi
import dev.hivens.memory.MemoryReport
import dev.hivens.i18n.api.Translator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * That the report is written from the table and nowhere else.
 *
 * The stand-in answers every key with the key itself, which is what makes the
 * assertions below possible: a line built from words shows the keys, and a line
 * with any English left in it shows that instead. The words check
 * (scripts/check-localization.py) is what proves each of those keys is translated.
 */
class MemoryLinesTest {

    private val words = Translator.KEYS.strings(ConsoleApi.ID)

    private val snapshot = MemoryReport.collect()

    @Test
    fun `every row of the summary is named from the table`() {
        val lines = MemoryLines.summary(snapshot, words)
        assertEquals("console.mem.title", lines.first())
        for (id in listOf("host", "process", "heap", "gc", "more")) {
            assertTrue(lines.any { "console.mem.label.$id" in it }, "no row for $id: $lines")
        }
    }

    @Test
    fun `the English the core used to print is gone from both reports`() {
        // Named one by one rather than caught by a rule, because the words a
        // running JVM supplies are in these lines too: its collector names, its
        // pool names and its native categories. Those are the runtime's own and
        // stay as they arrive. What must not survive is the prose that was
        // written beside them.
        val text = (MemoryLines.summary(snapshot, words) + MemoryLines.full(snapshot, words)).joinToString("\n")
        // Phrases rather than words, since a key carries the English word it was
        // named after: "ceiling" is inside console.mem.ceiling and says nothing
        // about whether the line was built from the table.
        val gone = listOf(
            "memory on this host",
            "resident breakdown",
            "what ergonomics chose",
            "direct buffers",
            "class archive and libraries",
            "for the breakdown",
            "ms stopped",
            "MB RAM",
            "the anonymous bucket is split",
        )
        assertEquals(emptyList(), gone.filter { it in text }, "still written in English: $text")
    }

    @Test
    fun `an absent tracker is explained rather than left as a hole`() {
        val lines = MemoryLines.full(snapshot.copy(nativeCategories = emptyList()), words)
        assertTrue(lines.any { it == "console.mem.native.off" }, lines.toString())
    }

    @Test
    fun `a mapping bucket with no word of its own is shown as its id`() {
        // A bucket added to the core without a word here has to read as something.
        // The stand-in answers every key with itself, so every bucket takes this
        // path and the ids are what appear.
        val mapped = snapshot.copy(
            mappings = listOf(MemoryReport.Region(name = "invented-bucket", usedMb = 7)),
            nativeCategories = emptyList(),
        )
        val lines = MemoryLines.full(mapped, words)
        assertTrue(lines.any { "invented-bucket" in it }, lines.toString())
    }

    @Test
    fun `the hint is left out when the long report follows it`() {
        val short = MemoryLines.summary(snapshot, words)
        val long = MemoryLines.full(snapshot, words)
        assertTrue(short.any { "console.mem.label.more" in it })
        assertTrue(long.none { "console.mem.label.more" in it }, "the hint points at the report it is inside")
    }
}
