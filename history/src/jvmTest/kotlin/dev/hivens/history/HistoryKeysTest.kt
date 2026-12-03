package dev.hivens.history

import dev.hivens.history.api.HistoryKeys
import dev.hivens.pages.PagesKeysContribution
import dev.hivens.pages.PagesModule
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PageValue
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.widget.api.InterfaceKeys
import dev.hivens.widget.api.InterfaceRestarts
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeysResult
import dev.hivens.widget.api.TakenContribution
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.current
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.registerModuleKeys
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonPrimitive
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The history module's keys as a composition reads them, on top of the pages module: kept by the composition's name
 * across its levels, fed by every page the pages module opens, bringing pages back with what they rewrote, holding to
 * the screens there are, and stepped back after the interface crashed.
 */
@OptIn(HostApi::class)
class HistoryKeysTest {

    private val home = ScreenId("home")
    private val library = ScreenId("library")
    private val pack = ScreenId("pack")

    private val restarts = MutableStateFlow(InterfaceRestarts())
    private val packValue = PageValue("pack.page", String.serializer())
    private val packs = MutableStateFlow(setOf(packValue.json("a"), packValue.json("b")))

    private fun brought(ids: List<ScreenId>): List<TakenContribution<ModuleContribution>> =
        ids.map { TakenContribution("test", ScreenContribution(it.value, "${it.value}.label", WidgetKind("screen.${it.value}"))) }

    private val taken = MutableStateFlow(brought(listOf(home, library, pack)))

    private val app: WidgetScope = run {
        val sources = WidgetDataRegistry().apply {
            register(InterfaceKeys.Restarts, flowSource(restarts))
            // As the module of the value answers which of its values are still there.
            register(packValue.present, flowSource(packs))
        }
        val commands = WidgetCommandRegistry()
        val services = ContributedServices().apply { listOf(TakenContributions::class).forEach(::expose) }
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys(PagesModule.id, PagesKeysContribution, sources, commands, services))
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys(HistoryModule.id, HistoryKeysContribution, sources, commands, services))
        WidgetScope.app(sources, services.host(HostWith(Taken(taken)), Dispatchers.Unconfined), Dispatchers.Unconfined, commands)
    }

    /** A level of the composition "main", as whoever draws it hands it its name. */
    private fun composition(): WidgetScope = app.child(ScopeLevel.Window).child(ScopeLevel.Composition).apply {
        provide(CompositionKeys.Name, CompositionName("main"))
    }

    /** The screen shown, where the history and the pages module agree on it. */
    private fun WidgetScope.shown(): ScreenId? {
        val drawn = current(PagesKeys.Shown)
        assertEquals(current(HistoryKeys.History)?.current, drawn, "the page drawn is the one the history stands on")
        return drawn?.screen
    }

    private fun WidgetScope.show(show: Show) = findCommand(PagesKeys.Show)!!.run(show)

    private fun WidgetScope.back() = findCommand(HistoryKeys.Back)!!.run(Unit)

    private fun WidgetScope.forward() = findCommand(HistoryKeys.Forward)!!.run(Unit)

    @Test
    fun `a page shown moves the history, and back and forward walk it`() {
        val main = composition()
        assertEquals(home, main.shown())
        main.show(Show(library))
        assertEquals(library, main.shown())
        main.back()
        assertEquals(home, main.shown())
        main.forward()
        assertEquals(library, main.shown())
    }

    @Test
    fun `a screen the composition does not have is not shown`() {
        val main = composition()
        main.show(Show(ScreenId("nowhere")))
        assertEquals(home, main.shown())
        assertEquals(listOf(HistoryEntry(home)), main.current(HistoryKeys.History)!!.entries)
    }

    @Test
    fun `back finds what a page rewrote before it was left`() {
        val main = composition()
        main.show(Show(pack, mapOf(packValue.of("a"))))
        main.findCommand(PagesKeys.Rewrite)!!.run(mapOf("pack.settings" to JsonPrimitive("Version")))
        main.show(Show(library))
        main.back()
        assertEquals(JsonPrimitive("Version"), main.current(PagesKeys.Shown)!!.values["pack.settings"])
        main.shown()
    }

    @Test
    fun `a section cut back to the screen it goes over brings that page back as it was left`() {
        val main = composition()
        main.findCommand(PagesKeys.Rewrite)!!.run(mapOf("tab" to JsonPrimitive(2)))
        main.show(Show(library))
        main.show(Show(home, over = home))
        assertEquals(JsonPrimitive(2), main.current(PagesKeys.Shown)!!.values["tab"])
        assertEquals(listOf(home), main.current(HistoryKeys.History)!!.entries.map { it.screen })
        main.shown()
    }

    @Test
    fun `the composition drawn again on a new level goes on from where it stood`() {
        val first = composition()
        first.show(Show(pack))
        first.close()
        assertEquals(pack, composition().shown())
    }

    @Test
    fun `a screen gone leaves the history`() {
        val main = composition()
        main.show(Show(library))
        main.show(Show(pack))
        taken.value = brought(listOf(home, library))
        assertEquals(library, main.shown())
        main.forward()
        assertEquals(library, main.shown(), "nor is it ahead")
    }

    @Test
    fun `a page opened with a value its module says is gone leaves the history, and one no module answers for stays`() {
        val main = composition()
        main.show(Show(pack, mapOf(packValue.of("a"))))
        main.show(Show(pack, mapOf(packValue.of("b"))))
        main.show(Show(library, mapOf("nobody.answers" to packValue.json("x"))))
        main.back()
        packs.value = setOf(packValue.json("a"))
        assertEquals(listOf(home, pack), main.current(HistoryKeys.History)!!.entries.map { it.screen })
        assertEquals(packValue.json("a"), main.current(PagesKeys.Shown)!!.opened["pack.page"], "the deleted pack's page is gone")
        main.forward()
        assertEquals(library, main.shown(), "a value nobody answers for is never gone")
    }

    @Test
    fun `after the interface crashed the composition drawn again stands one step back`() {
        val first = composition()
        first.show(Show(library))
        first.show(Show(pack))
        first.close()
        restarts.value = InterfaceRestarts(count = 1, again = false)
        assertEquals(library, composition().shown())
    }

    @Test
    fun `a crash told while the composition is drawn steps it back`() {
        val main = composition()
        main.show(Show(library))
        main.show(Show(pack))
        main.shown()
        restarts.value = InterfaceRestarts(count = 1, again = false)
        assertEquals(library, main.shown())
    }

    @Test
    fun `the pages kept are those the history can bring back`() {
        val main = composition()
        main.show(Show(library))
        main.show(Show(pack))
        main.back()
        assertEquals(setOf("home", "library", "pack"), main.current(PagesKeys.Kept))
        main.show(Show(home, over = home))
        assertEquals(setOf("home"), main.current(PagesKeys.Kept))
    }
}

/** What the modules brought, as the host hands them to the modules it trusts. */
@OptIn(HostApi::class)
private class Taken(override val all: MutableStateFlow<List<TakenContribution<ModuleContribution>>>) : TakenContributions

/** A host whose only service is what the modules brought. */
@OptIn(HostApi::class)
private class HostWith(private val taken: TakenContributions) : LevelServicesHost {
    override val services: LevelServices = object : LevelServices {
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> find(type: KClass<T>): T? = if (type == TakenContributions::class) taken as T else null

        override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException("no ${type.qualifiedName} here")
    }

    override fun child(level: ScopeLevel): LevelServicesHost = this

    override fun close() = Unit
}
