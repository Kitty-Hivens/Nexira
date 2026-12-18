package dev.hivens.about.page

import dev.hivens.ui.nx.NxUi
import dev.hivens.about.page.api.AboutPage
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.app.notices.api.AppNoticesApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.system.api.SystemApi
import dev.hivens.update.api.UpdateApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The page about the launcher as the application carries it: compiled in, and brought in by a document that names
 * [ID]. It contributes the screen to the pages, brings the widget `screen.about` that draws it with the sheet and the
 * cards that read only public keys, and answers the about page's API.
 */
object AboutPageModule : CompiledModule {
    const val ID: String = AboutPageApi.ID

    override val id: String = ID
    override val name: String = "about.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(AboutPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(AboutPageApi.ID to AboutPageApi.VERSION)

    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,PagesApi.ID to PagesApi.VERSION)

    // The way back, the machine's facts, the launcher's identity, what it ships from others and its update are read where they are answered, and the
    // words and the look of the kit where they are brought in. The page draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppInformationApi.ID to AppInformationApi.VERSION,
        AppNoticesApi.ID to AppNoticesApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        UpdateApi.ID to UpdateApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(screenOf(AboutPage.Screen.value), widgetsOf(aboutPageWidgets))

    /** The screen [id] as the pages show it, named by `screen.<id>` in this module's words and drawn by `screen.<id>`. */
    private fun screenOf(id: String) = ScreenContribution(id, "screen.$id", WidgetKind("screen.$id"))
}
