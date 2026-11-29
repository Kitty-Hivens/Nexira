package hivens.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import hivens.ui.STANDING_ROOT
import hivens.ui.documentOf
import hivens.ui.onEventThread
import hivens.ui.settle
import hivens.ui.widgets.ChildLevel
import hivens.ui.widgets.KoinLevelServicesHost
import hivens.widget.api.Arrangement
import hivens.widget.api.CompositionKeys
import hivens.widget.api.LocalArranging
import hivens.widget.api.LocalDocument
import hivens.widget.api.LocalScope
import hivens.widget.api.LocalWidgetCommandRegistry
import hivens.widget.api.LocalWidgetDataRegistry
import hivens.widget.api.LocalWidgetDecorator
import hivens.widget.api.LocalWidgetRegistry
import hivens.widget.api.PublishSource
import hivens.widget.api.SlotRenderer
import hivens.widget.api.WidgetCommandRegistry
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.WidgetDecorator
import hivens.widget.api.WidgetDescriptor
import hivens.widget.api.WidgetRegistry
import hivens.widget.api.WidgetScope
import hivens.widget.model.ScopeLevel
import hivens.widget.model.WidgetInstance
import hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Whoever arranges a composition reaches every slot of it by publishing an [Arrangement] on its level, with nothing
 * wrapped around the composition: its roots are drawn with it while it stands, with what the host provides once it goes,
 * and nothing drawn is made again for either.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ArrangementTest {

    private val data = WidgetDataRegistry().apply { declare(CompositionKeys.Arrangement) }
    private val commands = WidgetCommandRegistry()
    private val app: WidgetScope = koinApplication {
        modules(module { single { WidgetScope.app(data, KoinLevelServicesHost.app(this), Dispatchers.Unconfined, commands) } })
    }.koin.get()

    /** What a widget saw as it was drawn, and how often its remembered state was made. */
    private class Seen {
        val arranging = ArrayList<Boolean>()
        var made = 0
        val wrappedBy = ArrayList<String>()
    }

    private class Block(private val seen: Seen) : WidgetDescriptor {
        override val kind = WidgetKind("test.block")
        override val displayName = "Block"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            remember { seen.made++ }
            seen.arranging += LocalArranging.current
            Box(Modifier.size(20.dp))
        }
    }

    private fun wrapping(name: String, seen: Seen): WidgetDecorator = { _, _, _, _, content ->
        seen.wrappedBy += name
        content()
    }

    /** Draws a document of one block, arranged while [arranging] holds, and runs [between] on the settled scene. */
    private fun draw(arranging: MutableState<Boolean>, seen: Seen, between: (ImageComposeScene) -> Unit) = onEventThread {
        val block = Block(seen)
        val registry = object : WidgetRegistry {
            override fun all() = mapOf(block.kind to block)
            override fun get(kind: WidgetKind) = block.takeIf { it.kind == kind }
        }
        val document = documentOf(WidgetInstance(kind = block.kind, instanceId = "b"))
        val host = wrapping("host", seen)
        val arrangement = Arrangement(widget = wrapping("editor", seen))
        val scene = ImageComposeScene(100, 100, density = Density(1f)) {
            CompositionLocalProvider(
                LocalWidgetDataRegistry provides data,
                LocalWidgetCommandRegistry provides commands,
                LocalScope provides app,
                LocalWidgetRegistry provides registry,
                LocalDocument provides document,
                LocalWidgetDecorator provides host,
            ) {
                ChildLevel(ScopeLevel.Composition) {
                    if (arranging.value) PublishSource(CompositionKeys.Arrangement, arrangement)
                    SlotRenderer(STANDING_ROOT)
                }
            }
        }
        try {
            scene.settle(6)
            between(scene)
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.flip(state: MutableState<Boolean>, to: Boolean) {
        state.value = to
        Snapshot.sendApplyNotifications()
        settle(6)
    }

    @Test
    fun `nobody arranging leaves the host's decorator and says so`() {
        val seen = Seen()
        draw(mutableStateOf(false), seen) { }
        assertEquals(listOf("host"), seen.wrappedBy.distinct())
        assertTrue(seen.arranging.none { it }, "nothing published, nobody arranges")
    }

    @Test
    fun `an arrangement on the level reaches the slot and goes with its publisher`() {
        val seen = Seen()
        val arranging = mutableStateOf(false)
        draw(arranging, seen) { scene ->
            scene.flip(arranging, true)
            assertEquals("editor", seen.wrappedBy.last(), "the published decorator wraps the widget")
            assertEquals(true, seen.arranging.last(), "and the widget reads that somebody arranges")
            scene.flip(arranging, false)
            assertEquals("host", seen.wrappedBy.last(), "the host's comes back once the arrangement goes")
            assertEquals(false, seen.arranging.last())
        }
    }

    @Test
    fun `starting and stopping to arrange makes nothing drawn again`() {
        val seen = Seen()
        val arranging = mutableStateOf(false)
        draw(arranging, seen) { scene ->
            scene.flip(arranging, true)
            scene.flip(arranging, false)
            scene.flip(arranging, true)
        }
        assertEquals(1, seen.made, "the widget kept what it remembered through every change of decorator")
    }
}
