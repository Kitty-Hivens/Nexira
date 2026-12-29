package dev.hivens.rails

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

@Tag("integration")
class RightRailOverlayTest {

    @Test
    fun `the strip that closes the panel takes a finger that rests on it, and nothing else of the panel does`() {
        val heard = ArrayList<Boolean>()
        TestScene(400, 300) {
            NxThemed(Themes.default, dark = true) {
                Row(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                if (event.type == PointerEventType.Press) heard += event.changes.first().isConsumed
                            }
                        }
                    },
                ) {
                    Spacer(Modifier.weight(1f))
                    RightRailOverlay(
                        open = true, onOpen = {}, onClose = {}, panelWidth = 200.dp, opacity = null, blurDp = 0f, bottomInset = 0.dp, endInset = 0.dp,
                    ) {}
                }
            }
        }.use { scene ->
            // Until the panel is all the way out.
            val _ = scene.settle(60)
            val strip = Offset(210f, 150f)
            for (at in listOf(strip, Offset(300f, 150f))) {
                scene.touch(PointerEventType.Press, at)
                scene.touch(PointerEventType.Release, at)
            }
            scene.click(strip, PointerButton.Secondary)
        }
        assertEquals(listOf(true, false, false), heard)
    }

    @Test
    fun `a press beside the open panel closes it and goes no further, and one on it does neither`() {
        var closed = 0
        var under = 0
        TestScene(400, 300) {
            NxThemed(Themes.default, dark = true) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable { under++ })
                    RightRailOverlay(
                        open = true, onOpen = {}, onClose = { closed++ }, panelWidth = 200.dp, opacity = null, blurDp = 0f, bottomInset = 0.dp, endInset = 0.dp,
                    ) {}
                }
            }
        }.use { scene ->
            val _ = scene.settle(60)
            for (at in listOf(Offset(300f, 150f), Offset(60f, 150f))) {
                scene.touch(PointerEventType.Press, at)
                scene.touch(PointerEventType.Release, at)
                val _ = scene.settle(2)
            }
        }
        assertEquals(1 to 0, closed to under)
    }

    /** By the edge the panel is pulled out by, which stands beside it once it is out. */
    @Test
    fun `an open panel dragged a little goes back out, and one dragged most of the way closes`() {
        for ((by, stays) in listOf(50f to true, 150f to false)) {
            var open by mutableStateOf(true)
            var left = 0f
            TestScene(400, 300) {
                NxThemed(Themes.default, dark = true) {
                    Row(Modifier.fillMaxSize()) {
                        Spacer(Modifier.weight(1f))
                        RightRailOverlay(
                            open = open, onOpen = { open = true }, onClose = { open = false }, panelWidth = 200.dp, opacity = null, blurDp = 0f, bottomInset = 0.dp, endInset = 0.dp,
                        ) { Box(Modifier.fillMaxSize().onGloballyPositioned { left = it.positionInRoot().x }) }
                    }
                }
            }.use { scene ->
                val _ = scene.settle(60)
                scene.touch(PointerEventType.Press, Offset(190f, 150f))
                for (step in 1..10) {
                    scene.touch(PointerEventType.Move, Offset(190f + by * step / 10, 150f))
                    val _ = scene.settle(1)
                }
                scene.touch(PointerEventType.Release, Offset(190f + by, 150f))
                val _ = scene.settle(60)
            }
            assertEquals(stays, open, "dragged by $by")
            if (stays) assertEquals(200f, left, "it hangs where the finger left it")
        }
    }
}
