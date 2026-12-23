package dev.hivens.pack.page

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.page.api.PackPageStyleContribution
import dev.hivens.pack.page.api.PackPageWidgets
import dev.hivens.pack.page.api.packPageStyle
import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the module brings: the pack page's API, under the API's own id, and its words. */
class PackPageModuleTest {

    @Test
    fun `the module answers the pack page's API under the API's own id`() {
        assertEquals(PackPageApi.ID, PackPageModule.id)
        assertEquals(mapOf(PackPageApi.ID to PackPageApi.VERSION), PackPageModule.provides)
    }

    private fun style(module: String, id: String) = TakenContribution<ModuleContribution>(module, packPageStyle(id, "$module.style", WidgetKind("$module.page")))

    @Test
    fun `the page has a style of its own, which is the one until another is chosen`() {
        val own = PackPageModule.contributions.filterIsInstance<PackPageStyleContribution>().single()
        assertEquals(PackPageSettingsDomain.defaults().style, own.id)
        assertEquals(setOf("screen.pack", own.kind.value, PackPageWidgets.Section.value, PackPageWidgets.Note.value), PackPageModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the page is drawn in the chosen style, and in the first where the one chosen is gone`() {
        val both = listOf(style("page", "stage"), style("other", "card"))
        assertEquals("card", stylesOf(both, "card").drawn?.id)
        val without = stylesOf(both.take(1), "card")
        assertEquals("stage", without.drawn?.id)
        assertEquals("card", without.chosen, "the choice is kept for when the module is back")
        assertNull(stylesOf(emptyList(), "card").drawn)
    }

    @Test
    fun `of two styles with one id the first brought in is offered`() {
        assertEquals(listOf("page"), stylesOf(listOf(style("page", "stage"), style("jar", "stage")), "stage").offered.map { it.module })
    }

    @Test
    fun `the module is named in every language it ships`() {
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(PackPageModule.strings.tables[tag], tag)
            assertTrue(words[PackPageModule.name].orEmpty().isNotBlank(), tag)
        }
    }
}
