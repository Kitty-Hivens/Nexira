package dev.hivens.settings.page

import dev.hivens.update.api.UpdateApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.system.api.SystemApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.sound.api.SoundApi as ClipsApi
import dev.hivens.diagnostics.api.DiagnosticsApi
import dev.hivens.news.api.NewsApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.widget.model.WidgetKind

/**
 * The launcher's settings as the application carries it: compiled in. It
 * contributes the screen to the pages, brings the widget `screen.settings` that draws it with its sections, makes what
 * the page is made from ([SettingsPageKeys]), and answers the settings page's API.
 */
object SettingsPageModule : CompiledModule {
    const val ID: String = SettingsPageApi.ID

    override val id: String = ID
    override val name: String = "settings.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SettingsPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(SettingsPageApi.ID to SettingsPageApi.VERSION)

    // The pages it is one of, the parts it shares with the pages of packs, and who the application is.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        PagesApi.ID to PagesApi.VERSION,
        AppInformationApi.ID to AppInformationApi.VERSION,
    )

    // The pages it leads to, the console's settings, the language, the addresses of the news, how the packs update, whether a game runs and what one is launched with, the styles of a pack's page, the interface's sounds, the bundle a report is sent with, what the host can do and the look of the kit, read
    // where they are answered.
    override val uses: Map<String, ApiVersion> = mapOf(
        AboutPageApi.ID to AboutPageApi.VERSION,
        BackgroundPageApi.ID to BackgroundPageApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        UpdateApi.ID to UpdateApi.VERSION,
        NewsApi.ID to NewsApi.VERSION,
        DiagnosticsApi.ID to DiagnosticsApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        ClipsApi.ID to ClipsApi.VERSION,
        SoundApi.ID to SoundApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    // What another module lets be adjusted of its own.
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(SettingsSectionContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(
        SettingsPageKeys,
        // Over the page: a person opens settings, changes what they came for and closes them where they were.
        SettingsPage.Screen.value.let { id -> ScreenContribution(id, "screen.$id", WidgetKind("screen.$id"), presentation = ScreenPresentation.Overlay) },
        widgetsOf(settingsPageWidgets),
    )
}
