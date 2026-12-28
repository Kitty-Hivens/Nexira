package dev.hivens.title.bar

import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.system.api.SystemApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.rails.api.RailsApi
import dev.hivens.title.bar.generated.TitleBarWidgetRegistry
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf

/** The title bar as the application carries it: compiled in. It brings the widget `appshell.region.top`. */
object TitleBarModule : CompiledModule {
    const val ID: String = "nexira.title.bar"

    override val id: String = ID
    override val name: String = "title.bar.name"
    override val strings: ModuleStrings = ModuleStrings.resources(TitleBarModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The application's mark, the right rail it brings up where that lies over the content, its strings and the axes of the look. It draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppInformationApi.ID to AppInformationApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        RailsApi.ID to RailsApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(TitleBarWidgetRegistry))
}
