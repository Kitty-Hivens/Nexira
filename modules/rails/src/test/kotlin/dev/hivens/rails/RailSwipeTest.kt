package dev.hivens.rails

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import dev.hivens.toolkit.compose.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** The swipe that folds the right rail, over a card that takes a click. */
@Tag("integration")
class RailSwipeTest {

    private var clicks = 0
    private var ends = 0
    private var dragged = 0f

    private fun onRail(body: TestScene.() -> Unit) = TestScene(300, 300) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectRailSwipe(onDrag = { dragged += it }, onEnd = { ends++ }, onCancel = {}) }) {
            Box(Modifier.fillMaxSize().clickable { clicks++ })
        }
    }.use {
        it.render().close()
        it.body()
    }

    private fun TestScene.mouse(vararg way: Float) {
        sendPointerEvent(PointerEventType.Move, Offset(way.first(), 100f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(way.first(), 100f), timeMillis = 10)
        way.drop(1).forEachIndexed { i, x -> sendPointerEvent(PointerEventType.Move, Offset(x, 100f), timeMillis = 20L + i * 16) }
        sendPointerEvent(PointerEventType.Release, Offset(way.last(), 100f), timeMillis = 400)
        render(16_000_000L).close()
    }

    @Test
    fun `a click of the mouse that moves by a pixel is a click`() = onRail {
        mouse(100f, 101f, 102f)
        assertEquals(listOf(1, 0), listOf(clicks, ends))
        assertEquals(0f, dragged)
    }

    @Test
    fun `a drag past the distance of a finger is a swipe and no click`() = onRail {
        mouse(100f, 110f, 130f, 180f)
        assertEquals(listOf(0, 1), listOf(clicks, ends))
        // What is under the distance is not dragged by.
        assertEquals(80f - 18f, dragged)
    }
}
