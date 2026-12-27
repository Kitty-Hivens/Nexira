package dev.hivens.pack.page.content

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import dev.hivens.toolkit.compose.TestScene
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Where a list of rows rests once the wheel is let go. A notch over this one is 20 pixels, less than half a row. */
@Tag("integration")
class SettleOnRowsTest {

    private val list = LazyListState()
    private var now = 0L

    private fun TestScene.frames(count: Int) = repeat(count) {
        render(now).close()
        now += 16_000_000L
        Thread.sleep(16)
    }

    private fun TestScene.notch(by: Float) {
        sendPointerEvent(PointerEventType.Scroll, Offset(100f, 200f), scrollDelta = Offset(0f, by))
        frames(45)
    }

    private fun TestScene.top(): Pair<Int, Int> = onSceneThread { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }

    @Test
    fun `a notch of the wheel goes on to the next row the way it was turned, and the list is still after it`() =
        TestScene(200, 400) {
            LaunchedEffect(list) { list.settleOnRows(tween(100)) }
            LazyColumn(Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(60) { Box(Modifier.fillMaxWidth().height(50.dp)) }
            }
        }.use { scene ->
            scene.frames(5)
            scene.notch(1f)
            assertEquals(1 to 0, scene.top())
            scene.notch(1f)
            assertEquals(2 to 0, scene.top())
            scene.notch(-1f)
            assertEquals(1 to 0, scene.top())
            scene.frames(15)
            assertFalse(scene.hasInvalidations(), "a list at rest asks for no frame")
        }
}
