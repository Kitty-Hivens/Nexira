package hivens.ui.feature.catalogue.browse

import hivens.catalogue.api.FilterField
import hivens.catalogue.api.GameVersionTag
import hivens.catalogue.api.SearchFilter
import hivens.core.api.dto.modrinth.ModrinthGameVersion
import hivens.ui.i18n.NexiraStrings
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** The chips under the search, with chosen game versions folded. */
class ChosenChipsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val versions: List<GameVersionTag> by lazy {
        val text = checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/game_versions.json")).bufferedReader().use { it.readText() }
        json.decodeFromString<List<ModrinthGameVersion>>(text).map { GameVersionTag(it.version, it.versionType, it.major, it.date) }
    }

    private fun v(name: String) = SearchFilter(FilterField.GameVersion, name)

    @Test
    fun `a whole minor line is one chip that takes every version off`() {
        val line = listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6").map(::v)
        val chips = chosenChips(line, versions, NexiraStrings.shipped("en"), NexiraStrings.shipped("en"))
        assertEquals(listOf("1.20.x"), chips.map { it.label })
        assertEquals(line.toSet(), chips.single().filters.toSet())
    }

    @Test
    fun `a run inside a line reads as a range, and a lone version as itself`() {
        val chips = chosenChips(listOf(v("1.20.2"), v("1.20.3"), v("1.20.4"), v("1.19.2")), versions, NexiraStrings.shipped("en"), NexiraStrings.shipped("en"))
        assertEquals(listOf("1.20.2-1.20.4", "1.19.2"), chips.map { it.label })
    }

    @Test
    fun `other filters keep a chip each, after the versions`() {
        val chips = chosenChips(
            listOf(SearchFilter(FilterField.Category, "magic"), v("1.20.1"), SearchFilter(FilterField.Loader, "fabric", excluded = true)),
            versions,
            NexiraStrings.shipped("en"),
            NexiraStrings.shipped("en"),
        )
        assertEquals(listOf("1.20.1", "Fabric", "Magic"), chips.map { it.label })
        assertEquals(listOf(false, true, false), chips.map { it.excluded })
    }

    @Test
    fun `without the catalogue's list every version is its own chip`() {
        val chips = chosenChips(listOf(v("1.20"), v("1.20.1")), emptyList(), NexiraStrings.shipped("en"), NexiraStrings.shipped("en"))
        assertEquals(listOf("1.20", "1.20.1"), chips.map { it.label })
    }
}
