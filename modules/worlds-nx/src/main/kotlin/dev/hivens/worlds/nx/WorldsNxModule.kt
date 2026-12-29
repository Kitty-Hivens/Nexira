package dev.hivens.worlds.nx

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
import dev.hivens.packs.api.PacksApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.worlds.nx.generated.WorldsNxWidgetRegistry

/** The worlds and the servers of one pack, drawn with the kit. It reads the worlds API, whatever module answers it. */
object WorldsNxModule : CompiledModule {
    const val ID: String = "nexira.worlds.nx"

    override val id: String = ID
    override val name: String = "worlds.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(WorldsNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(
        WorldsApi.ID to WorldsApi.VERSION,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The packs, whose game a tile starts, the words by the language module, and the axes of the look the kit reads. It
    // draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(WorldsNxWidgetRegistry))
}
