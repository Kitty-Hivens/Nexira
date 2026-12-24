package dev.hivens.notices.nx

import dev.hivens.ui.nx.NxUi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.notices.api.NoticesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The notices drawn with the kit, as the application carries it: compiled in. It brings the stack of live notices over the window and the history of what was posted, both read from the
 * notices API, whatever module keeps the notices.
 */
object NoticesNxModule : CompiledModule {
    const val ID: String = "nexira.notices.nx"

    override val id: String = ID
    override val name: String = "notices.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(NoticesNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION, NoticesApi.ID to NoticesApi.VERSION)

    // The words by the language module, and the kit it is drawn with reads the look's axes, and the notices draw
    // without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        SoundApi.ID to SoundApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(NoticesNxKeys, widgetsOf(noticesNxWidgets))
}
