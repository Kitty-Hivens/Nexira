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
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.widgets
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

/** A preset an older build saved is carried over by the host, once, so what reads the presets never meets what it was. */
class PresetsCarriedOverTest {

    private val root: Path = Files.createTempDirectory("presets-carried-over")
    private val dir: Path = root.resolve("presets").also { Files.createDirectories(it) }
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; coerceInputValues = true }
    private val launcher = CompositionName("launcher")
    private val standard = StandardDocument.load()

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = root.deleteRecursively()

    private fun interfaceWith(vararg widgets: WidgetInstance) = Document(
        start = launcher,
        compositions = mapOf(launcher to Composition(start = ConfigId("home"), configs = mapOf(ConfigId("home") to Config(layouts = listOf(ConfigLayout(LayoutId("main"), SlotContent(widgets.toList()))))))),
    )

    private fun write(name: String, document: Document, customization: CustomizationSettings? = null): Path = dir.resolve("$name.json").also {
        val envelope = JsonObject(
            listOfNotNull(
                "name" to JsonPrimitive(name),
                "created_at" to JsonPrimitive(1L),
                "document" to json.parseToJsonElement(DocumentCodec.write(document)),
                customization?.let { "customization" to json.encodeToJsonElement(CustomizationSettings.serializer(), it) },
            ).toMap(),
        )
        Files.writeString(it, json.encodeToString(JsonElement.serializer(), envelope))
    }

    @Test
    fun `the selection goes into the rails that say nothing of it, the rail's own stays, and the file carries it once`() {
        val own = WidgetInstance(LEFT_RAIL, "rail-own", props = JsonObject(mapOf("navSelectionStyle" to JsonPrimitive("Circle"))))
        val bare = WidgetInstance(LEFT_RAIL, "rail-bare")
        val file = write("Old", interfaceWith(own, bare), CustomizationSettings(navSelectionStyleWire = "Dot", navSelectionAccent = "#FF0000"))

        carryPresetsOver(dir, json, standard)

        val presets = PresetRepository(dir, json) { at, content -> Files.writeString(at, content) }
        val loaded = assertNotNull(presets.list().singleOrNull()?.let { presets.load(it) })
        val byId = loaded.document.compositions.getValue(launcher).configs.values.single().layouts.single().root.widgets.associateBy { it.instanceId }
        assertEquals(JsonPrimitive("Dot"), byId.getValue("rail-bare").props["navSelectionStyle"])
        assertEquals(JsonPrimitive("#FF0000"), byId.getValue("rail-bare").props["navSelectionAccent"])
        assertEquals(JsonPrimitive("Circle"), byId.getValue("rail-own").props["navSelectionStyle"], "what the rail says of its own stays")
        assertFalse("customization" in (json.parseToJsonElement(Files.readString(file)) as JsonObject), "nothing is beside the document any more")

        val once = Files.readString(file)
        carryPresetsOver(dir, json, standard)
        assertEquals(once, Files.readString(file), "a preset carried over carries nothing again")
    }

    @Test
    fun `a preset saved with the packs on a page gets them on its home, and one saved after is not touched`() {
        val main = SlotId("main")
        val clock = WidgetInstance(WidgetKind("home.new.clock"), "clock")
        val home = WidgetInstance(WidgetKind("screen.home"), "screen.home", children = mapOf(main to SlotContent(listOf(clock))))
        val page = WidgetInstance(WidgetKind("screen.library"), "screen.library")
        val file = write("Paged", interfaceWith(home, page))
        val after = write("After", interfaceWith(home))
        val untouched = Files.readString(after)

        carryPresetsOver(dir, json, standard)

        val presets = PresetRepository(dir, json) { at, content -> Files.writeString(at, content) }
        val widgets = assertNotNull(presets.list().single { it.name == "Paged" }.let { presets.load(it) }).document.compositions.getValue(launcher).widgets().toList()
        assertEquals(listOf("home.new.clock", "library.packs"), widgets.single { it.kind.value == "screen.home" }.children.getValue(main).widgets.map { it.kind.value })
        assertFalse(widgets.any { it.kind.value == "screen.library" })
        assertEquals(untouched, Files.readString(after), "a home its owner left without the packs stays so")

        val once = Files.readString(file)
        carryPresetsOver(dir, json, standard)
        assertEquals(once, Files.readString(file))
    }

    @Test
    fun `a preset whose document this build does not read is left as it is`() {
        val file = dir.resolve("Future.json")
        val text = """{"name":"Future","created_at":1,"document":{"schema":99},"customization":{"navSelectionStyle":"Dot"}}"""
        Files.writeString(file, text)
        carryPresetsOver(dir, json, standard)
        assertEquals(text, Files.readString(file))
    }
}
