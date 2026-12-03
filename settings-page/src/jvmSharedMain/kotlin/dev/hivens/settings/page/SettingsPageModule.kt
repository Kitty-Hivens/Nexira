package dev.hivens.settings.page

import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.core.api.HostApis
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.system.api.SystemApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The launcher's settings as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * contributes the screen to the pages, brings the widget `screen.settings` that draws it with its sections, makes what
 * the page is made from ([SettingsPageKeys]), and answers the settings page's API.
 */
object SettingsPageModule : CompiledModule {
    const val ID: String = SettingsPageApi.ID

    override val id: String = ID
    override val name: String = "settings.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SettingsPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(SettingsPageApi.ID to SettingsPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(SettingsPageApi.ID to setOf(SettingsPageApi::class.java.name.substringBeforeLast('.')))

    // The launcher's settings and where it keeps its files, offered with the engine, and the certificates the person
    // let through, offered with the sign-in machinery.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        HostApis.ENGINE to ApiVersion(1, 0),
        HostApis.AUTH to ApiVersion(1, 0),
    )

    // The pages it leads to, the console's settings, the language, what the host can do and the look of the kit, read
    // where they are answered.
    override val uses: Map<String, ApiVersion> = mapOf(
        AboutPageApi.ID to AboutPageApi.VERSION,
        BackgroundPageApi.ID to BackgroundPageApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        SettingsPageKeys,
        SettingsPage.Screen.value.let { id -> ScreenContribution(id, "screen.$id", WidgetKind("screen.$id")) },
    )
    override val widgets: WidgetRegistry get() = settingsPageWidgets
}
