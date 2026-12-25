// The test feeds the window's input the way a host does.
@file:OptIn(HostApi::class)

package dev.hivens.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.press.clickable
import dev.hivens.services.HostApi
import dev.hivens.ui.settle
import dev.hivens.window.input.api.InputEvent
import dev.hivens.window.input.api.WindowInputs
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
    private fun press(at: Offset, buttons: PointerButtons, modal: Boolean = false, take: Boolean = true): List<InputEvent> = run {
        val input = WindowInputs()
        val heard = ArrayList<InputEvent>()
        val _ = input.take { event -> heard += event; take }
        val scene = TestScene(400, 400, density = Density(2f)) { Window(input, modal) }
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

    /** A finger that lands at [at], goes to [to] and lifts after [heldMs], over a taker that wants the secondary button alone. */
    private fun hold(at: Offset, to: Offset = at, heldMs: Long = LONG_ENOUGH_MS): List<InputEvent> = run {
        val input = WindowInputs()
        val heard = ArrayList<InputEvent>()
        val _ = input.take { event -> heard += event; (event as InputEvent.Button).name == "secondary" }
        val scene = TestScene(400, 400, density = Density(2f)) { Window(input, modal = false) }
        try {
            scene.settle(1)
            scene.touch(PointerEventType.Press, at)
            scene.settle(1)
            if (to != at) scene.touch(PointerEventType.Move, to)
            scene.settle((heldMs / STEP_MS).toInt(), sleepMs = STEP_MS)
            scene.touch(PointerEventType.Release, to)
            scene.settle(2)
        } finally {
            scene.close()
        }
        heard
    }

    @Test
    fun `a finger held on nothing is a right click there, and one that taps or moves on is not`() {
        val there = Offset(150f, 100f)
        val landed = InputEvent.Button("primary", at = there)
        assertEquals(listOf<InputEvent>(landed, InputEvent.Button("secondary", at = there)), hold(Offset(300f, 200f)))
        assertEquals(listOf<InputEvent>(landed), hold(Offset(300f, 200f), heldMs = 100))
        assertEquals(listOf<InputEvent>(landed), hold(Offset(300f, 200f), to = Offset(300f, 320f)))
    }

    @Test
    fun `a finger held on a button is the button's`() = assertEquals(emptyList(), hold(Offset(20f, 20f)))

    private companion object {
        /** A long press is half a second. */
        const val LONG_ENOUGH_MS = 900L
        const val STEP_MS = 30L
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
