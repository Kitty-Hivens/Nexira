package dev.hivens.sky

import dev.hivens.places.api.PlaceGroups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Which place stands where: by group in the constellations, alone otherwise, and in order on the islands. */
class SkyChartTest {

    private val ark = SkyMap.constellations.indexOfFirst { it.group == PlaceGroups.PLAY }
    private val anvil = SkyMap.constellations.indexOfFirst { it.group == PlaceGroups.LAUNCHER }

    @Test
    fun `a group's places take its constellation's place stars in their order, and an empty constellation is not shown`() {
        val chart = SkyChart(listOf(SkyPlace("catalogue", "c", PlaceGroups.PLAY), SkyPlace("packs", "p", PlaceGroups.PLAY)))
        assertEquals(listOf("catalogue", "packs"), chart.placesOf(ark).map { it.id })
        assertEquals("catalogue", chart.place(ark, 0)?.id)
        assertNull(chart.place(ark, 2), "a star of the figure only")
        assertTrue(chart.shows(ark))
        assertFalse(chart.shows(anvil))
        assertTrue(chart.lone.isEmpty())
    }

    @Test
    fun `places beyond a constellation's stars and of groups the sky has no figure for stand alone`() {
        val chart = SkyChart(
            listOf(
                SkyPlace("a", "a", PlaceGroups.PLAY), SkyPlace("b", "b", PlaceGroups.PLAY), SkyPlace("c", "c", PlaceGroups.PLAY),
                SkyPlace("mods", "m", "tinkering"),
            ),
        )
        assertEquals(listOf("c", "mods"), chart.lone.map { it.id })
    }

    @Test
    fun `places take the islands in their order, as many as there are islands`() {
        val places = (1..10).map { SkyPlace("p$it", "p$it", PlaceGroups.LAUNCHER) }
        assertEquals(places.take(SkyMap.islands.size), SkyChart(places).islands)
    }
}
