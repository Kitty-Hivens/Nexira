package dev.hivens.input.bindings

import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The input bindings as the application carries them: compiled in, and brought in by a document that names [ID]. They
 * bring the widget `input.bindings`, which reads the window's input through the kernel's own key.
 */
object InputBindingsModule : CompiledModule {
    const val ID: String = "nexira.input.bindings"

    override val id: String = ID
    override val name: String = "input.bindings.name"
    override val strings: ModuleStrings = ModuleStrings.resources(InputBindingsModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = emptyMap()
    override val uses: Map<String, ApiVersion> = emptyMap()
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = inputBindingsWidgets
}
