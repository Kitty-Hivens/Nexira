package dev.hivens.rails

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
}
