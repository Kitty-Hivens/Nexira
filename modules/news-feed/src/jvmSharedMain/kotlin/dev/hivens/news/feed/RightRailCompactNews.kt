package dev.hivens.news.feed

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberWidgetState
import dev.hivens.widget.model.PropHidden
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

/**
 * Which of the two images upstream publishes for an entry the rows fetch.
 * Thumbnail is what a 38dp row needs and several times less to download; Full
 * is the size the site shows on its own page, for a display scaled far enough
 * up that the small one would be stretched.
 */
@Serializable
enum class NewsImageSource { Thumbnail, Full }

@Serializable
data class CompactNewsProps(
    // 0 = show the whole feed; > 0 caps it (after the title filter). The default is a
    // handful rather than everything: the feed pages in the whole archive as the
    // reader reaches the end of it, so "all" fills the rail with years of entries and
    // keeps fetching pages nobody asked for.
    @PropLabel("widget.appshell.rightrail.compactnews.maxItems") @PropRange(0.0, 50.0)
    val maxItems: Int = 4,
    @PropLabel("widget.appshell.rightrail.compactnews.showTitle") val showTitle: Boolean = true,
    @PropLabel("widget.appshell.rightrail.compactnews.imageSource")
    val imageSource: NewsImageSource = NewsImageSource.Thumbnail,
    // The channel an arrangement starts on, by its id. A person picks theirs on the widget, whose list has every channel
    // there is, which the editor's form cannot know.
    @PropHidden
    val channel: String = "",
)

/** The channel the person picked on this widget, empty while they picked none. */
@Serializable
data class CompactNewsState(val channel: String = "")

@Widget(
    id = "appshell.rightrail.compactnews",
    displayName = "widget.appshell.rightrail.compactnews",
    propsClass = CompactNewsProps::class,
    needs = [NewsKeys.CHANNELS_ID, NewsKeys.ASK_ID],
)
@Composable
fun RightRailCompactNews(instance: WidgetInstance) {
    val channels = rememberScopedSource(NewsKeys.Channels).valueOrNull() ?: return
    val ask = rememberScopedCommand(NewsKeys.Ask) ?: return
    val props = instance.rememberProps<CompactNewsProps>()
    var state by instance.rememberWidgetState { CompactNewsState() }
    CompactNewsFeed(
        channel     = channels.shown(state.channel, props.channel),
        channels    = channels,
        onPick      = { state = CompactNewsState(it.id) },
        ask         = ask,
        maxItems    = props.maxItems,
        showTitle   = props.showTitle,
        imageSource = props.imageSource,
        modifier    = Modifier.fillMaxSize(),
    )
}

/** The channel of the first of [wanted] that is there, or the first there is. Null where no module brings one. */
internal fun List<NewsChannel>.shown(vararg wanted: String): NewsChannel? =
    wanted.firstNotNullOfOrNull { id -> firstOrNull { it.id == (Former[id] ?: id) } } ?: firstOrNull()

/** What an arrangement saved before the channels were modules calls them. */
private val Former = mapOf("Upstream" to "smartycraft", "Curated" to "curated", "Custom" to "syndication")
