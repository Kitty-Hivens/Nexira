package dev.hivens.sky

import dev.hivens.places.api.PlaceHints
import dev.hivens.places.api.PlaceGroups
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import java.time.LocalDateTime
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** The sky takes a press on what it shows and lets every other press through to the scene beneath it. */
@Tag("integration")
class SkyInputTest {

    private val places = listOf(SkyPlace("packs", "Паки", PlaceGroups.PLAY, PlaceHints.COTTAGES), SkyPlace("catalogue", "Каталог", PlaceGroups.PLAY, PlaceHints.MARKET))
    private val night = LocalDateTime.of(2026, 12, 2, 23, 0)

    @Test
    fun `a press on a star opens its place, a press on the empty sky goes on to the scene`() {
        var opened: String? = null
        val beneath = ArrayList<Offset>()
        SwingUtilities.invokeAndWait {
            val scene = ImageComposeScene(1920, 1080, density = Density(1f)) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.first()
                                    if (event.type == PointerEventType.Press && !change.isConsumed) beneath += change.position
                                }
                            }
                        },
                    )
                    SkyNavigation(places, onOpen = { opened = it }, words = { it }, still = true, clock = { night })
                }
            }
            try {
                var t = 0L
                fun frames(n: Int) = repeat(n) { scene.render(t).close(); t += 16_000_000L }
                frames(10)
                // 1080 high is five screen pixels to an art pixel, a zone of 384 by 216 art pixels from the left edge.
                // The star of the packs stands at 0.12, 0.30 of it, the cell from 46 by 65.
                val star = Offset(46 * 5f + 2f, 65 * 5f + 2f)
                scene.sendPointerEvent(PointerEventType.Move, star)
                frames(2)
                scene.sendPointerEvent(PointerEventType.Press, star)
                scene.sendPointerEvent(PointerEventType.Release, star)
                frames(2)
                val empty = Offset(960f, 760f)
                scene.sendPointerEvent(PointerEventType.Move, empty)
                scene.sendPointerEvent(PointerEventType.Press, empty)
                scene.sendPointerEvent(PointerEventType.Release, empty)
                frames(2)
            } finally {
                scene.close()
            }
        }
        assertEquals("packs", opened)
        assertEquals(listOf(Offset(960f, 760f)), beneath)
    }
}
