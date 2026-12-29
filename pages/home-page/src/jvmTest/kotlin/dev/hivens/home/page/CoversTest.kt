package dev.hivens.home.page

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.dp
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** The shelf of packs on the home: where it goes as one is picked, and the mouse that drags it. */
@Tag("integration")
class CoversTest {

    private val packs = (0 until 9).map { PackView(id = "p$it", name = "Pack $it", source = PackSource("Local", "p$it"), folder = "p$it", createdAtEpochSecond = 0) }
    private var picked by mutableStateOf(packs.first())
    private var shown by mutableStateOf(packs)
    private var tall by mutableStateOf(200.dp)
    private val clicked = CopyOnWriteArrayList<String>()
    private lateinit var shelf: ScrollState
    private var time = 0L

    /** What a slim cover and the gap after it take, at the 200 the covers are tall here. */
    private val step get() = tall.value * 0.68f + 16

    private fun onShelf(body: TestScene.() -> Unit) {
        val scene = TestScene(900, 260) {
            NxThemed(Themes.default, dark = true) {
                shelf = rememberScrollState()
                Box { Covers(shown, picked, shelf, tall, 380.dp) { clicked += it.id } }
            }
        }
        scene.use { it.frames(3); it.body() }
    }

    private fun TestScene.frames(count: Int, each: () -> Unit = {}) = repeat(count) {
        time += 16_000_000L
        render(time).close()
        each()
    }

    private fun TestScene.pick(index: Int) = change { picked = packs[index] }

    private fun TestScene.change(what: () -> Unit) = onSceneThread {
        what()
        Snapshot.sendApplyNotifications()
    }

    /** How wide each cover is, in the order of the shelf. */
    private fun TestScene.widths(): List<Int> = semantics { owners ->
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        owners.flatMap { it.rootSemanticsNode.all() }.filter { SemanticsActions.OnClick in it.config }.map { it.size.width }
    }

    /** The shelf dragged by hand from [from] to [to], a move every 40 ms, and let go of after standing still. */
    private fun TestScene.drag(from: Float, to: Float) {
        sendPointerEvent(PointerEventType.Move, Offset(from, 100f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(from, 100f), timeMillis = 10)
        for (part in 1..10) {
            sendPointerEvent(PointerEventType.Move, Offset(from + (to - from) * part / 10, 100f), timeMillis = 10L + part * 40)
            frames(1)
        }
        sendPointerEvent(PointerEventType.Release, Offset(to, 100f), timeMillis = 2_000)
        frames(60)
    }

    @Test
    fun `the shelf goes straight to the pack that is picked, forward and back`() = onShelf {
        for (index in listOf(3, 1, 4)) {
            val from = shelf.value
            val to = (index * step).toInt()
            val way = ArrayList<Int>()
            pick(index)
            frames(60) { way += shelf.value }
            assertTrue(abs(shelf.value - to) <= 1, "came to ${shelf.value} and not to $to")
            val steps = (listOf(from) + way).zipWithNext { a, b -> b - a }
            assertTrue(steps.all { if (to > from) it >= 0 else it <= 0 }, "turned back on its way from $from to $to: $way")
        }
    }

    @Test
    fun `a pack picked while the last one still moves is come to as well`() = onShelf {
        pick(4)
        frames(4)
        pick(2)
        frames(60)
        assertTrue(abs(shelf.value - (2 * step).toInt()) <= 1, "came to ${shelf.value}")
    }

    @Test
    fun `the mouse drags the shelf, and a drag is no click`() = onShelf {
        sendPointerEvent(PointerEventType.Move, Offset(700f, 100f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(700f, 100f), timeMillis = 10)
        for (step in 1..10) sendPointerEvent(PointerEventType.Move, Offset(700f - step * 30, 100f), timeMillis = 10L + step * 40)
        frames(1)
        val dragged = shelf.value
        assertTrue(dragged in 290..300, "dragged by 300 and moved by $dragged")
        sendPointerEvent(PointerEventType.Release, Offset(400f, 100f), timeMillis = 900)
        frames(60)
        assertEquals(emptyList(), clicked.toList())

    }

    @Test
    fun `the covers come to their whole width where the window is resized on the way`() = onShelf {
        pick(4)
        frames(4)
        change { tall = 160.dp }
        frames(60)
        val slim = (160 * 0.68f).toInt()
        val widths = widths()
        assertEquals(packs.size, widths.size)
        assertTrue(widths.withIndex().all { (index, width) -> abs(width - if (index == 4) 380 else slim) <= 1 }, "stopped at $widths")
        assertTrue(abs(shelf.value - (4 * step).toInt()) <= 1, "came to ${shelf.value}")
    }

    @Test
    fun `a shelf at the pick stays at it as the window and the order of the packs change`() = onShelf {
        pick(3)
        frames(60)
        change { tall = 220.dp }
        frames(5)
        assertTrue(abs(shelf.value - (3 * step).toInt()) <= 1, "stands at ${shelf.value} after the resize")
        change { shown = packs.drop(1) + packs.first() }
        frames(5)
        assertTrue(abs(shelf.value - (2 * step).toInt()) <= 1, "stands at ${shelf.value} in the new order")
    }

    @Test
    fun `a shelf somebody scrolled is left where it is, until the next pick`() = onShelf {
        pick(3)
        frames(60)
        drag(from = 600f, to = 500f)
        val left = shelf.value
        assertTrue(left > (3 * step).toInt() + 50, "the drag took the shelf nowhere: $left")
        change { tall = 220.dp }
        frames(60)
        assertEquals(left, shelf.value, "after the resize")
        change { shown = packs.drop(1) + packs.first() }
        frames(60)
        assertEquals(left, shelf.value, "in the new order")
        pick(2)
        frames(60)
        assertTrue(abs(shelf.value - step.toInt()) <= 1, "the pick was not come to: ${shelf.value}")
    }

    @Test
    fun `a press of the mouse catches a shelf that flies`() = onShelf {
        sendPointerEvent(PointerEventType.Move, Offset(800f, 100f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(800f, 100f), timeMillis = 10)
        for (part in 1..5) sendPointerEvent(PointerEventType.Move, Offset(800f - part * 30, 100f), timeMillis = 10L + part * 10)
        sendPointerEvent(PointerEventType.Release, Offset(650f, 100f), timeMillis = 65)
        frames(3)
        val flying = shelf.value
        frames(1)
        assertTrue(shelf.value > flying, "the shelf does not fly")
        sendPointerEvent(PointerEventType.Press, Offset(650f, 100f), timeMillis = 200)
        frames(1)
        val caught = shelf.value
        frames(10)
        assertEquals(caught, shelf.value)
        sendPointerEvent(PointerEventType.Release, Offset(650f, 100f), timeMillis = 400)
    }

    /** A hand is never quite still. */
    @Test
    fun `a press that moves a little is a click and drags nothing`() = onShelf {
        sendPointerEvent(PointerEventType.Move, Offset(500f, 100f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(500f, 100f), timeMillis = 10)
        for (step in 1..4) sendPointerEvent(PointerEventType.Move, Offset(500f + step, 101f), timeMillis = 10L + step * 10)
        sendPointerEvent(PointerEventType.Release, Offset(504f, 101f), timeMillis = 80)
        frames(10)
        assertEquals(listOf("p1"), clicked.toList())
        assertEquals(0, shelf.value)
    }
}
