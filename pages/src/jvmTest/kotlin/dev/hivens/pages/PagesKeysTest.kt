package dev.hivens.pages

import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.Opening
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.widget.api.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleKeysResult
import dev.hivens.widget.api.TakenContribution
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.command
import dev.hivens.widget.api.current
import dev.hivens.widget.api.registerModuleKeys
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonPrimitive
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The page a composition shows as the pages module answers it with nothing keeping a history: the start until another
 * is shown, moved by its commands, and told to whatever keeps a history when there is one.
 */
@OptIn(HostApi::class)
class PagesKeysTest {

    private val home = ScreenId("home")
    private val library = ScreenId("library")
    private val pack = ScreenId("pack")

    private fun brought(ids: List<ScreenId>): List<TakenContribution<ModuleContribution>> =
        ids.map { TakenContribution("test", ScreenContribution(it.value, "${it.value}.label", WidgetKind("screen.${it.value}"))) }

    private val taken = MutableStateFlow(brought(listOf(home, library, pack)))

    /** What [PagesKeys.Opened] was told, where the test answers it the way a history would. */
    private val heard = ArrayList<Opening>()

    private fun app(listening: Boolean): WidgetScope {
        val sources = WidgetDataRegistry()
        val commands = WidgetCommandRegistry()
        val services = ContributedServices().apply { listOf(TakenContributions::class).forEach(::expose) }
        assertEquals(ModuleKeysResult.Registered::class, registerModuleKeys(PagesModule.id, PagesKeysContribution, sources, commands, services)::class)
        if (listening) {
            val listener = object : KeyContribution {
                override val id = "test.history"
                override val label = "Test history"
                override fun declare(keys: ModuleKeys) = keys.command(PagesKeys.Opened) { command { heard += it } }
            }
            registerModuleKeys("test", listener, sources, commands, services)
        }
        return WidgetScope.app(sources, services.host(HostWith(Taken(taken)), Dispatchers.Unconfined), Dispatchers.Unconfined, commands)
    }

    private fun composition(listening: Boolean = false): WidgetScope = app(listening).child(ScopeLevel.Composition)

    private fun WidgetScope.shown(): HistoryEntry? = current(PagesKeys.Shown)

    private fun WidgetScope.show(show: Show) = findCommand(PagesKeys.Show)!!.run(show)

    @Test
    fun `a composition shows the screen it starts on until another is shown`() {
        val main = composition()
        assertEquals(HistoryEntry(home), main.shown())
        main.show(Show(library))
        assertEquals(HistoryEntry(library), main.shown())
    }

    @Test
    fun `a screen the composition does not have is not shown`() {
        val main = composition()
        main.show(Show(ScreenId("nowhere")))
        assertEquals(HistoryEntry(home), main.shown())
    }

    @Test
    fun `with nothing keeping a history a composition drawn again starts over`() {
        val first = app(listening = false)
        first.child(ScopeLevel.Composition).show(Show(pack))
        assertEquals(HistoryEntry(home), first.child(ScopeLevel.Composition).shown())
    }

    @Test
    fun `each page opened is told with the page it left, as the page left it`() {
        val main = composition(listening = true)
        main.findCommand(PagesKeys.Rewrite)!!.run(mapOf("noted" to JsonPrimitive(1)))
        main.show(Show(library, over = home))
        val noted = HistoryEntry(home, mapOf("noted" to JsonPrimitive(1)), opened = emptyMap())
        assertEquals(listOf(Opening(Show(library, over = home), left = noted)), heard)
    }

    @Test
    fun `the page shown asked for again stays as it is, and is still told`() {
        val main = composition(listening = true)
        main.show(Show(pack))
        main.findCommand(PagesKeys.Rewrite)!!.run(mapOf("noted" to JsonPrimitive(1)))
        val noted = main.shown()
        main.show(Show(pack))
        assertEquals(noted, main.shown())
        assertEquals(2, heard.size, "a history may still have to cut back to it")
    }

    @Test
    fun `a page brought back is shown as it is, and nothing is told`() {
        val main = composition(listening = true)
        val entry = HistoryEntry(pack, mapOf("noted" to JsonPrimitive(1)), opened = emptyMap())
        main.findCommand(PagesKeys.Present)!!.run(entry)
        assertEquals(entry, main.shown())
        main.findCommand(PagesKeys.Present)!!.run(HistoryEntry(ScreenId("nowhere")))
        assertEquals(entry, main.shown(), "one the composition has no screen for is not shown")
        assertEquals(emptyList(), heard)
    }

    @Test
    fun `a page whose screen is gone gives way to the start`() {
        val main = composition()
        main.show(Show(pack))
        taken.value = brought(listOf(home, library))
        assertEquals(HistoryEntry(home), main.shown())
    }

    @Test
    fun `a composition with no screens shows nothing`() {
        taken.value = emptyList()
        assertNull(composition().shown())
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
