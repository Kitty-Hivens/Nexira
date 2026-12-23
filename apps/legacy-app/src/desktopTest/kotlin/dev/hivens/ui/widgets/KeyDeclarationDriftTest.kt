package dev.hivens.ui.widgets

import dev.hivens.widget.api.widgets
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.ui.launcherServices
import dev.hivens.ui.HostKeys
import androidx.compose.runtime.Composable
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.editor.DocumentAdmission
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.scope.KeyDeclaration
import dev.hivens.scope.KeyKind
import dev.hivens.scope.KeyOrigin
import dev.hivens.pages.api.PageKeys
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.scope.CommandKey
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.contentAt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The ids widgets name in their needs, the keys the launcher declares, and the
 * screens that say they hand them, held together. Each is a string in a
 * different file, and a typo in any of them does not fail anything at runtime: the
 * widget silently leaves the palette, or draws the placeholder on its own page.
 */
class KeyDeclarationDriftTest {

    // The registries the launcher's module builds, from stand-in flows, with the keys of
    // every module compiled in, the way the launcher registers them.
    private val data = uiDataRegistry(
        background       = MutableStateFlow(BackgroundSettings()),
    )

    private val commands = uiCommandRegistry({})

    init {
        moduleKeys(
            keys     = HostKeys(data, commands, launcherServices(CompiledModules)),
            compiled = CompiledModules,
            jars     = emptyList(),
        )
    }

    private fun declarationOf(id: String): KeyDeclaration? = data.declarationOf(id) ?: commands.declarationOf(id)

    private val declared: List<KeyDeclaration> = (data.keys() + commands.keys()).mapNotNull(::declarationOf)

    @Test
    fun `every need of every built-in widget and of every module names a key the launcher declares`() {
        val widgets = GeneratedWidgetRegistry.all().values + CompiledModules.flatMap { it.widgets.all().values }
        val unknown = widgets.flatMap { descriptor ->
            descriptor.needs.filter { declarationOf(it) == null }.map { "${descriptor.kind.value} needs '$it'" }
        }
        assertEquals(emptyList(), unknown, "these widgets would be kept off every surface and drawn as misplaced everywhere")
    }

    @Test
    fun `every show condition of every widget the build carries names a source the launcher declares`() {
        val widgets = GeneratedWidgetRegistry.all().values + CompiledModules.flatMap { it.widgets.all().values }
        val unknown = widgets.mapNotNull { descriptor ->
            val condition = descriptor.shownWhen ?: return@mapNotNull null
            "${descriptor.kind.value} is shown under '$condition'".takeIf { declarationOf(condition)?.kind != KeyKind.Source }
        }
        assertEquals(emptyList(), unknown, "these widgets would be hidden on every surface")
    }

    @Test
    fun `every key a built-in widget needs below the app has a sample to be shown on`() {
        val bare = GeneratedWidgetRegistry.all().values.flatMap { descriptor ->
            descriptor.needs
                .filter { id -> declarationOf(id)?.level?.let { it != ScopeLevel.App } == true }
                .filter { id -> (data.sampleOf(id) ?: commands.sampleOf(id)) == null }
                .map { "${descriptor.kind.value} needs '$it'" }
        }
        assertEquals(emptyList(), bare, "the palette would show these as a letter, and the editor as a warning card")
    }

    // The developer overlay's toggle is answered only by a build that has the overlay,
    // so on one that has not the key is absent, and a widget that needs it is kept off
    // rather than drawn with a button that does nothing.
    @Test
    fun `every app command in the catalog is answered by the shared registry, except the host's own`() {
        val catalog = Commands::class.java.declaredMethods
            .filter { it.parameterCount == 0 && CommandKey::class.java.isAssignableFrom(it.returnType) }
            .map { it.invoke(Commands) as CommandKey<*> }
        assertTrue(catalog.isNotEmpty())
        val unanswered = catalog.filter { it.level == ScopeLevel.App && it.id !in commands.keys() }.map { it.id }
        assertEquals(setOf(Commands.ToggleDebugOverlay.id), unanswered.toSet())
        assertEquals(null, commands.declarationOf(Commands.ToggleDebugOverlay.id), "absent, not answered by something that does nothing")
        val needy = GeneratedWidgetRegistry.all().keys.first()
        val admission = DocumentAdmission(::declarationOf, { kind -> if (kind == needy) Needs(listOf(Commands.ToggleDebugOverlay.id)) else GeneratedWidgetRegistry[kind] })
        val standard = StandardDocument.load()
        val anywhere = NodePath(standard.start, NodeRoot.Layout(standard.compositions.getValue(standard.start).start, standard.compositions.getValue(standard.start).startConfig!!.layouts.first().id))
        assertEquals(listOf(Commands.ToggleDebugOverlay.id), admission.missing(needy, anywhere, standard), "a widget that needs it is kept off where no host answers it")
    }

    @Test
    fun `every key a page's owner hands is declared by the screen that hands it, and only by one`() {
        val handedOver = declared.filter { it.level == ScopeLevel.Page && it.origin == KeyOrigin.Owner }.map { it.id }.toSet()
        val listed = (GeneratedWidgetRegistry.all().values + CompiledModules.flatMap { it.widgets.all().values }).flatMap { it.hands }
        // A style of a pack's page is drawn by the page itself and stands in no slot, so nothing is handed to one.
        val toTheStyle = setOf(PackPageKeys.PAGE_ID, PackPageKeys.SHOW_SECTION_ID, PackPageKeys.OPEN_SETTINGS_ID)
        assertEquals(handedOver, listed.toSet() + PageKeys.Entry.id + toTheStyle, "a key a page hands that no screen declares keeps its widgets off that page too")
        assertEquals(listed.size, listed.toSet().size, "a key is handed by one screen")
    }

    @Test
    fun `the standard document puts no widget where something it needs has no answer`() {
        val standard = StandardDocument.load()
        val admission = DocumentAdmission(::declarationOf, ::descriptorOf, everyPage = setOf(PageKeys.Entry.id))
        val misplaced = standard.compositions.flatMap { (name, composition) ->
            composition.configs.flatMap { (id, config) ->
                config.layouts.flatMap { layout -> standing(standard, NodePath(name, NodeRoot.Layout(id, layout.id))).toList() }
            }
        }.mapNotNull { (path, widget) ->
            admission.missing(widget.kind, path, standard).takeIf { it.isNotEmpty() }?.let { "${widget.kind.value} at $path: $it" }
        }
        assertTrue(misplaced.isEmpty(), "a fresh install would draw these as misplaced: $misplaced")
    }

    /** A widget the launcher carries, its own or a compiled module's, the pages host among them. */
    private fun descriptorOf(kind: WidgetKind): WidgetDescriptor? =
        GeneratedWidgetRegistry[kind] ?: CompiledModules.firstNotNullOfOrNull { it.widgets[kind] }

    /**
     * Every widget drawn under [path], with the slot it stands in, as the document resolves each slot: the slots a
     * widget declares, and those it holds where its content names them, the pages host's screens.
     */
    private fun standing(document: Document, path: NodePath): Sequence<Pair<NodePath, WidgetInstance>> = sequence {
        document.contentAt(path)?.widgets.orEmpty().forEach { widget ->
            yield(path to widget)
            val descriptor = descriptorOf(widget.kind) ?: return@forEach
            val slots = if (descriptor.openSlots) widget.children.keys.toList() else descriptor.slots
            slots.forEach { slot -> yieldAll(standing(document, path.child(widget.instanceId, slot))) }
        }
    }

    private class Needs(override val needs: List<String>) : WidgetDescriptor {
        override val kind = WidgetKind("test.needy")
        override val displayName = "needy"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) = Unit
    }
}
