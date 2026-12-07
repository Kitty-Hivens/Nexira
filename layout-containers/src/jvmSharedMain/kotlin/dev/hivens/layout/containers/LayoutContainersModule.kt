package dev.hivens.layout.containers

import dev.hivens.ui.nx.NxUi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The layout containers as the application carries them: compiled in, and brought in by a document that names [ID].
 * They bring the widgets `container.fill`, `container.group`, `container.tabs` and `home.new.spacer`.
 */
object LayoutContainersModule : CompiledModule {
    const val ID: String = "nexira.layout.containers"

    override val id: String = ID
    override val name: String = "layout.containers.name"
    override val strings: ModuleStrings = ModuleStrings.resources(LayoutContainersModule::class.java, ID)
    /** What it draws with, so a change to the components is a version it can be refused on. */
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The words by the language module, and the kit the tabs are drawn with reads the look's axes, and the containers
    // lay out without either.

    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(layoutContainersWidgets))
}
