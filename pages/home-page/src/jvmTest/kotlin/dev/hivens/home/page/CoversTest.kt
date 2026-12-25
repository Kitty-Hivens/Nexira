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
    private val clicked = CopyOnWriteArrayList<String>()
    private lateinit var shelf: ScrollState
    private var time = 0L

    /** What a slim cover and the gap after it take, at the 200 the covers are tall here. */
    private val step = 200 * 0.68f + 16

    private fun onShelf(body: TestScene.() -> Unit) {
        val scene = TestScene(900, 260) {
            NxThemed(Themes.default, dark = true) {
                shelf = rememberScrollState()
                Box { Covers(packs, picked, shelf, 200.dp, 380.dp) { clicked += it.id } }
            }
        }
        scene.use { it.frames(3); it.body() }
    }

    private fun TestScene.frames(count: Int, each: () -> Unit = {}) = repeat(count) {
        time += 16_000_000L
        render(time).close()
        each()
    }

    private fun TestScene.pick(index: Int) {
        onSceneThread {
            picked = packs[index]
            Snapshot.sendApplyNotifications()
        }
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
