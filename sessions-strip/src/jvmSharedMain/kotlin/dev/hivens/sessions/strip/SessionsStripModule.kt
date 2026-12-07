package dev.hivens.sessions.strip

import dev.hivens.ui.nx.NxUi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.sessions.api.SessionsApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The running games' strip as the application carries it: compiled in, and brought in by a document that names [ID].
 * It brings the widget `appshell.topbar.sessions`.
 */
object SessionsStripModule : CompiledModule {
    const val ID: String = "nexira.sessions.strip"

    override val id: String = ID
    override val name: String = "sessions.strip.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SessionsStripModule::class.java, ID)

    // The games running are what it draws, read as an app source that has to be there.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,SessionsApi.ID to SessionsApi.VERSION)

    // A stop and the console are commands it fires where they are answered, and the words and the look are drawn
    // without their modules too.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(sessionsStripWidgets))
}
