// The test feeds the window's input the way a host does.
@file:OptIn(HostApi::class)

package dev.hivens.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.onEventThread
import dev.hivens.ui.press.clickable
import dev.hivens.services.HostApi
import dev.hivens.widget.api.InputEvent
import dev.hivens.widget.api.WindowInputs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A press nothing under the pointer took is the window's input, named by its button and with where it landed, and one a
 * widget took is the widget's alone.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class UnclaimedPressesTest {

    /** Presses at [at] with [buttons] over a window holding a 40dp button at its top left, at density 2, and answers what the input heard. */
    private fun press(at: Offset, buttons: PointerButtons, modal: Boolean = false, take: Boolean = true): List<InputEvent> = onEventThread {
        val input = WindowInputs()
        val heard = ArrayList<InputEvent>()
        val _ = input.take { event -> heard += event; take }
        val scene = ImageComposeScene(400, 400, density = Density(2f)) { Window(input, modal) }
        try {
            scene.render(0).close()
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = buttons)
            scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons())
            scene.render(16_000_000L).close()
        } finally {
            scene.close()
        }
        heard
    }

    @Composable
    private fun Window(input: WindowInputs, modal: Boolean) {
        Box(Modifier.fillMaxSize().unclaimedPresses(input) { modal }) {
            Box(Modifier.offset(0.dp, 0.dp).size(40.dp).clickable { })
        }
    }

    @Test
    fun `a right click on nothing is told with where it landed, in dp`() {
        val heard = press(Offset(300f, 200f), PointerButtons(isSecondaryPressed = true))
        assertEquals(listOf<InputEvent>(InputEvent.Button("secondary", modal = false, at = Offset(150f, 100f))), heard)
    }

    @Test
    fun `each button is named for what it is`() {
        assertEquals("primary", (press(Offset(300f, 200f), PointerButtons(isPrimaryPressed = true)).single() as InputEvent.Button).name)
        assertEquals("middle", (press(Offset(300f, 200f), PointerButtons(isTertiaryPressed = true)).single() as InputEvent.Button).name)
    }

    @Test
    fun `a press a widget took stays the widget's`() {
        val heard = press(Offset(20f, 20f), PointerButtons(isPrimaryPressed = true))
        assertTrue(heard.isEmpty(), "the button under the pointer took the press: $heard")
    }

    @Test
    fun `a press under a modal says so`() {
        val heard = press(Offset(300f, 200f), PointerButtons(isSecondaryPressed = true), modal = true)
        assertEquals(true, heard.single().modal)
    }
}
