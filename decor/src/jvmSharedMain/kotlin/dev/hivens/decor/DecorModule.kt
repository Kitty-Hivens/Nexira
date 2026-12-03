package dev.hivens.decor

import dev.hivens.look.manager.api.LookApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The decor as the application carries it: compiled in, and brought in by a document that names [ID]. It brings the
 * widget `decor.particles`.
 */
object DecorModule : CompiledModule {
    const val ID: String = "nexira.decor"

    override val id: String = ID
    override val name: String = "decor.name"
    override val strings: ModuleStrings = ModuleStrings.resources(DecorModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = emptyMap()

    // The kit the field is drawn with reads the look's axes, and it is drawn without one.
    override val uses: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = decorWidgets
}
