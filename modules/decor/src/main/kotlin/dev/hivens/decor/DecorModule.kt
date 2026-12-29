package dev.hivens.decor

import dev.hivens.decor.api.DecorApi
import dev.hivens.decor.api.ParticleContribution
import dev.hivens.decor.api.ScreenEffect
import dev.hivens.decor.generated.DecorWidgetRegistry
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf

/** The particles a person places and the effects the interface is drawn through, its own and those other modules bring. */
object DecorModule : CompiledModule {
    override val id: String = DecorApi.ID
    override val name: String = "decor.name"
    override val strings: ModuleStrings = ModuleStrings.resources(DecorModule::class.java, DecorApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(DecorApi.ID to DecorApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The kit reads the look's axes and draws without one.
    override val uses: Map<String, ApiVersion> = mapOf(
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
    )
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(ScreenEffect::class.java, ParticleContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(DecorKeys, widgetsOf(DecorWidgetRegistry), BroughtParticles)
}
