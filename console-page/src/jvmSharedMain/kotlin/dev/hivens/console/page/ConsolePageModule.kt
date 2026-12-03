package dev.hivens.console.page

import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The console page as the application carries it: compiled in, and brought in by a document that names [ID]. It brings
 * the widget `screen.console`, the console's own config, and [ConsoleContent], which a pack's page shows its game's
 * output in.
 */
object ConsolePageModule : CompiledModule {
    const val ID: String = "nexira.console.page"

    override val id: String = ID
    override val name: String = "console.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ConsolePageModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(ConsoleApi.ID to ConsoleApi.VERSION)

    // The words by the language module, and the kit it is drawn with reads the look's axes, and the console runs
    // without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = consolePageWidgets
}
