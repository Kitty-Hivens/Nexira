package hivens.settings.page

import hivens.about.page.api.AboutPageApi
import hivens.background.page.api.BackgroundPageApi
import hivens.console.api.ConsoleApi
import hivens.core.api.HostApis
import hivens.i18n.api.I18nApi
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.settings.page.api.SettingsPage
import hivens.settings.page.api.SettingsPageApi
import hivens.system.api.SystemApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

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
