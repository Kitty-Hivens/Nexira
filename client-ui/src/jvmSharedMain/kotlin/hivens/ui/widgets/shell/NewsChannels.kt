package hivens.ui.widgets.shell

import hivens.core.api.interfaces.INewsFeed
import hivens.launcher.news.CuratedNewsFeed
import hivens.launcher.news.SyndicationNewsFeed

/**
 * The news the launcher can show, each channel its own feed, and the address upstream's pictures are resolved
 * against. Each feed is held by its own type: one more [INewsFeed] beside upstream's would make "the news feed"
 * ambiguous wherever it is asked for.
 */
class NewsChannels(
    val upstream: INewsFeed,
    val curated: CuratedNewsFeed,
    val custom: SyndicationNewsFeed,
    val baseUrl: String,
) {
    /** The feed of [channel]. */
    fun of(channel: NewsChannelKind): INewsFeed = when (channel) {
        NewsChannelKind.Upstream -> upstream
        NewsChannelKind.Curated  -> curated
        NewsChannelKind.Custom   -> custom
    }
}
