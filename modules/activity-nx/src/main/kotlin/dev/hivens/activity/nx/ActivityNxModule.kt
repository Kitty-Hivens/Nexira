package dev.hivens.activity.nx

import dev.hivens.activity.api.ActivityApi
import dev.hivens.activity.nx.generated.ActivityNxWidgetRegistry
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf

/**
 * What the launcher is doing and what is selected, drawn with the kit: the object that floats over the window, and a
 * card that names the work under way. Both read the activity API, whatever module answers it.
 */
object ActivityNxModule : CompiledModule {
    const val ID: String = "nexira.activity.nx"

    override val id: String = ID
    override val name: String = "activity.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ActivityNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(
        ActivityApi.ID to ActivityApi.VERSION,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The words by the language module, and the axes of the look the kit reads. It draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(ActivityNxWidgetRegistry))
}
