package dev.hivens.news.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsState
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.command
import dev.hivens.services.HostApi
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.system.api.SystemKeys
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.io.File
import kotlin.test.Test

/** The rail in each state a channel can be in, drawn to `build/render` for the eye: what opens, what is text, what failed. */
@OptIn(HostApi::class)
@Tag("integration")
class NewsFeedRenderTest {

    // A host that opens links, so a row that opens somewhere draws as one.
    private val commands = CommandRegistry().apply { register(SystemKeys.OpenUrl, command { _: String -> }) }

    private val russian = I18nEngine(null, "ru").apply { take(NewsFeedModule.ID, NewsFeedModule.strings) }.current.value

    private val titles = listOf(
        "Обновление сервера до 1.21.1", "Ивент на выходных: постройка города",
        "Технические работы в ночь на среду", "Правила обновлены, читайте внимательно",
    )

    private val dated = titles.mapIndexed { i, title -> NewsItem("$i", title, 1787227200L - i * 86_400L, url = "https://example.invalid/$i") }

    private val site = NewsChannel("site", "test", "Новости SmartyCraft", items = dated, state = NewsState.Ready)
    private val pool = NewsChannel("pool", "test", "Невероятные факты", items = titles.map { NewsItem(it, it) }, state = NewsState.Ready)

    @OptIn(ExperimentalComposeUiApi::class)
    private fun sheet(name: String, channel: NewsChannel, dark: Boolean = true, maxItems: Int = 4) {
        val scene = TestScene(640, 600, density = Density(2f)) {
            CompositionLocalProvider(LocalCommandRegistry provides commands, LocalTranslator provides russian) {
                NxThemed(Themes.default, dark = dark) {
                    Box(Modifier.fillMaxSize().background(NxColor.page).padding(8.dp)) {
                        CompactNewsFeed(channel, ask = {}, channels = listOf(site, pool), maxItems = maxItems)
                    }
                }
            }
        }
        var t = 0L
        repeat(30) {
            scene.render(t).close()
            t += FRAME_NANOS
        }
        val image = scene.render(t)
        File("build/render").mkdirs()
        image.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File("build/render/news-$name.png").writeBytes(it) }
        scene.close()
    }

    @Test
    fun states() {
        listOf(true, false).forEach { dark ->
            val suffix = if (dark) "dark" else "light"
            sheet("opens-$suffix", site, dark)
            sheet("text-$suffix", pool, dark)
        }
        sheet("loading", site.copy(items = emptyList(), state = NewsState.Loading))
        sheet("failed", site.copy(items = emptyList(), state = NewsState.Failed))
        sheet("failed-page", site.copy(state = NewsState.Failed, hasMore = true), maxItems = 0)
        sheet("no-address", pool.copy(items = emptyList(), state = NewsState.Unread, address = ""))
    }
}
