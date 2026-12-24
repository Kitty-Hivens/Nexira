package dev.hivens.rails

import dev.hivens.system.api.SystemApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.history.api.HistoryKeys
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.PagesKeys
import dev.hivens.rails.api.RailEntry
import dev.hivens.rails.api.RailSelection
import dev.hivens.rails.api.RailsApi
import dev.hivens.rails.api.RailsKeys
import dev.hivens.rails.api.RightRail
import dev.hivens.rails.generated.RailsWidgetRegistry
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The rails as the application carries them: compiled in. They bring the regions a composition is arranged in and the entries of a rail. */
object RailsModule : CompiledModule {
    override val id: String = RailsApi.ID
    override val name: String = "rails.name"
    override val strings: ModuleStrings = ModuleStrings.resources(RailsModule::class.java, RailsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(RailsApi.ID to RailsApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION, UiLayersApi.ID to UiLayersApi.VERSION)

    // The screens the entries open and the way the person went, the console and the sign-out two of them offer, and the
    // axes of the look. A rail draws what is there.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(RailsKeysContribution, widgetsOf(RailsWidgetRegistry))
}

/** The keys of [RailsKeys]: the entries told and the section they make, and what the rails publish while they are drawn. */
internal object RailsKeysContribution : KeyContribution {
    override val id: String = "rails.keys"
    override val label: String = "Rails"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.Composition) { EntryPages() }
        keys.command(RailsKeys.Entry) { composition -> command(composition.services.get<EntryPages>()::tell) }
        keys.source(RailsKeys.Section, sample = { null }) { composition ->
            val shown: StateFlow<HistoryEntry?> = composition.find(PagesKeys.Shown)?.state ?: MutableStateFlow(null)
            // With nothing keeping a history the way the person went is the page shown.
            val way: Flow<List<HistoryEntry>> = composition.find(HistoryKeys.History)?.state?.map { it.entries } ?: shown.map(::listOfNotNull)
            val section = combine(composition.services.get<EntryPages>().pages, way) { pages, entries -> sectionOf(pages.values, entries) }
            flowSource(section.stateIn(composition.coroutineScope, SharingStarted.Eagerly, null))
        }
        keys.owned(RailsKeys.Selection) { RailSelection() }
        keys.owned(RailsKeys.Right) { RightRail(open = true, over = false) }
        keys.owned(RailsKeys.ToggleRight)
    }
}

/** The pages the entries of a composition open, by the entry. */
internal class EntryPages {
    val pages = MutableStateFlow<Map<String, String>>(emptyMap())

    fun tell(entry: RailEntry) = pages.update { now -> entry.page?.let { now + (entry.id to it) } ?: (now - entry.id) }
}

/** The last page of [way] one of [pages] is, or null where none is. */
internal fun sectionOf(pages: Collection<String>, way: List<HistoryEntry>): String? = way.lastOrNull { it.page in pages }?.page
