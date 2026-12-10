package dev.hivens.input.bindings

import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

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
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(inputBindingsWidgets))
}
