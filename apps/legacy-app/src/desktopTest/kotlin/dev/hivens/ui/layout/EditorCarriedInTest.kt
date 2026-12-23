package dev.hivens.ui.layout

import dev.hivens.editor.EditorModule
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.broughtIn
import dev.hivens.update.api.UpdateApi
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.DocumentCodec
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.flatMapWidgets
import dev.hivens.widget.model.widgets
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
import kotlin.test.assertTrue

/** A person's own document saved before the editor was a module of its own gets the editor once, and keeps it out after if they take it out. */
class EditorCarriedInTest {

    private val dir: Path = Files.createTempDirectory("editor-carried-in")
    private val standard = StandardDocument.load()
    private val editor = WidgetKind("editor.arrange")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    /** The standard document as a build before the editor's module saved it: neither the module nor the resident. */
    private fun older(): Document = standard.copy(
        modules = standard.modules - EditorModule.ID,
        compositions = standard.compositions.mapValues { (_, c) -> c.copy(residents = c.residents.copy(widgets = c.residents.widgets.filterNot { it.kind == editor })) },
    )

    private fun store(own: Document?): DocumentStore {
        val file = dir.resolve("interface.json")
        if (own != null) Files.writeString(file, DocumentCodec.write(own))
        return DocumentStore(file, { standard })
    }

    private fun Document.hasEditor() = EditorModule.ID in modules && compositions.getValue(start).widgets().any { it.kind == editor }

    @Test
    fun `an own document without the editor gets its module and its resident, as the standard one keeps them`() {
        val store = store(older())
        assertFalse(store.document.value.hasEditor())
        carryEditorIn(store, dir.resolve(INTERFACE_STEPS_FILE))
        assertTrue(store.document.value.hasEditor())
        val resident = store.document.value.compositions.getValue(standard.start).residents.widgets.single { it.kind == editor }
        assertEquals(standard.compositions.getValue(standard.start).residents.widgets.single { it.kind == editor }, resident)
    }

    @Test
    fun `it is done once, so an editor taken out afterwards stays out`() {
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(older())
        carryEditorIn(store, steps)
        val _ = store.update { older() }
        carryEditorIn(store, steps)
        assertFalse(store.document.value.hasEditor(), "the person's own choice after the step is kept")
    }

    @Test
    fun `a document that has the editor is left as it is, and the standard one is never written`() {
        val own = store(standard)
        carryEditorIn(own, dir.resolve(INTERFACE_STEPS_FILE))
        assertEquals(standard, own.document.value)

        Files.delete(dir.resolve("interface.json"))
        Files.delete(dir.resolve(INTERFACE_STEPS_FILE))
        val none = DocumentStore(dir.resolve("interface.json"), { standard })
        carryEditorIn(none, dir.resolve(INTERFACE_STEPS_FILE))
        assertFalse(none.own.value)
        assertFalse(Files.exists(dir.resolve("interface.json")))
        assertTrue(Files.exists(dir.resolve(INTERFACE_STEPS_FILE)), "and the step is recorded, since the standard document has the editor")
    }

    @Test
    fun `an own document without the update gets its module once, beside the editor's step`() {
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(older().copy(modules = older().modules - UpdateApi.ID))
        carryEditorIn(store, steps)
        carryModulesIn(store, steps)
        assertTrue(UpdateApi.ID in store.document.value.modules)
        assertTrue(store.document.value.hasEditor(), "one step does not undo the other")

        val _ = store.update { it.copy(modules = it.modules - UpdateApi.ID) }
        carryModulesIn(store, steps)
        assertFalse(UpdateApi.ID in store.document.value.modules, "the person's own choice after the step is kept")
    }

    @Test
    fun `every module the standard document names reaches an own document saved before the modules were cut out of the launcher`() {
        val stepped = ModuleSteps.map { it.second }.toSet()
        val reached = broughtIn(NamedBeforeTheCuts + stepped, CompiledModules)
        val missing = standard.modules.filterNot { it in reached }
        assertTrue(missing.isEmpty(), "$missing have no step and nothing an older document names requires them, so such a document loses what they do")

        val store = store(standard.copy(modules = NamedBeforeTheCuts.toList()))
        carryModulesIn(store, dir.resolve(INTERFACE_STEPS_FILE))
        assertTrue(store.document.value.modules.containsAll(stepped))
    }

    @Test
    fun `every resident a module brought later reaches an own document once, and stays out once taken out`() {
        ResidentSteps.forEach { (_, kind) ->
            assertTrue(standard.compositions.getValue(standard.start).residents.widgets.any { it.kind == kind }, "the standard document stands $kind")
        }
        val kinds = ResidentSteps.map { it.second }.toSet()
        fun Document.withoutThem() = copy(compositions = compositions.mapValues { (_, c) -> c.copy(residents = c.residents.copy(widgets = c.residents.widgets.filterNot { it.kind in kinds })) })
        fun Document.stands(kind: WidgetKind) = compositions.getValue(start).residents.widgets.any { it.kind == kind }
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(standard.withoutThem())
        carryResidentsIn(store, steps)
        kinds.forEach { assertTrue(store.document.value.stands(it), "$it is carried in") }

        val _ = store.update { it.withoutThem() }
        carryResidentsIn(store, steps)
        kinds.forEach { assertFalse(store.document.value.stands(it), "the person's own choice after the step is kept") }
    }

    @Test
    fun `a widget the launcher no longer brings leaves an own document once, and the rest stays`() {
        val retired = RetiredSteps.map { it.second }
        val start = standard.compositions.getValue(standard.start)
        retired.forEach { kind -> assertTrue(standard.compositions.values.none { c -> c.widgets().any { it.kind == kind } }, "the standard document has no $kind") }
        val held = start.residents.copy(widgets = start.residents.widgets + retired.mapIndexed { i, kind -> WidgetInstance(kind = kind, instanceId = "retired-$i") })
        val store = store(standard.copy(compositions = standard.compositions + (standard.start to start.copy(residents = held))))
        carryRetiredOut(store, dir.resolve(INTERFACE_STEPS_FILE))
        assertEquals(standard, store.document.value)
    }

    @Test
    fun `the library moves onto the home of an own document once, whatever stands on it, and its page and its way go`() {
        val packs = WidgetKind("library.packs")
        val clock = WidgetInstance(kind = WidgetKind("home.new.clock"), instanceId = "mine")
        val older = standard.copy(compositions = standard.compositions.mapValues { (_, c) -> c }).let { document ->
            document.flatMapWidgets(document.start) { widget ->
                when (widget.kind.value) {
                    "screen.home" -> listOf(
                        widget.copy(children = mapOf(SlotId("main") to SlotContent(listOf(clock)))),
                        WidgetInstance(kind = WidgetKind("screen.library"), instanceId = "screen.library", children = mapOf(SlotId("body") to SlotContent(listOf(WidgetInstance(kind = WidgetKind("library.body"), instanceId = "body"))))),
                    )
                    "nav.entry" -> if (widget.props["target"] == JsonPrimitive("Home")) listOf(widget, widget.copy(instanceId = "to-library", props = JsonObject(mapOf("target" to JsonPrimitive("Library"))))) else listOf(widget)
                    else -> listOf(widget)
                }
            }
        }
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(older)
        carryLibraryIn(store, steps)
        fun home() = store.document.value.compositions.getValue(standard.start).widgets().single { it.kind.value == "screen.home" }.children.getValue(SlotId("main")).widgets
        assertEquals(listOf(clock.kind, packs), home().map { it.kind })
        val left = store.document.value.compositions.getValue(standard.start).widgets().toList()
        assertTrue(left.none { it.kind.value in setOf("screen.library", "library.body") || it.instanceId == "to-library" })
        assertTrue(left.any { it.kind.value == "nav.entry" && it.props["target"] == JsonPrimitive("Home") })

        val _ = store.update { it.flatMapWidgets(it.start) { widget -> if (widget.kind == packs) emptyList() else listOf(widget) } }
        carryLibraryIn(store, steps)
        assertEquals(listOf(clock.kind), home().map { it.kind }, "taken off afterwards it stays off")
    }

    @Test
    fun `the way to the profile page on an own rail becomes the way to the accounts, once`() {
        val older = standard.flatMapWidgets(standard.start) { widget ->
            listOf(if (widget.kind.value == "accounts.menu") WidgetInstance(kind = WidgetKind("nav.entry"), instanceId = "to-profile", props = JsonObject(mapOf("target" to JsonPrimitive("Profile")))) else widget)
        }
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(older)
        carryAccountsIn(store, steps)
        assertEquals(standard, store.document.value)

        val _ = store.update { older }
        carryAccountsIn(store, steps)
        assertEquals(older, store.document.value, "put back afterwards it stays")
    }

    private companion object {
        /** What every own document names that was saved before the first module was cut out of the launcher and stepped in. */
        val NamedBeforeTheCuts: Set<String> = setOf(
            "nexira.i18n", "nexira.themes", "nexira.look.manager", "nexira.look.colour.nx.controls", "nexira.look.motion.nx.controls",
            "nexira.packs", "nexira.accounts", "nexira.catalogue", "nexira.source.mirror", "nexira.source.modrinth", "nexira.pages",
            "nexira.editor", "nexira.history", "nexira.launcher.screens",
        )
    }

    @Test
    fun `an own appearance page saved before its effects slot gets the standard one's once, and keeps it out after`() {
        val screen = WidgetKind("screen.background")
        val effects = SlotId("effects")
        fun Document.page() = compositions.values.flatMap { it.widgets().toList() }.single { it.kind == screen }
        val older = standard.compositions.keys.fold(standard) { doc, name ->
            doc.flatMapWidgets(name) { w -> listOf(if (w.kind == screen) w.copy(children = w.children - effects) else w) }
        }
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val store = store(older)
        carryEffectsIn(store, steps)
        assertEquals(standard.page().children[effects], store.document.value.page().children[effects])

        val _ = store.update { older }
        carryEffectsIn(store, steps)
        assertFalse(effects in store.document.value.page().children, "the person's own choice after the step is kept")
    }

    private fun Document.home() = compositions.values.flatMap { it.widgets().toList() }.single { it.kind == WidgetKind("screen.home") }

    private fun withHome(change: (List<WidgetInstance>) -> List<WidgetInstance>): Document = standard.compositions.keys.fold(standard) { doc, name ->
        doc.flatMapWidgets(name) { w ->
            listOf(if (w.kind.value != "screen.home") w else w.copy(children = w.children.mapValues { (_, slot) -> slot.copy(widgets = change(slot.widgets)) }))
        }
    }

    private val shippedBefore = HomeBeforeTheStage.map { WidgetInstance(kind = it, instanceId = it.value) }

    @Test
    fun `a home that did not scroll scrolls to the packs, and what stood on their page goes before them`() {
        val main = SlotId("main")
        val clock = WidgetInstance(kind = WidgetKind("home.new.clock"), instanceId = "clock")
        val note = WidgetInstance(kind = WidgetKind("note"), instanceId = "my-note")
        val older = standard.flatMapWidgets(standard.start) { widget ->
            if (widget.kind.value != "screen.home") listOf(widget)
            else listOf(
                widget.copy(children = mapOf(main to SlotContent(listOf(clock)))),
                WidgetInstance(kind = WidgetKind("screen.library"), instanceId = "screen.library", children = mapOf(SlotId("header") to SlotContent(listOf(WidgetInstance(kind = WidgetKind("library.header"), instanceId = "header"), note)))),
            )
        }
        val carried = withLibraryAtHome(older, standard)
        val home = carried.home().children.getValue(main)
        assertEquals(listOf("clock", "my-note", "library-packs-default"), home.widgets.map { it.instanceId })
        assertEquals(standard.home().children.getValue(main).viewport, home.viewport)
        assertFalse(namesLibraryPage(carried))
    }

    @Test
    fun `a home as it was shipped gets the stage once, and one put back after stays`() {
        val steps = dir.resolve(INTERFACE_STEPS_FILE)
        val older = withHome { shippedBefore }
        val store = store(older)
        carryStageIn(store, steps)
        assertEquals(standard.home().children, store.document.value.home().children)

        val _ = store.update { older }
        carryStageIn(store, steps)
        assertEquals(older, store.document.value)
    }

    @Test
    fun `a home somebody arranged stays theirs`() {
        val adjusted = shippedBefore.map { if (it.kind.value == "home.new.packlist") it.copy(props = JsonObject(mapOf("maxRows" to JsonPrimitive(5)))) else it }
        for (home in listOf(shippedBefore.dropLast(1), shippedBefore.reversed(), adjusted)) {
            val own = withHome { home }
            assertEquals(own, withStage(own, standard))
        }
    }
}
