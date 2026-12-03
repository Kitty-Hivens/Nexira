package dev.hivens.layout.containers

import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The layout containers as the application carries them: compiled in, and brought in by a document that names [ID].
 * They bring the widgets `container.fill`, `container.group`, `container.tabs` and `home.new.spacer`.
 */
object LayoutContainersModule : CompiledModule {
    const val ID: String = "nexira.layout.containers"

    override val id: String = ID
    override val name: String = "layout.containers.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LayoutContainersModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = emptyMap()

    // The words by the language module, and the kit the tabs are drawn with reads the look's axes, and the containers
    // lay out without either.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = layoutContainersWidgets
}
