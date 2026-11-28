// The history module is compiled into the application and keeps its store for the host's levels, out of the reach
// of the modules the host does not trust.
@file:OptIn(HostApi::class)

package hivens.history

import hivens.history.api.History
import hivens.history.api.HistoryApi
import hivens.history.api.HistoryKeys
import hivens.pages.api.HistoryEntry
import hivens.pages.api.PagesApi
import hivens.widget.model.CompositionName
import hivens.pages.api.Opening
import hivens.pages.api.presentKey
import hivens.pages.api.PagesKeys
import hivens.pages.api.ScreenId
import hivens.widget.api.CompiledModule
import hivens.widget.api.service
import hivens.widget.api.CompositionKeys
import hivens.widget.api.HostApi
import hivens.widget.api.InterfaceKeys
import kotlinx.coroutines.flow.StateFlow
import hivens.widget.api.InterfaceRestarts
import hivens.widget.api.KeyContribution
import hivens.widget.api.LevelContext
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.command
import hivens.widget.api.flowSource
import hivens.widget.api.get
import hivens.widget.api.hostService
import hivens.widget.api.hostServices
import hivens.widget.model.ApiVersion
import hivens.widget.model.ScopeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/**
 * The history module as the application carries it: compiled in, and brought in by a document that names
 * [HistoryApi.ID] like any jar would be. It keeps what the pages module's pages showed, so it requires that module,
 * hears of every page it opens and brings older ones back.
 */
object HistoryModule : CompiledModule {
    override val id: String = HistoryApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(HistoryModule::class.java, HistoryApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(HistoryApi.ID to HistoryApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)

    // The API's own object lives in its artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(HistoryApi.ID to setOf(HistoryApi::class.java.name.substringBeforeLast('.')))
    override val contributions: List<ModuleContribution> = listOf(HistoryKeysContribution)

    private const val NAME = "history.name"
}

/**
 * Every key in [HistoryKeys] and the pages API's [PagesKeys.Opened], [PagesKeys.Kept] and [PagesKeys.Resume], answered per composition from
 * the history [Histories] keeps for it by its name, rooted on the screen the pages module says the composition starts
 * on. A composition drawn without a name, a preview's, has no history kept: it stands on its start.
 */
object HistoryKeysContribution : KeyContribution {
    override val id: String = "history.keys"
    override val label: String = "History"

    override fun declare(keys: ModuleKeys) {
        keys.hostService(ScopeLevel.App) { Histories() }
        keys.service(ScopeLevel.Composition) { TrackedHistories() }

        keys.source(HistoryKeys.History, sample = { History(SAMPLE_ROOT) }) { composition ->
            val tracked = composition.tracked() ?: return@source flowSource(MutableStateFlow(History(composition.start() ?: SAMPLE_ROOT)))
            flowSource(tracked.history.now)
        }
        keys.source(PagesKeys.Kept, sample = { emptySet() }) { composition ->
            val tracked = composition.tracked() ?: return@source flowSource(MutableStateFlow(emptySet()))
            fun kept(now: History) = now.reachable.mapTo(HashSet()) { it.page }
            val now = tracked.history.now
            flowSource(now.map(::kept).stateIn(composition.coroutineScope, SharingStarted.Eagerly, kept(now.value)))
        }
        keys.source(PagesKeys.Resume, sample = { null }) { composition ->
            val name = composition.find(CompositionKeys.Name)?.state?.value
            val root = composition.start()
            val history = if (name == null || root == null) null else composition.histories().of(name, root, composition.restarts()?.value)
            flowSource(MutableStateFlow(history?.now?.value?.current))
        }
        keys.command(PagesKeys.Opened) { composition -> command { opening -> composition.tracked()?.opened(opening) } }
        keys.command(HistoryKeys.Back) { composition -> command { composition.tracked()?.move { back() } } }
        keys.command(HistoryKeys.Forward) { composition -> command { composition.tracked()?.move { forward() } } }
        keys.command(HistoryKeys.BackTo) { composition -> command { entry -> composition.tracked()?.move { backTo(entry) } } }
    }

    /** What the palette shows a history as, and where a composition with no start of its own starts. */
    private val SAMPLE_ROOT = ScreenId("home")
}

/** The history of the composition this level is, or null for one drawn without its name or start. */
private fun LevelContext.tracked(): TrackedHistory? = services.get<TrackedHistories>().of(this)

/** The screen the composition starts on, as the pages module says. */
private fun LevelContext.start(): ScreenId? = find(PagesKeys.Start)?.state?.value

private fun LevelContext.histories(): Histories = hostServices.get<Histories>()

/** How often the interface started over after a crash, as the host counts it. */
private fun LevelContext.restarts(): StateFlow<InterfaceRestarts>? = find(InterfaceKeys.Restarts)?.state

/** What a composition's level keeps of its history, one per level, made once the composition has a name and a start. */
internal class TrackedHistories {
    private var tracked: TrackedHistory? = null

    @Synchronized
    fun of(composition: LevelContext): TrackedHistory? {
        tracked?.let { return it }
        val name = composition.find(CompositionKeys.Name)?.state?.value ?: return null
        val root = composition.start() ?: return null
        return TrackedHistory(composition, name, root).also { tracked = it }
    }
}

/**
 * The history of one composition, on top of the pages module: each page it opens goes on the history, and each move
 * of the history brings the page it lands on back with [PagesKeys.Present]. A page shown that rewrote its values is
 * taken in before the history moves off it, so back finds them.
 *
 * What it keeps out it keeps out of the arrows as well: a screen gone, or a page opened with a value its module says
 * is gone. It roots on the screen the composition starts on and follows it, and an interface that starts over after a
 * crash finds it stepped back, see [Histories.afterCrash].
 */
internal class TrackedHistory(private val composition: LevelContext, name: CompositionName, root: ScreenId) {
    private val histories = composition.histories()
    private val restarts = composition.restarts()
    private val shown = composition.find(PagesKeys.Shown)?.state

    val history: CompositionHistory = histories.of(name, root, restarts?.value)

    // The page it stood on the pages module already shows, [PagesKeys.Resume], so nothing is brought back until the
    // history moves.
    init {
        val scope = composition.coroutineScope
        restarts?.let { flow -> scope.launch { flow.collect { moved { histories.of(name, root, it) } } } }
        composition.find(PagesKeys.Start)?.state?.let { start ->
            scope.launch { start.collect { screen -> if (screen != null) history.follow(screen) } }
        }
        composition.find(PagesKeys.Screens)?.state?.let { screens ->
            scope.launch { screens.collect { all -> if (all.isNotEmpty()) moved { retain { entry -> all.any { it.id == entry.screen } } } } }
        }
        scope.launch { composition.presentValues(history).collect { present -> moved { retain { it.stillThere(present) } } } }
        // Kept live, so whoever reads the history reads what the page shown rewrote at once.
        shown?.let { flow -> scope.launch { flow.collect { entry -> entry?.let(history::adopt) } } }
    }

    /** Puts what [opening] opened on the history, taking in first what the page left had rewritten. */
    fun opened(opening: Opening) {
        opening.left?.let(history::adopt)
        moved { show(opening.show) }
    }

    /** Moves the history by [step] from the page shown as it stands now. */
    fun move(step: CompositionHistory.() -> Unit) {
        shown?.value?.let(history::adopt)
        moved(step)
    }

    // Brings back the page the history stands on after [step], where [step] moved it and it is not the one shown.
    private fun moved(step: CompositionHistory.() -> Unit) {
        val before = history.now.value
        history.step()
        if (history.now.value != before) present()
    }

    private fun present() {
        val current = history.now.value.current
        if (shown?.value != current) composition.findCommand(PagesKeys.Present)?.run(current)
    }
}

/**
 * What still exists of every value the entries of [history] were opened with, by the value's id, for each value whose
 * module answers [presentKey]. Follows the entries as they change, and the answers as they do.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun LevelContext.presentValues(history: CompositionHistory): Flow<Map<String, Set<JsonElement>>> =
    history.now
        .map { now -> now.reachable.flatMapTo(HashSet()) { it.opened.keys } }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            val answered = ids.mapNotNull { id -> find(presentKey(id))?.state?.map { id to it } }
            if (answered.isEmpty()) flowOf(emptyMap()) else combine(answered) { it.toMap() }
        }

/** Whether every value this entry was opened with that [present] answers for is among them. */
private fun HistoryEntry.stillThere(present: Map<String, Set<JsonElement>>): Boolean =
    opened.all { (id, value) -> present[id]?.contains(value) ?: true }
