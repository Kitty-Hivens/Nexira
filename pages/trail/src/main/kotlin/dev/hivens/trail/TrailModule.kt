package dev.hivens.trail

import dev.hivens.history.api.HistoryApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.pages.api.PagesApi
import dev.hivens.trail.generated.TrailWidgetRegistry
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf

/** The trail of pages as the application carries it: compiled in. It brings the widget `appshell.topbar.breadcrumb`. */
object TrailModule : CompiledModule {
    const val ID: String = "nexira.trail"

    override val id: String = ID
    override val name: String = "trail.name"
    override val strings: ModuleStrings = ModuleStrings.resources(TrailModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(HistoryApi.ID to HistoryApi.VERSION, NxUi.ID to NxUi.VERSION)

    // What each screen is called, its strings and the axes of the look.
    override val uses: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(TrailWidgetRegistry))
}
