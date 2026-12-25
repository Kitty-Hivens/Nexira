package dev.hivens.home.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** A band of the home as something comes in before its first card. */
@Tag("integration")
class BandTest {

    private var cards by mutableStateOf((1..12).toList())
    private val at = HashMap<Int, Float>()

    private fun onBand(body: TestScene.() -> Unit) {
        val scene = TestScene(700, 300) {
            NxThemed(Themes.default, dark = true) {
                Band("Band", first = cards.first()) {
                    cards.forEach { card ->
                        item(key = card) { Box(Modifier.size(200.dp).onGloballyPositioned { at[card] = it.positionInRoot().x }) }
                    }
                }
            }
        }
        scene.use { it.frames(3); it.body() }
    }

    private var time = 0L

    private fun TestScene.frames(count: Int) = repeat(count) {
        time += 16_000_000L
        render(time).close()
    }

    private fun TestScene.comesInFirst(card: Int) {
        onSceneThread {
            cards = listOf(card) + cards
            Snapshot.sendApplyNotifications()
        }
        frames(10)
    }

    @Test
    fun `an untouched band shows what comes in first`() = onBand {
        val start = assertNotNull(at[1])
        comesInFirst(0)
        assertTrue(abs(assertNotNull(at[0], "the new card is hidden") - start) <= 1f, "the new card stands at ${at[0]}")
    }

    /** Let go of after standing still, so nothing flies after the hand. */
    @Test
    fun `a band dragged slowly is left where the hand put it`() = onBand {
        sendPointerEvent(PointerEventType.Move, Offset(600f, 150f), timeMillis = 0)
        sendPointerEvent(PointerEventType.Press, Offset(600f, 150f), timeMillis = 10)
        for (part in 1..10) {
            sendPointerEvent(PointerEventType.Move, Offset(600f - part * 25, 150f), timeMillis = 10L + part * 100)
            frames(1)
        }
        sendPointerEvent(PointerEventType.Release, Offset(350f, 150f), timeMillis = 5_000)
        frames(20)
        val there = assertNotNull(at[2])
        comesInFirst(0)
        assertTrue(abs(assertNotNull(at[2]) - there) <= 1f, "the band jumped from $there to ${at[2]}")
    }
}
