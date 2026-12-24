package dev.hivens.home.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsKeys
import dev.hivens.news.api.NewsRequest
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.ViewportSpec
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag

/** The news on a page that scrolls and is lower than a card, as a phone held sideways has it. */
@Tag("integration")
@OptIn(HostApi::class)
class BandInALowWindowTest {

    private val name = CompositionName("test")
    private val root = NodeRoot.Layout(ConfigId("only"), LayoutId("main"))

    private fun page(kind: String): Document {
        val content = SlotContent(listOf(WidgetInstance(WidgetKind(kind), kind)), viewport = ViewportSpec.ScrollDown)
        return Document(start = name, compositions = mapOf(name to Composition(start = root.config, configs = mapOf(root.config to Config(layouts = listOf(ConfigLayout(root.layout, content)))))))
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    @Test
    fun `a news card says what it says in a window lower than itself`() {
        val entry = NewsItem("1", "A pack with a new build", dateEpochSeconds = 1_700_000_000, text = "What the build changes")
        val sources = SourceRegistry().apply {
            register(NewsKeys.Channels, flowSource(MutableStateFlow(listOf(NewsChannel("x", "test", "Channel", items = listOf(entry))))))
            register(PackKeys.Library, flowSource(MutableStateFlow<List<PackView>?>(emptyList())))
        }
        val commands = CommandRegistry().apply {
            register(NewsKeys.Ask, command<NewsRequest> { })
            registerFactory(PagesKeys.Show) { command<Show> { } }
        }
        val level = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window).child(ScopeLevel.Composition)
        val scene = TestScene(780, 330) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(
                    LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides level,
                    LocalWidgetRegistry provides homePageWidgets, LocalDocument provides page("home.news"),
                ) { SlotRenderer(NodePath(name, root), Modifier.fillMaxSize()) }
            }
        }
        try {
            scene.settle(20)
            val heights = scene.semantics { owners ->
                owners.flatMap { it.rootSemanticsNode.all() }.flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to node.size.height } }.toMap()
            }
            for (text in listOf(entry.title, entry.text!!)) assertTrue(assertNotNull(heights[text], "$text is not drawn: $heights") >= 16, "$text is squeezed: $heights")
            assertTrue(heights.entries.single { "Channel" in it.key }.value >= 14, "the line at the foot is squeezed: $heights")
        } finally {
            scene.close()
            level.close()
        }
    }
}
