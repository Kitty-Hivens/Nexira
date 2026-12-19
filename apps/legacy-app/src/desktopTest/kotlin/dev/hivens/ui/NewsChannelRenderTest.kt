package dev.hivens.ui

import dev.hivens.ui.host.HostGraph
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsPolicy
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsPage
import dev.hivens.launcher.network.UpstreamSite
import dev.hivens.launcher.news.CuratedNewsFeed
import dev.hivens.ui.news.EngineNewsFeed
import dev.hivens.themes.Themes
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.news.feed.CompactNewsFeed
import dev.hivens.news.feed.NewsFeedModule
import dev.hivens.ui.theme.NxThemed
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.command
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import dev.hivens.ui.theme.NxColor
import org.junit.jupiter.api.Tag

/**
 * The two news channels side by side, because the difference between them is
 * entirely visual policy: one channel's rows open at their source and the other's
 * are text.
 *
 * A rail that still drew the click affordance on an inert row would pass every
 * unit test in the tree and be wrong in the one way that matters -- the reader
 * would keep clicking a row that does nothing.
 */
@Tag("integration")
class NewsChannelRenderTest {

    private val services = testGraph { graph ->
        single { upstream }
    }

    /** Any upstream will do here: what is under test is how a row is drawn, not where it came from. */
    private val upstream = UpstreamSite(baseUrl = "https://example.invalid", certificateHost = "example.invalid")

    @AfterTest fun tearDown() = services.close()

    // A host that opens links, so a row that opens at its source draws as one.
    private val commands = CommandRegistry().apply { register(SystemKeys.OpenUrl, command { _: String -> }) }

    private val entries = listOf(
        NewsItem(id = 1, title = "Обновление сервера до 1.21.1", dateEpochSeconds = 1787227200L),
        NewsItem(id = 2, title = "Ивент на выходных: постройка города", dateEpochSeconds = 1787140800L),
        NewsItem(id = 3, title = "Технические работы в ночь на среду", dateEpochSeconds = 1787054400L),
        NewsItem(id = 4, title = "Правила обновлены, читайте внимательно", dateEpochSeconds = 1786968000L),
    )

    private class FakeFeed(
        private val items: List<NewsItem>,
        override val policy: NewsPolicy,
    ) : NewsFeed {
        override suspend fun page(page: Int, forceRefresh: Boolean): NewsPage =
            if (page > 1) NewsPage(page = page, totalPages = 1)
            else NewsPage(items = items, page = 1, totalPages = 1)
    }

    // The feed's own words in Russian, as the language module serves them.
    private val russian = I18nEngine(null, "ru").apply { take(NewsFeedModule.ID, NewsFeedModule.strings) }.current.value

    // On the event thread: the rail subscribes a snapshotFlow (see onEventThread).
    private fun sheet(name: String, dark: Boolean, body: @Composable () -> Unit) = onEventThread { drawSheet(name, dark, body) }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun drawSheet(name: String, dark: Boolean, body: @Composable () -> Unit) {
        val d = 2f
        val scene = ImageComposeScene((320 * d).toInt(), (300 * d).toInt(), density = Density(d)) {
            HostGraph(services) {
              CompositionLocalProvider(LocalCommandRegistry provides commands) {
                CompositionLocalProvider(LocalTranslator provides russian) {
                    NxThemed(Themes.default, dark = dark) {
                        Box(
                            Modifier.fillMaxSize().background(NxColor.page).padding(8.dp),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            Box(Modifier.width(300.dp)) { body() }
                        }
                    }
                }
              }
            }
        }
        // The feed is fetched in an effect, so the first frame is the skeleton.
        val t = scene.settle(frames = 30)
        val img = scene.render(t)
        scene.close()
        File("build/render").mkdirs()
        img.encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
            File("build/render/news-$name.png").writeBytes(it)
        }
    }

    @Test
    fun channels() {
        for (dark in listOf(true, false)) {
            val suffix = if (dark) "dark" else "light"
            // The launcher's own feed: dated rows that open at the site.
            sheet("upstream-$suffix", dark) {
                CompactNewsFeed(baseUrl = upstream.baseUrl,
                    maxItems = 4,
                    feed = FakeFeed(entries, NewsPolicy()),
                )
            }
            // The alternate: the same entries as inert text, no arrow to click.
            sheet("alternate-$suffix", dark) {
                CompactNewsFeed(baseUrl = upstream.baseUrl,
                    maxItems = 4,
                    feed = FakeFeed(
                        entries,
                        NewsPolicy(opensSource = false, order = NewsOrder.Sample),
                    ),
                )
            }
        }
        // The curated pool, read from the bundled resource rather than a copy of it,
        // so the sheet shows what actually ships and a line too long for the row
        // shows up here instead of in the running launcher. An empty temp dir means
        // no on-disk override, so the jar's own pool is what loads.
        val emptyDir = createTempDirectory("curated-render")
        for (dark in listOf(true, false)) {
            sheet("curated-${if (dark) "dark" else "light"}", dark) {
                CompactNewsFeed(baseUrl = upstream.baseUrl, maxItems = 5, feed = EngineNewsFeed(CuratedNewsFeed(emptyDir)))
            }
        }

        // The alternate with no address: a sentence, and deliberately no retry.
        sheet("alternate-unconfigured", true) {
            CompactNewsFeed(baseUrl = upstream.baseUrl,
                maxItems = 4,
                feed = FakeFeed(emptyList(), NewsPolicy(opensSource = false)),
                unavailable = "Адрес ленты не задан",
            )
        }
    }
}
