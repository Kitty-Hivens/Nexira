package dev.hivens.rails

import dev.hivens.widget.api.widgetPropsJson
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The names saved documents hold for what an entry does. A rename here would lose the entry. */
class NavTargetSerialNameTest {

    private val expected = setOf("Home", "Browse", "Profile", "Wardrobe", "Settings", "About", "Console", "Logout")

    @Test
    fun `the names are the ones documents hold`() {
        assertEquals(expected, NavTarget.entries.map { it.name }.toSet())
    }

    @Test
    fun `each NavTarget serializes to its own constant name`() {
        NavTarget.entries.forEach { t ->
            val json = widgetPropsJson.encodeToJsonElement(NavTarget.serializer(), t)
            assertEquals(t.name, json.jsonPrimitive.content)
        }
    }

    @Test
    fun `props of a document decode into the matching NavTarget`() {
        NavTarget.entries.forEach { t ->
            val props = JsonObject(mapOf("target" to JsonPrimitive(t.name)))
            val decoded = widgetPropsJson.decodeFromJsonElement(NavEntryProps.serializer(), props)
            assertEquals(t, decoded.target)
        }
    }

    @Test
    fun `an entry of a target there is none of leads nowhere, and one that names none is Home`() {
        fun entry(vararg props: Pair<String, JsonPrimitive>) = WidgetInstance(WidgetKind("nav.entry"), "entry", props = JsonObject(props.toMap()))
        assertTrue(entry("target" to JsonPrimitive("Library")).leadsNowhere())
        NavTarget.entries.forEach { assertFalse(entry("target" to JsonPrimitive(it.name)).leadsNowhere()) }
        assertFalse(entry().leadsNowhere())
    }
}
