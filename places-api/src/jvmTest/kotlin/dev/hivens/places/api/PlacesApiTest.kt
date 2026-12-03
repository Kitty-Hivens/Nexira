package dev.hivens.places.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class PlacesApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.placesApi")) { "the build did not pass nexira.placesApi" }
        assertEquals(PlacesApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key lives at the composition's level`() {
        assertEquals(ScopeLevel.Composition, PlacesKeys.Places.level)
        assertEquals(ScopeLevel.Composition, PlacesKeys.Opened.level)
        assertEquals(ScopeLevel.Composition, PlacesKeys.Open.level)
    }
}
