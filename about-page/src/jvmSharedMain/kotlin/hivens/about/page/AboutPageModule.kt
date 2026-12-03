package hivens.about.page

import hivens.about.page.api.AboutPage
import hivens.about.page.api.AboutPageApi
import hivens.history.api.HistoryApi
import hivens.i18n.api.I18nApi
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.system.api.SystemApi
import hivens.update.api.UpdateApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * The page about the launcher as the application carries it: compiled in, and brought in by a document that names
 * [ID]. It contributes the screen to the pages, brings the widget `screen.about` that draws it with the cards that
 * read only public keys, and answers the about page's API.
 */
object AboutPageModule : CompiledModule {
    const val ID: String = AboutPageApi.ID

    override val id: String = ID
    override val name: String = "about.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(AboutPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(AboutPageApi.ID to AboutPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(AboutPageApi.ID to setOf(AboutPageApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)

    // The way back, the machine's facts and the launcher's update are read where they are answered, and the words and
    // the look of the kit where they are brought in. The page draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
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
    override val contributions: List<ModuleContribution> = listOf(screenOf(AboutPage.Screen.value))
    override val widgets: WidgetRegistry get() = aboutPageWidgets

    /** The screen [id] as the pages show it, named by `screen.<id>` in this module's words and drawn by `screen.<id>`. */
    private fun screenOf(id: String) = ScreenContribution(id, "screen.$id", WidgetKind("screen.$id"))
}
