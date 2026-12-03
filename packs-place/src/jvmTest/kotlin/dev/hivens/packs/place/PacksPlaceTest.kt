package dev.hivens.packs.place

import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import dev.hivens.places.api.PlaceContribution
import dev.hivens.places.api.PlaceGroups
import dev.hivens.places.api.PlaceHints
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PacksPlaceTest {

    @Test
    fun `the module brings the packs place, for playing, pictured as houses, drawn by its book`() {
        val place = PacksPlaceModule.contributions.single() as PlaceContribution
        assertEquals("packs", place.id)
        assertEquals(PlaceGroups.PLAY, place.group)
        assertEquals(PlaceHints.COTTAGES, place.hint)
        assertEquals(PacksPlaceModule.BOOK, place.kind.value)
        assertTrue(PacksPlaceModule.strings.tables.values.all { table -> listOf(PacksPlaceModule.name, place.label, "widget.packs.place.book").all { it in table } })
    }

    @Test
    fun `a pack's link plays it, stops it while it runs, and says what its launch is doing`() {
        val word: (String) -> String = { it.substringAfterLast('.') }
        assertEquals("play", pickOf(null, word))
        assertEquals("stop", pickOf(PackLaunch.Running, word))
        assertEquals("downloading 42%", pickOf(PackLaunch.Downloading(0.42f), word))
        assertEquals("downloading", pickOf(PackLaunch.Downloading(null), word))
        assertEquals("failed", pickOf(PackLaunch.Failed, word))
    }

    @Test
    fun `a pack's game is its Minecraft version and loader, and its tint is its own`() {
        val pack = PackView(id = "p", name = "P", source = PackSource("mirror", "p"), gameVersion = "1.20.1", loader = "forge", folder = "p", createdAtEpochSecond = 0)
        assertEquals("1.20.1 Forge", gameOf(pack))
        assertEquals(tintOf("p"), tintOf("p"))
    }
}
