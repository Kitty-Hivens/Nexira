package dev.hivens.pages

import dev.hivens.history.api.History
import dev.hivens.history.api.HistoryKeys
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.Opening
import dev.hivens.pages.api.PageKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.levelFor
import dev.hivens.pages.api.name
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.pages.api.Show
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.ModuleKeysResult
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.command
import dev.hivens.scope.current
import dev.hivens.scope.flowSource
import dev.hivens.scope.registerModuleKeys
import dev.hivens.services.ScopeLevel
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

    /** What a history says of itself, where the test keeps one. */
    private var history: MutableStateFlow<History>? = null

    private fun app(listening: Boolean): LevelScope {
        val sources = SourceRegistry()
        val commands = CommandRegistry()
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
        history?.let { kept ->
            val keeper = object : KeyContribution {
                override val id = "test.kept"
                override val label = "Test kept"
                override fun declare(keys: ModuleKeys) = keys.source(HistoryKeys.History, sample = { kept.value }) { flowSource(kept) }
            }
            registerModuleKeys("test", keeper, sources, commands, services)
        }
        return LevelScope.app(sources, services.host(HostWith(Taken(taken)), Dispatchers.Unconfined), Dispatchers.Unconfined, commands)
    }

    private fun composition(listening: Boolean = false): LevelScope = app(listening).child(ScopeLevel.Composition)

    private fun LevelScope.shown(): HistoryEntry? = current(PagesKeys.Shown)

    private fun LevelScope.show(show: Show) = findCommand(PagesKeys.Show)!!.run(show)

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
    fun `under a screen shown over the page the composition stands on that page`() {
        val settings = ScreenId("settings")
        taken.value = brought(listOf(home, library, pack)) +
            TakenContribution("test", ScreenContribution(settings.value, "settings.label", WidgetKind("screen.settings"), presentation = ScreenPresentation.Overlay))
        val main = composition()
        fun standing() = main.current(PagesKeys.Standing)
        assertEquals(HistoryEntry(home), standing())

        main.show(Show(library))
        main.show(Show(settings))
        assertEquals(settings, main.shown()?.screen)
        assertEquals(HistoryEntry(library), standing())
        main.findCommand(PagesKeys.Rewrite)!!.run(mapOf("tab" to JsonPrimitive(1)))
        assertEquals(HistoryEntry(library), standing(), "what the screen over it writes is its own")

        main.show(Show(pack))
        assertEquals(HistoryEntry(pack), standing())
    }

    @Test
    fun `a screen shown over the page, come back to from a page opened out of it, stands on the page it was opened from`() {
        val settings = ScreenId("settings")
        taken.value = brought(listOf(home, library, pack)) +
            TakenContribution("test", ScreenContribution(settings.value, "settings.label", WidgetKind("screen.settings"), presentation = ScreenPresentation.Overlay))
        val kept = MutableStateFlow(History(home)).also { history = it }
        val main = composition()
        listOf(library, settings, pack).forEach { screen ->
            main.show(Show(screen))
            kept.value = kept.value.show(Show(screen))
        }
        assertEquals(HistoryEntry(pack), main.current(PagesKeys.Standing))

        kept.value = kept.value.back()
        main.findCommand(PagesKeys.Present)!!.run(kept.value.current)
        assertEquals(settings, main.shown()?.screen)
        assertEquals(HistoryEntry(library), main.current(PagesKeys.Standing), "and not on the page that was opened out of it")

        kept.value = kept.value.back()
        main.findCommand(PagesKeys.Present)!!.run(kept.value.current)
        assertEquals(HistoryEntry(library), main.shown(), "so closing it changes nothing under it")
    }

    @Test
    fun `what was asked for is told as it was asked, a screen shown over the page included`() {
        val settings = ScreenId("settings")
        taken.value = brought(listOf(home, library, pack)) +
            TakenContribution("test", ScreenContribution(settings.value, "settings.label", WidgetKind("screen.settings"), presentation = ScreenPresentation.Overlay))
        val main = composition(listening = true)
        main.show(Show(library))
        main.show(Show(settings, over = home))
        assertEquals(Opening(Show(settings, over = home), left = HistoryEntry(library)), heard.last(), "where it goes in the history is the asker's to say")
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
    fun `a page says what it is called, and stays the page it was`() {
        val main = composition(listening = true)
        main.show(Show(pack))
        val opened = main.shown()!!
        assertNull(opened.name)
        main.pages.levelFor(opened).findCommand(PageKeys.SetName)!!.run("My pack")
        assertEquals("My pack", main.shown()!!.name)
        assertEquals(opened.page, main.shown()!!.page)
        main.show(Show(library))
        assertEquals("My pack", heard.last().left!!.name, "whatever keeps a history is handed the name with the page")
    }

    @Test
    fun `a page no longer shown does not name the one that is`() {
        val main = composition()
        main.show(Show(pack))
        val left = main.pages.levelFor(main.shown()!!)
        main.show(Show(library))
        left.findCommand(PageKeys.SetName)!!.run("My pack")
        assertNull(main.shown()!!.name)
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
