package hivens.news.feed

import hivens.i18n.api.I18nApi
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.net.api.NetApi
import hivens.news.api.NewsApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion

/**
 * The news feed drawn with the kit, as the application carries it: compiled in, and brought in by a document that names
 * [ID]. It brings the widget `appshell.rightrail.compactnews`, the rows of a news channel for a rail, read from the news
 * API whatever answers it, and asked for again once the network lets a certificate through.
 */
object NewsFeedModule : CompiledModule {
    const val ID: String = "nexira.news.feed"

    override val id: String = ID
    override val name: String = "news.feed.name"
    override val strings: ModuleStrings = ModuleStrings.resources(NewsFeedModule::class.java, ID)

    // The channels it lists are the news API's, and the network's says whether a certificate was let through.
    override val requires: Map<String, ApiVersion> = mapOf(NewsApi.ID to NewsApi.VERSION, NetApi.ID to NetApi.VERSION)

    // The words by the language module and the look the kit reads, each read where it is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = newsFeedWidgets
}
