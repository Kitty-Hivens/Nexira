package dev.hivens.ui.widgets.state

import dev.hivens.core.data.NewerBuildData
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.bootstrap.RecoveryIo
import dev.hivens.ui.layout.DocumentStore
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
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The state of a widget lives as long as the document drawn holds it, or something can still bring it back. */
class WidgetStateGcTest {

    private lateinit var dir: Path
    private lateinit var scope: CoroutineScope
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val note = JsonObject(mapOf("body" to JsonPrimitive("groceries")))
    private val launcher = CompositionName("launcher")

    @BeforeTest
    fun setUp() {
        RecoveryIo.resetForTests()
        NewerBuildData.reset()
        dir = Files.createTempDirectory("widget-state-gc-test")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @AfterTest
    fun tearDown() {
        stopThenDelete(scope, dir)
        RecoveryIo.resetForTests()
        NewerBuildData.reset()
    }

    private fun holding(vararg ids: String): Document {
        val root = SlotContent(ids.map { WidgetInstance(WidgetKind("note"), it) })
        val home = Config(layouts = listOf(ConfigLayout(LayoutId("main"), root)))
        return Document(start = launcher, compositions = mapOf(launcher to Composition(start = ConfigId("home"), configs = mapOf(ConfigId("home") to home))))
    }

    /** A store holding notes for [ids], swept against [documents] after the debounce, with what [holds] holds beside it. */
    private fun sweep(
        documents: DocumentStore,
        vararg ids: String,
        also: Set<String> = emptySet(),
        holds: List<suspend () -> Set<String>> = emptyList(),
    ): WidgetStateStore = runBlocking {
        val store = WidgetStateStore(dir.resolve("widget-state.json"), json, scope)
        ids.forEach { store.store(it, note) }
        val held = HeldWidgetStates(store).also { states -> holds.forEach { val _ = states.hold(it) } }
        WidgetStateGc(documents.document, { documents.writable }, store, scope) { held.held()?.plus(also) }
        delay(1_600)
        store
    }

    @Test
    fun `what a module holds beside the document keeps its state, and a hold let go of keeps nothing`() {
        val documents = DocumentStore(dir.resolve("interface.json"), { holding("note-1") })
        val store = WidgetStateStore(dir.resolve("widget-state.json"), json, scope)
        listOf("note-1", "undone", "released").forEach { store.store(it, note) }
        val held = HeldWidgetStates(store)
        val _ = held.hold { setOf("undone") }
        held.hold { setOf("released") }.close()
        WidgetStateGc(documents.document, { documents.writable }, store, scope) { held.held() }
        runBlocking { delay(1_600) }
        assertEquals(note, store.load("undone"))
        assertNull(store.load("released"))
    }

    @Test
    fun `a module that cannot say what it holds lets nothing go`() {
        val documents = DocumentStore(dir.resolve("interface.json"), { holding("note-1") })
        val store = sweep(documents, "note-1", "maybe", holds = listOf({ setOf("other") }, { error("the module's code failed") }))
        assertEquals(note, store.load("maybe"), "it may be what the failing module holds")
    }

    @Test
    fun `a copy under a new name carries the state, and never over a state of its own`() {
        val store = WidgetStateStore(dir.resolve("widget-state.json"), json, scope)
        val states = HeldWidgetStates(store)
        store.store("from", note)
        store.store("mine", JsonObject(emptyMap()))
        states.copy("from", "to")
        states.copy("from", "mine")
        assertEquals(note, store.load("to"))
        assertEquals(JsonObject(emptyMap()), store.load("mine"))
    }

    @Test
    fun `a widget the document holds keeps its state, whatever any layout graph says`() {
        val documents = DocumentStore(dir.resolve("interface.json"), { holding("note-1", "notes#a1b2c3d4") })
        val store = sweep(documents, "note-1", "notes#a1b2c3d4", "gone")
        assertEquals(note, store.load("note-1"))
        assertEquals(note, store.load("notes#a1b2c3d4"), "a widget dropped from the palette is in no graph")
        assertNull(store.load("gone"))
    }

    @Test
    fun `what something can still bring back keeps its state`() {
        val documents = DocumentStore(dir.resolve("interface.json"), { holding("note-1") })
        val store = sweep(documents, "note-1", "undone", also = setOf("undone"))
        assertEquals(note, store.load("undone"))
    }

    @Test
    fun `a document this build will not write keeps the state of every widget`() {
        Files.writeString(dir.resolve("interface.json"), """{"schema": 99, "start": "launcher"}""")
        val documents = DocumentStore(dir.resolve("interface.json"), { holding() })
        val store = sweep(documents, "note-1")
        assertEquals(note, store.load("note-1"), "the note is empty after going back to the build that reads it")
    }

    @Test
    fun `a whole document of one's own is swept like any other`() {
        Files.writeString(dir.resolve("interface.json"), DocumentCodec.write(holding("mine")))
        val documents = DocumentStore(dir.resolve("interface.json"), { holding() })
        val store = sweep(documents, "mine", "theirs")
        assertEquals(note, store.load("mine"))
        assertNull(store.load("theirs"))
    }
}
