package dev.hivens.browse.page

import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.core.api.dto.modrinth.ModrinthGameVersion
import dev.hivens.pack.ui.kit.LoaderNames
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** The chips under the search, with chosen game versions folded. */
class ChosenChipsTest {

    private val names = LoaderNames(linkedMapOf("forge" to "Forge", "neoforge" to "NeoForge", "unheard" to "Unheard", "fabric" to "Fabric"))

    private val json = Json { ignoreUnknownKeys = true }

    private val versions: List<GameVersionTag> by lazy {
        val text = checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/game_versions.json")).bufferedReader().use { it.readText() }
        json.decodeFromString<List<ModrinthGameVersion>>(text).map { GameVersionTag(it.version, it.versionType, it.major, it.date) }
    }

    private fun v(name: String) = SearchFilter(FilterField.GameVersion, name)

    @Test
    fun `a whole minor line is one chip that takes every version off`() {
        val line = listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6").map(::v)
        val chips = chosenChips(line, versions, browseWords("en"), kitWords("en"), names)
        assertEquals(listOf("1.20.x"), chips.map { it.label })
        assertEquals(line.toSet(), chips.single().filters.toSet())
    }

    @Test
    fun `a run inside a line reads as a range, and a lone version as itself`() {
        val chips = chosenChips(listOf(v("1.20.2"), v("1.20.3"), v("1.20.4"), v("1.19.2")), versions, browseWords("en"), kitWords("en"), names)
        assertEquals(listOf("1.20.2-1.20.4", "1.19.2"), chips.map { it.label })
    }

    @Test
    fun `other filters keep a chip each, after the versions`() {
        val chips = chosenChips(
            listOf(SearchFilter(FilterField.Category, "magic"), v("1.20.1"), SearchFilter(FilterField.Loader, "fabric", excluded = true)),
            versions,
            browseWords("en"),
            kitWords("en"), names,
        )
        assertEquals(listOf("1.20.1", "Fabric", "Magic"), chips.map { it.label })
        assertEquals(listOf(false, true, false), chips.map { it.excluded })
    }

    @Test
    fun `without the catalogue's list every version is its own chip`() {
        val chips = chosenChips(listOf(v("1.20"), v("1.20.1")), emptyList(), browseWords("en"), kitWords("en"), names)
        assertEquals(listOf("1.20", "1.20.1"), chips.map { it.label })
    }

    private fun chip(name: String) = ChosenChip(name, listOf(SearchFilter(FilterField.Category, name)))

    @Test
    fun `a chip put into a row comes in, and those the row opened with stand there`() {
        val row = ChipRow()
        assertEquals(listOf(true), row.showing(listOf(chip("a"))).map { it.seen.currentState })
        val shown = row.showing(listOf(chip("a"), chip("b")))
        assertEquals(listOf(true, false), shown.map { it.seen.currentState })
        assertEquals(listOf(true, true), shown.map { it.seen.targetState })
    }

    @Test
    fun `a chip taken off leaves from its own place, and comes back where it is chosen again`() {
        val row = ChipRow()
        row.showing(listOf(chip("a"), chip("b"), chip("c")))
        val shown = row.showing(listOf(chip("a"), chip("c")))
        assertEquals(listOf("a", "b", "c"), shown.map { it.chip.label })
        assertEquals(listOf(true, false, true), shown.map { it.seen.targetState })
        assertEquals(listOf(true, true, true), row.showing(listOf(chip("a"), chip("b"), chip("c"))).map { it.seen.targetState })
    }
}
