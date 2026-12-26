package dev.hivens.pages

import dev.hivens.ui.nx.NxUi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.history.api.HistoryKeys
import dev.hivens.i18n.api.I18nApi
import dev.hivens.pages.api.PageKeys
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.namedPage
import dev.hivens.pages.api.pagesHost
import dev.hivens.pages.api.pagesHostProps
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.pages.api.ScreenView
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.services.find
import dev.hivens.scope.flowSource
import dev.hivens.module.api.ofKind
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.Opening
import dev.hivens.pages.api.Show
import dev.hivens.scope.command
import dev.hivens.scope.service
import dev.hivens.widget.api.widgetsOf
import dev.hivens.services.get
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/**
 * The pages module as the application carries it: compiled in,
 * or by the history module, which requires it. It takes the screens the modules contribute and answers which page is
 * shown, with no history of its own.
 */
object PagesModule : CompiledModule {
    override val id: String = PagesApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(PagesModule::class.java, PagesApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)

    // The host swaps pages with the kit's swap, which reads its timing from the look's motion.
    /** What it draws with, so a change to the components is a version it can be refused on. */
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The look's motion for the swap, the way back for closing a screen shown over the page, and the words a screen's
    // title is in.
    override val uses: Map<String, ApiVersion> = mapOf(
        MotionApi.ID to MotionApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
    )

    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(ScreenContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(PagesKeysContribution, widgetsOf(pagesWidgets))

    private const val NAME = "pages.name"
}

/**
 * The keys of [PagesKeys] the pages module answers, per composition: the screens contributed, the one the composition's
 * host starts on, the page shown and the commands that change it, and the entry its host provides each page. [PagesKeys.Opened], [PagesKeys.Kept] and
 * [PagesKeys.Resume] are left to whatever keeps a history.
 */
object PagesKeysContribution : KeyContribution {
    override val id: String = "pages.keys"
    override val label: String = "Pages"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.Composition) { ShownPages() }
        keys.source(PagesKeys.Screens, sample = { emptyList() }) { composition ->
            val taken = composition.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            val screens = taken.map { all -> screensOf(all.ofKind()) }
            flowSource(screens.stateIn(composition.coroutineScope, SharingStarted.Eagerly, screensOf(taken.value.ofKind())))
        }
        keys.source(PagesKeys.Start, sample = { null }) { composition ->
            val screens = composition.find(PagesKeys.Screens)?.state ?: MutableStateFlow(emptyList())
            val record = composition.record()
            val start = combine(screens, record) { all, own -> startOf(all, own?.pagesHost()) }
            flowSource(start.stateIn(composition.coroutineScope, SharingStarted.Eagerly, startOf(screens.value, record.value?.pagesHost())))
        }
        keys.source(PagesKeys.Shown, sample = { null }) { composition -> flowSource(composition.shownPage().shown) }
        keys.source(PagesKeys.Standing, sample = { null }) { composition -> flowSource(composition.shownPage().standing) }
        keys.command(PagesKeys.Show) { composition ->
            val page = composition.shownPage()
            command { show -> page.show(show) }
        }
        keys.command(PagesKeys.Present) { composition ->
            val page = composition.shownPage()
            command { entry -> page.present(entry) }
        }
        keys.command(PagesKeys.Rewrite) { composition ->
            val page = composition.shownPage()
            command { values -> page.rewrite(values) }
        }
        keys.command(PageKeys.SetName) { page ->
            command { name ->
                // A page fading out has another one shown over it, whose name this is not.
                val shown = page.find(PagesKeys.Shown)?.state?.value
                val drawn = page.find(PageKeys.Entry)?.state?.value
                if (shown != null && shown.page == drawn?.page) page.findCommand(PagesKeys.Rewrite)?.run(namedPage(name))
            }
        }
        // The entry each page is drawn for, which the page host provides on the page's level.
        keys.owned(PageKeys.Entry) { HistoryEntry(ScreenId("sample")) }
    }
}

/** The page shown of the composition this level is, made by the first of its keys read. */
private fun LevelContext.shownPage(): ShownPage = services.get<ShownPages>().of(this)

/** What a composition's level keeps of its page shown, one per level. */
internal class ShownPages {
    private var page: ShownPage? = null

    @Synchronized
    fun of(composition: LevelContext): ShownPage = page ?: ShownPage(composition).also { page = it }
}

/**
 * The page a composition shows, and no other: the one it goes on from ([PagesKeys.Resume]) or the screen it starts on,
 * until another is shown. Moved from any thread. A page whose screen leaves the composition gives way to the start, as
 * does nothing shown once there is a start.
 */
internal class ShownPage(private val composition: LevelContext) {
    private val screens: StateFlow<List<ScreenView>> = composition.find(PagesKeys.Screens)?.state ?: MutableStateFlow(emptyList())
    private val start: StateFlow<ScreenId?> = composition.find(PagesKeys.Start)?.state ?: MutableStateFlow(null)
    private val state = MutableStateFlow(composition.find(PagesKeys.Resume)?.state?.value?.takeIf { has(it.screen) } ?: start())

    private val under = MutableStateFlow(state.value?.takeUnless { isOver(it) })

    val shown: StateFlow<HistoryEntry?> = state.asStateFlow()

    /** See [PagesKeys.Standing]. */
    val standing: StateFlow<HistoryEntry?> = under.asStateFlow()

    init {
        composition.coroutineScope.launch {
            combine(screens, start) { _, _ -> }.collect { move { now -> now?.takeIf { has(it.screen) } ?: start() } }
        }
    }

    /** Moves the page shown to what [next] makes of it, and the page stood on with it, that one first: [from] under a screen shown over one. */
    @Synchronized
    private fun move(from: HistoryEntry? = null, next: (HistoryEntry?) -> HistoryEntry?) {
        val to = next(state.value)
        under.value = if (to != null && !isOver(to)) to else (from ?: under.value)?.takeIf { has(it.screen) }
        state.value = to
    }

    /** Shows what [show] asks for and tells [PagesKeys.Opened], where the composition has its screen. */
    fun show(show: Show) {
        if (!has(show.screen)) return
        val target = HistoryEntry(show.screen, show.values)
        var left: HistoryEntry? = null
        move { now ->
            left = now
            if (now?.page == target.page) now else target
        }
        composition.findCommand(PagesKeys.Opened)?.run(Opening(show, left))
    }

    /** Shows [entry] as it is, where the composition has its screen. */
    fun present(entry: HistoryEntry) {
        if (has(entry.screen)) move(from = if (isOver(entry)) openedFrom() else null) { entry }
    }

    /**
     * The page the screen a history has just come back to was opened from. The one shown until now is a page opened out of
     * that screen, and left under it closing the screen would seem to close both.
     */
    private fun openedFrom(): HistoryEntry? =
        composition.find(HistoryKeys.History)?.state?.value?.entries?.dropLast(1)?.lastOrNull { has(it.screen) && !isOver(it) }

    /** Rewrites values of the page shown, see [HistoryEntry.rewritten]. */
    fun rewrite(values: Map<String, JsonElement?>) = move { it?.rewritten(values) }

    private fun start(): HistoryEntry? = start.value?.let { HistoryEntry(it) }

    private fun isOver(entry: HistoryEntry): Boolean = screens.value.any { it.id == entry.screen && it.presentation == ScreenPresentation.Overlay }

    // True where nothing says which screens the composition has.
    private fun has(screen: ScreenId): Boolean = screens.value.takeIf { it.isNotEmpty() }?.any { it.id == screen } ?: true
}

/** The composition's own record, or nothing where whoever draws it hands none. */
private fun LevelContext.record(): StateFlow<Composition?> =
    find(CompositionKeys.Record)?.state?.let { flow -> flow.map { it }.stateIn(coroutineScope, SharingStarted.Eagerly, flow.value) }
        ?: MutableStateFlow(null)

/** The screens the modules brought, each once, the first to bring an id keeping it. */
internal fun screensOf(contributed: List<TakenContribution<ScreenContribution>>): List<ScreenView> =
    contributed.distinctBy { it.item.id }.map { taken ->
        ScreenView(
            id = ScreenId(taken.item.id),
            title = taken.item.label,
            owner = taken.moduleId,
            icon = taken.item.icon,
            kind = taken.item.kind,
            presentation = taken.item.presentation,
        )
    }

/** The screen [host] starts on where it names one there is, or the first of [screens]. */
internal fun startOf(screens: List<ScreenView>, host: WidgetInstance?): ScreenId? {
    val named = host?.pagesHostProps()?.start?.takeIf { it.isNotBlank() }?.let(::ScreenId)
    return named?.takeIf { id -> screens.any { it.id == id } } ?: screens.firstOrNull()?.id
}
