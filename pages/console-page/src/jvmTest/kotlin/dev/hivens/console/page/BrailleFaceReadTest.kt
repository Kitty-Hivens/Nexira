package dev.hivens.console.page

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.jupiter.api.Tag

/**
 * The Braille face is read beside the thread that draws.
 *
 * A composition started from a coroutine holds the loop that would run the read, so a face that waits for its read
 * there stops the thread for good. An off-screen picture and an item a scroll brings in are both composed that way.
 */
@Tag("integration")
class BrailleFaceReadTest {

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a face first asked for inside a coroutine stops nothing and is there later`() {
        val drawn = AtomicReference<FontFamily>()
        val drawing = thread(isDaemon = true) {
            lateinit var scene: ImageComposeScene
            CoroutineScope(Dispatchers.Unconfined).launch {
                scene = ImageComposeScene(8, 8) {
                    val family = nexiraBrailleFamily()
                    SideEffect { drawn.set(family) }
                }
            }
            val until = System.nanoTime() + 5_000_000_000L
            while (drawn.get() == FontFamily.Monospace && System.nanoTime() < until) {
                scene.render().close()
                Thread.sleep(5)
            }
            scene.close()
        }
        drawing.join(20_000)
        assertFalse(drawing.isAlive, "the thread that draws waits for the face")
        assertNotEquals(FontFamily.Monospace, drawn.get(), "the face was never read")
    }
}
