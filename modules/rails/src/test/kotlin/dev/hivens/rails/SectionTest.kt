package dev.hivens.rails

import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.ScreenId
import dev.hivens.rails.api.RailEntry
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which entry of the rail the person is in: the last of the way they went that an entry opens. */
class SectionTest {

    private val entries = listOf("home", "browse", "settings")

    private fun page(id: String, about: String? = null) =
        HistoryEntry(ScreenId(id), about?.let { mapOf("about" to JsonPrimitive(it)) }.orEmpty())

    @Test
    fun `a page of an entry is that entry's`() {
        assertEquals("browse", sectionOf(entries, listOf(page("home"), page("browse"))))
    }

    @Test
    fun `a page no entry opens belongs to the one it was reached through`() {
        assertEquals("home", sectionOf(entries, listOf(page("home"), page("project", "sodium"))))
        assertEquals("browse", sectionOf(entries, listOf(page("home"), page("browse"), page("project", "sodium"))))
        assertEquals("settings", sectionOf(entries, listOf(page("home"), page("settings"), page("theme.picker"))))
    }

    @Test
    fun `the catalogue opened from a pack is another page than the entry's`() {
        assertEquals("home", sectionOf(entries, listOf(page("home"), page("pack", "a"), page("browse", "a"))))
    }

    @Test
    fun `with no entry on the way nothing is marked`() {
        assertNull(sectionOf(entries, listOf(page("project", "sodium"))))
        assertNull(sectionOf(emptyList(), listOf(page("home"))))
    }

    @Test
    fun `an entry taken away is told no more`() {
        val told = EntryPages()
        told.tell(RailEntry("a", "home"))
        told.tell(RailEntry("b", "browse"))
        told.tell(RailEntry("a", null))
        assertEquals(mapOf("b" to "browse"), told.pages.value)
    }
}
