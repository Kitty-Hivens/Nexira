package dev.hivens.content.kit

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A shot opened over the window, under a mouse that does not stand still. */
@Tag("integration")
class OpenShotTest {

    /** Whether the shot is still open after a press in its middle that ends [by] pixels away. */
    private fun openAfter(vararg by: Float): Boolean {
        val layers = WindowLayers()
        val shot = GalleryMedia.Image(thumb = "https://example.invalid/a.png", full = "https://example.invalid/a.png")
        TestScene(700, 500) {
            NxThemed(Themes.default) {
                LayerHost(layers, Modifier.fillMaxSize()) { ImageGallery(listOf(shot)) }
            }
        }.use { scene ->
            scene.settle(6)
            scene.click(Offset(170f, 90f))
            scene.settle(6)
            assertTrue(layers.modalOpen, "a press opens the shot")
            val at = Offset(350f, 250f)
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at)
            by.forEach { scene.sendPointerEvent(PointerEventType.Move, at + Offset(it, 0f)) }
            scene.sendPointerEvent(PointerEventType.Release, at + Offset(by.last(), 0f))
            scene.settle(6)
            return layers.modalOpen
        }
    }

    @Test
    fun `a click that moves by a pixel closes the shot, and a drag does not`() {
        assertEquals(listOf(false, true), listOf(openAfter(1f, 2f), openAfter(10f, 30f, 60f)))
    }
}
