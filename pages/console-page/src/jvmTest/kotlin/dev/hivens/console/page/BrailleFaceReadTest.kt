package dev.hivens.console.page

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.toolkit.compose.SceneLoop
import dev.hivens.toolkit.compose.TestScene
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag

/**
 * The Braille face is read beside the thread that draws.
 *
 * A composition started from a coroutine holds the loop that would run the read, so a face that waits for its read
 * there stops the thread for good. An off-screen picture and an item a scroll brings in are both composed that way.
 */
@Tag("integration")
class BrailleFaceReadTest {

    @Test
    fun `a face first asked for inside a coroutine stops nothing and is there later`() {
        val drawn = AtomicReference<FontFamily>()
        // Composed inside a coroutine on the platform's thread, which is the thread a stuck read would stop.
        val scene = SceneLoop.shared.run {
            runBlocking {
                TestScene(8, 8) {
                    val family = nexiraBrailleFamily()
                    SideEffect { drawn.set(family) }
                }
            }
        }
        try {
            // A bound on a stuck thread, not on a slow machine: a read that never comes fails at any bound.
            val until = System.nanoTime() + 30_000_000_000L
            while (drawn.get().let { it == null || it == FontFamily.Monospace } && System.nanoTime() < until) {
                scene.render().close()
                Thread.sleep(5)
            }
        } finally {
            scene.close()
        }
        val face = assertNotNull(drawn.get(), "the face was never asked for")
        assertNotEquals(FontFamily.Monospace, face, "the face was never read")
    }
}
