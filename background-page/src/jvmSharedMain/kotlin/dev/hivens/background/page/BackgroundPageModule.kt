package dev.hivens.background.page

import dev.hivens.background.api.BackgroundApi
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The appearance page as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * contributes the screen to the pages, brings the widget `screen.background` that draws it with the wallpaper's
 * controls, and answers the background page's API. What the modules' screen effects let a person adjust is the host's,
 * drawn in the page's `effects` slot.
 */
object BackgroundPageModule : CompiledModule {
    const val ID: String = BackgroundPageApi.ID

    override val id: String = ID
    override val name: String = "background.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(BackgroundPageApi.ID to BackgroundPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(BackgroundPageApi.ID to setOf(BackgroundPageApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)

    // The wallpaper and the way back are read where they are answered, and the words and the look of the kit where
    // they are brought in. The page draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        BackgroundApi.ID to BackgroundApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        BackgroundPage.Screen.value.let { id -> ScreenContribution(id, "screen.$id", WidgetKind("screen.$id")) },
    )
    override val widgets: WidgetRegistry get() = backgroundPageWidgets
}
