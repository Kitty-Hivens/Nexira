package dev.hivens.ui.customization

import dev.hivens.editor.presets.PresetRepository
import dev.hivens.ui.widgets.shell.LEFT_RAIL
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.DocumentCodec
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

/**
 * A preset saved with the rail's selection beside its document has it carried into the rail's props by the host, once,
 * so what reads the presets never meets the customization file.
 */
class PresetRailLookTest {

    private val root: Path = Files.createTempDirectory("preset-rail-look")
    private val dir: Path = root.resolve("presets").also { Files.createDirectories(it) }
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; coerceInputValues = true }
    private val launcher = CompositionName("launcher")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = root.deleteRecursively()

    private fun interfaceWith(vararg widgets: WidgetInstance) = Document(
        start = launcher,
        compositions = mapOf(launcher to Composition(start = ConfigId("home"), configs = mapOf(ConfigId("home") to Config(layouts = listOf(ConfigLayout(LayoutId("main"), SlotContent(widgets.toList()))))))),
    )

    private fun write(name: String, document: Document, customization: CustomizationSettings): Path = dir.resolve("$name.json").also {
        val envelope = JsonObject(
            mapOf(
                "name" to JsonPrimitive(name),
                "created_at" to JsonPrimitive(1L),
                "document" to json.parseToJsonElement(DocumentCodec.write(document)),
                "customization" to json.encodeToJsonElement(CustomizationSettings.serializer(), customization),
            ),
        )
        Files.writeString(it, json.encodeToString(JsonElement.serializer(), envelope))
    }

    @Test
    fun `the selection goes into the rails that say nothing of it, the rail's own stays, and the file carries it once`() {
        val own = WidgetInstance(LEFT_RAIL, "rail-own", props = JsonObject(mapOf("navSelectionStyle" to JsonPrimitive("Circle"))))
        val bare = WidgetInstance(LEFT_RAIL, "rail-bare")
        val file = write("Old", interfaceWith(own, bare), CustomizationSettings(navSelectionStyleWire = "Dot", navSelectionAccent = "#FF0000"))

        carryRailLookIntoPresets(dir, json)

        val presets = PresetRepository(dir, json) { at, content -> Files.writeString(at, content) }
        val loaded = assertNotNull(presets.list().singleOrNull()?.let { presets.load(it) })
        val byId = loaded.document.compositions.getValue(launcher).configs.values.single().layouts.single().root.widgets.associateBy { it.instanceId }
        assertEquals(JsonPrimitive("Dot"), byId.getValue("rail-bare").props["navSelectionStyle"])
        assertEquals(JsonPrimitive("#FF0000"), byId.getValue("rail-bare").props["navSelectionAccent"])
        assertEquals(JsonPrimitive("Circle"), byId.getValue("rail-own").props["navSelectionStyle"], "what the rail says of its own stays")
        assertFalse("customization" in (json.parseToJsonElement(Files.readString(file)) as JsonObject), "nothing is beside the document any more")

        val once = Files.readString(file)
        carryRailLookIntoPresets(dir, json)
        assertEquals(once, Files.readString(file), "a preset carried over carries nothing again")
    }

    @Test
    fun `a preset whose document this build does not read is left as it is`() {
        val file = dir.resolve("Future.json")
        val text = """{"name":"Future","created_at":1,"document":{"schema":99},"customization":{"navSelectionStyle":"Dot"}}"""
        Files.writeString(file, text)
        carryRailLookIntoPresets(dir, json)
        assertEquals(text, Files.readString(file))
    }
}
