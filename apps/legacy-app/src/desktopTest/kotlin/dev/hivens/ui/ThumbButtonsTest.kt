package dev.hivens.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.ui.layers.Layer
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.window.input.api.InputEvent
import dev.hivens.window.input.api.WindowInputs
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/**
 * The pointer's back and forward buttons. Back is back, as Escape and a phone's gesture are, so it closes what the
 * window has open before the window's input hears of it, and what a press means is left to whatever takes the input,
 * told whether a modal holds the window.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class ThumbButtonsTest {

    private val heard = ArrayList<InputEvent>()
    private val input = WindowInputs().also { it.take { event -> heard += event; true } }

    @Test
    fun `back closes what the window has open before the input hears of it`() {
        val layers = WindowLayers()
        var closed = 0
        val sheet = layers.dismiss.push(null) { closed++ }

        thumbBack(layers, input)
        assertEquals(1, closed)
        assertEquals(emptyList(), heard, "what was open took it")

        sheet.close()
        thumbBack(layers, input)
        assertEquals(listOf<InputEvent>(InputEvent.Button("back")), heard, "with nothing open it is the window's input")
    }

    @Test
    fun `each button is told whether a modal holds the window`() {
        val layers = WindowLayers()
        var modal by mutableStateOf(true)
        val scene = TestScene(200, 200, Density(1f)) {
            LayerHost(layers, Modifier.fillMaxSize()) {
                Layer(visible = modal, modal = true) {}
            }
        }
        try {
            scene.settle(4)
            thumbForward(layers, input)
            modal = false
            Snapshot.sendApplyNotifications()
            scene.settle(4)
            thumbForward(layers, input)
            assertEquals(listOf<InputEvent>(InputEvent.Button("forward", modal = true), InputEvent.Button("forward")), heard)
        } finally {
            scene.close()
        }
    }
}
