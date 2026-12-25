package dev.hivens.news.feed

import dev.hivens.system.api.SystemApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.news.api.NewsApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The news feed drawn with the kit, as the application carries it: compiled in. It brings the widget `appshell.rightrail.compactnews`, the rows of a news channel for a rail, read from the news
 * API whatever answers it.
 */
object NewsFeedModule : CompiledModule {
    const val ID: String = "nexira.news.feed"

    override val id: String = ID
    override val name: String = "news.feed.name"
    override val strings: ModuleStrings = ModuleStrings.resources(NewsFeedModule::class.java, ID)

    // The channels it lists are the news API's.
    override val requires: Map<String, ApiVersion> = mapOf(
        NewsApi.ID to NewsApi.VERSION,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The words by the language module, the pages an entry about a pack leads to and the look the kit reads, each read
    // where it is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(newsFeedWidgets))
}
