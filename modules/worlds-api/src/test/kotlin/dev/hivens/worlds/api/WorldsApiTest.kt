package dev.hivens.worlds.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class WorldsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.worldsApi")) { "the build did not pass nexira.worldsApi" }
        assertEquals(WorldsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(WorldsKeys.PACKS_ID, WorldsKeys.Packs.id)
        assertEquals(WorldsKeys.READ_ID, WorldsKeys.Read.id)
        assertEquals(setOf(ScopeLevel.App), setOf(WorldsKeys.Packs.level, WorldsKeys.Read.level))
    }

    @Test
    fun `the widget of a pack carries the pack's id`() {
        val widget = packWorldsWidget("here", "p1")
        assertEquals(WorldsWidgets.Pack, widget.kind)
        assertEquals(JsonPrimitive("p1"), widget.props["packId"])
    }
}
