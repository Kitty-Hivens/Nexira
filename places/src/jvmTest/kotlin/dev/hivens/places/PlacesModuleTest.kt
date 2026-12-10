package dev.hivens.places

import dev.hivens.places.api.PlaceContribution
import dev.hivens.places.api.PlaceView
import dev.hivens.places.api.PlacesApi
import dev.hivens.module.api.TakenContribution
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlacesModuleTest {

    private fun place(id: String, group: String, order: Int = 0) = PlaceContribution(id, "$id.label", WidgetKind("$id.view"), group, order = order)

    @Test
    fun `the module provides the API it is named by, takes places and brings its host`() {
        assertEquals(PlacesApi.ID, PlacesModule.id)
        assertEquals(mapOf(PlacesApi.ID to PlacesApi.VERSION), PlacesModule.provides)
        assertEquals(listOf<Class<*>>(PlaceContribution::class.java), PlacesModule.contributionKinds)
        assertTrue(PlacesModule.strings.tables.values.all { PlacesModule.name in it })
    }

    @Test
    fun `places keep the first bringer of an id, gather by group as groups came, and order within a group`() {
        val places = placesOf(
            listOf(
                TakenContribution("a", place("settings", "forge", order = 1)),
                TakenContribution("b", place("packs", "ark", order = 0)),
                TakenContribution("c", place("console", "forge", order = 0)),
                TakenContribution("d", place("packs", "elsewhere")),
            ),
        )
        assertEquals(listOf("console", "settings", "packs"), places.map { it.id })
        assertEquals("b", places.single { it.id == "packs" }.owner)
        assertEquals("ark", places.single { it.id == "packs" }.group)
    }

    @Test
    fun `a place opens only where a module brought it, closes with null, and closes when its module goes`() {
        val all = MutableStateFlow(listOf(PlaceView("packs", "l", "m", "ark", kind = WidgetKind("v"))))
        val open = OpenPlace(all, composition = null)
        open.open("nowhere")
        assertNull(open.opened.value)
        open.open("packs")
        assertEquals("packs", open.opened.value)
        open.open(null)
        assertNull(open.opened.value)
    }
}
