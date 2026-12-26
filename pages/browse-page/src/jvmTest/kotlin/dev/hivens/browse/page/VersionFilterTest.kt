package dev.hivens.browse.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.BrowseView
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The game versions of the filter rail, which with the snapshots are hundreds. */
@Tag("integration")
@OptIn(HostApi::class)
class VersionFilterTest {

    private val versions = List(600) { "1.$it" }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    @Test
    fun `opening the versions makes the rows in view and not all of them`() {
        val sources = SourceRegistry().apply {
            register(CatalogueKeys.Tags, flowSource(MutableStateFlow<CatalogueTags?>(CatalogueTags(gameVersions = versions.map { GameVersionTag(it, GameVersionTag.RELEASE) }))))
            registerFactory(CatalogueKeys.Browse) { flowSource(MutableStateFlow(BrowseView(kind = ProjectKind.Mod))) }
        }
        val commands = CommandRegistry()
        val level = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window)
        val scene = TestScene(300, 600) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides level) {
                    // As the rail holds it, which scrolls itself.
                    Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
                        BrowseVersionFilterWidget(WidgetInstance(WidgetKind("browse.filter.version"), "versions"))
                    }
                }
            }
        }
        try {
            var time = 0L
            fun frames(count: Int) = repeat(count) {
                time += FRAME_NANOS
                scene.render(time).close()
            }
            fun drawn(): Set<String> = scene.semantics { owners ->
                owners.flatMap { it.unmergedRootSemanticsNode.all() }.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.mapTo(HashSet()) { it.text }
            }.intersect(versions.toSet())

            frames(4)
            assertEquals(emptySet(), drawn(), "the block starts folded")
            val header = Offset(100f, 22f)
            for (event in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(event, header)
                frames(1)
            }
            frames(40)
            assertTrue(versions.first() in drawn(), "the block did not open: ${drawn()}")
            assertTrue(drawn().size < 40, "${drawn().size} rows were made")
        } finally {
            scene.close()
            level.close()
        }
    }
}
