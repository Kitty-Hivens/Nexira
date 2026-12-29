package dev.hivens.catalogue.kit

import dev.hivens.widget.api.WidgetContribution
import dev.hivens.widget.api.widgets
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.groupGameVersions
import dev.hivens.i18n.api.Strings
import dev.hivens.widget.model.WidgetKind
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the kit brings: the rail's blocks as its widgets, their names and its words in every language, and how a category is named. */
class CatalogueKitModuleTest {

    private val blocks = listOf("mod.compatibility", "mod.links", "mod.tags", "mod.creators", "mod.details")

    private fun words(language: String): Strings = object : Strings {
        private val table = CatalogueKitModule.strings.tables.getValue(language)
        override val namespace = CatalogueKitModule.ID
        override val language = language
        override val locale: Locale = Locale.forLanguageTag(language)
        override fun text(key: String, vararg args: Any?): String = table[key] ?: key
        override fun has(key: String): Boolean = key in table
    }

    @Test
    fun `the kit brings the rail's blocks and no screen`() {
        assertEquals(blocks.map(::WidgetKind).toSet(), CatalogueKitModule.widgets.all().keys)
        blocks.forEach { assertTrue(assertNotNull(CatalogueKitModule.widgets[WidgetKind(it)]).removable, it) }
        // Its widgets are a contribution of their own, and they are the whole of what the kit contributes:
        // no screen, no key, no place.
        assertEquals(1, CatalogueKitModule.contributions.size)
        assertEquals(1, CatalogueKitModule.contributions.filterIsInstance<WidgetContribution>().size)
    }

    @Test
    fun `the kit and its blocks are named in every language it ships`() {
        val keys = listOf(CatalogueKitModule.name) + blocks.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val table = assertNotNull(CatalogueKitModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(table[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }

    @Test
    fun `every language names the same categories`() {
        val english = CatalogueKitModule.strings.tables.getValue("en").keys.filter { it.startsWith("category.") }.toSet()
        assertTrue(english.isNotEmpty())
        listOf("ru", "de", "ja").forEach { tag ->
            assertEquals(english, CatalogueKitModule.strings.tables.getValue(tag).keys.filter { it.startsWith("category.") }.toSet(), tag)
        }
    }

    @Test
    fun `a category the kit has a word for reads as that word, and one it has not as the id cased`() {
        val en = words("en")
        val named = CatalogueKitModule.strings.tables.getValue("en").keys.first { it.startsWith("category.") }
        assertEquals(en.text(named), en.categoryLabel(named.removePrefix("category.")))
        assertEquals("Not A Category", en.categoryLabel("not-a_category"))
    }

    @Test
    fun `a whole era of old versions is named in every language, and any other range as itself`() {
        val betas = listOf(GameVersionTag("b1.8.1", "old_beta"), GameVersionTag("b1.7", "old_beta"), GameVersionTag("b1.0", "old_beta"))
        val era = groupGameVersions(listOf("b1.0", "b1.7", "b1.8.1"), betas).single()
        val part = groupGameVersions(listOf("b1.0", "b1.7"), betas).single()
        listOf("en" to "all beta versions", "ru" to "все беты", "de" to "alle Beta-Versionen", "ja" to "ベータ版すべて").forEach { (tag, name) ->
            assertEquals(name, words(tag).gameVersionLabel(era), tag)
            assertEquals("b1.0-b1.7", words(tag).gameVersionLabel(part), tag)
        }
    }

    @Test
    fun `a changelog says a repeated text once, the older copy keeping it`() {
        fun build(id: String, date: String, notes: String) =
            ProjectBuild(id = id, name = id, versionNumber = id, versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = date, changelog = notes)
        val entries = changelogEntries(
            listOf(build("a", "2026-01-01T00:00:00Z", "fixes"), build("b", "2026-02-01T00:00:00Z", "fixes"), build("c", "2026-03-01T00:00:00Z", "new")),
        )
        assertEquals(listOf("c", "b", "a"), entries.map { it.build.id })
        assertEquals(listOf(false, true, false), entries.map { it.repeated })
    }
}
