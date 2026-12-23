package dev.hivens.pack.page.card

import dev.hivens.pack.page.api.PackPageStyleContribution
import dev.hivens.widget.api.widgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PackPageCardModuleTest {

    @Test
    fun `it brings one style, drawn by its own widget`() {
        val style = PackPageCardModule.contributions.filterIsInstance<PackPageStyleContribution>().single()
        assertEquals("card", style.id, "a saved choice names it")
        assertEquals(setOf(style.kind), PackPageCardModule.widgets.all().keys)
    }

    @Test
    fun `its strings are there in every language it ships`() {
        val used = setOf("pack.page.card.name", "pack.page.card.style", "packPageCardFolder", "packPageCardFullscreen", "packPageCardSettings", "packPageCardRollback", "packPageCardUpdate")
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val table = assertNotNull(PackPageCardModule.strings.tables[tag], tag)
            assertTrue(used.all { table[it].orEmpty().isNotBlank() }, "$tag misses ${used - table.keys}")
        }
    }

    @Test
    fun `a pack with no loader is named by the game alone`() {
        assertEquals("Fabric 1.20.1", onMinecraft("fabric", "1.20.1"))
        assertEquals("1.20.1", onMinecraft("vanilla", "1.20.1"))
        assertEquals("1.20.1", onMinecraft("", "1.20.1"))
    }
}
