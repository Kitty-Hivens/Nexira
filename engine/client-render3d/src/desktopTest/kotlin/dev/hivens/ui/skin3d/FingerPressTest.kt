package dev.hivens.ui.skin3d

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import dev.hivens.toolkit.compose.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** A figure that is turned by hand takes the press of a finger, which may rest on it first, and leaves those of a mouse. */
@Tag("integration")
class FingerPressTest {

    /** Whether a press of a finger and one of the mouse's second button were taken by the figure. */
    private fun taken(interactive: Boolean, zoomable: Boolean): List<Boolean> {
        val heard = ArrayList<Boolean>()
        val at = Offset(80f, 120f)
        TestScene(160, 240) {
            // Made in the scene, which is what brings the graphics a bitmap is made with.
            val skin = remember { ImageBitmap(64, 64) }
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            if (event.type == PointerEventType.Press) heard += event.changes.first().isConsumed
                        }
                    }
                },
            ) {
                SkinView3D(skin, Color.White, moves = false, Modifier.fillMaxSize(), interactive = interactive, autoSpin = false, zoomable = zoomable)
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.touch(PointerEventType.Press, at)
            scene.touch(PointerEventType.Release, at)
            if (!zoomable) scene.click(at, PointerButton.Secondary)
        }
        return heard
    }

    @Test
    fun `a finger that lands on it is its own, and a right click is not`() {
        assertEquals(listOf(true, false), taken(interactive = true, zoomable = false))
        assertEquals(listOf(true), taken(interactive = true, zoomable = true))
        assertEquals(listOf(false, false), taken(interactive = false, zoomable = false), "one that only stands takes nothing")
    }
}
