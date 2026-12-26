package dev.hivens.ui.host.previews

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.ui.platform.LocalDensity
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The gallery's pictures come one to a frame, so the interface is drawn between them. */
@Tag("integration")
class PreviewPaceTest {

    private class Tile(name: String) : WidgetDescriptor {
        override val kind = WidgetKind("test.$name")
        override val displayName = name
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) = Unit
    }

    @Test
    fun `a picture waits for a frame, and one no longer asked for is never drawn`(): Unit = runBlocking {
        var host: OffscreenPreviewHost? = null
        val scene = TestScene(100, 100) { host = OffscreenPreviewHost(currentCompositionLocalContext, LocalDensity.current) }
        try {
            scene.render().close()
            val gallery = checkNotNull(host)
            val before = PreviewDiagnostics.drawn
            fun drawn() = PreviewDiagnostics.drawn - before
            suspend fun until(holds: () -> Boolean) = withTimeout(20.seconds) { while (!holds()) delay(1.milliseconds) }
            val clock = BroadcastFrameClock()
            val tiles = listOf("a", "b", "c").map { name -> launch(clock) { Tile(name).let { gallery.draw(it.kind, it) } } }

            until { clock.hasAwaiters }
            assertEquals(0, drawn())
            clock.sendFrame(1L)
            until { drawn() == 1 && clock.hasAwaiters }
            tiles[2].cancelAndJoin()
            clock.sendFrame(2L)
            tiles.forEach { it.join() }
            assertEquals(2, drawn())
            gallery.close()
        } finally {
            scene.close()
        }
    }
}
