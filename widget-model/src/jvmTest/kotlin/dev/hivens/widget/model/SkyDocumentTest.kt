package dev.hivens.widget.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The second standard document, the new interface over the village, as a run picks it. */
class SkyDocumentTest {

    private val document = StandardDocument.load("sky")

    @Test
    fun `it carries no key the model does not read`() {
        val text = StandardDocument::class.java.getResource("/widget/sky-document.json")!!.readText()
        assertEquals(document, Json.decodeFromString(Document.serializer(), text))
    }

    @Test
    fun `it is picked by its name only, and anything else is the launcher's own`() {
        assertEquals(StandardDocument.load("standard"), StandardDocument.load(null))
        assertTrue(document != StandardDocument.load(null))
    }

    @Test
    fun `it draws the sky over the village, the places over both, and names the modules they come from`() {
        val launcher = document.compositions.getValue(CompositionName("launcher"))
        val root = launcher.configs.getValue(launcher.start).layouts.single().root.widgets.map { it.kind.value }
        assertEquals(listOf("backdrop.wallpaper", "sky.navigation", "sky.wordmark"), root)
        assertEquals(listOf("backdrop.front", "places.host"), launcher.residents.widgets.map { it.kind.value })
        assertTrue(document.modules.containsAll(listOf("nexira.backgrounds", "nexira.village", "nexira.places", "nexira.sky")))
    }
}
