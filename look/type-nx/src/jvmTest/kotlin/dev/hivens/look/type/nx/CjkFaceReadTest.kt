package dev.hivens.look.type.nx

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import org.junit.jupiter.api.Tag

/**
 * The CJK face is the one read while the interface is already in use, and what asks for it first is most often a row
 * a scroll has brought in. A scroll lays the list out inside its own coroutine, which holds the loop that would run
 * the read, so a face that waits for its read there stops the thread that draws for good.
 */
@Tag("integration")
class CjkFaceReadTest {

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a title in another script scrolled into view stops nothing and gets its face`() {
        val drawn = AtomicReference<FontFamily?>()
        val interfaceFace = AtomicReference<FontFamily>()
        val drawing = thread(isDaemon = true) {
            val scene = TestScene(200, 100) {
                val list = rememberLazyListState()
                val sans = nexiraSansFamily()
                SideEffect { interfaceFace.set(sans) }
                LazyColumn(Modifier.fillMaxSize(), list) {
                    items(100) { row ->
                        val family = if (row < 50) sans else nexiraCjkFamily().also { drawn.set(it) }
                        BasicText(if (row < 50) "Sodium" else "日本語", Modifier.height(20.dp), TextStyle(fontFamily = family))
                    }
                }
                LaunchedEffect(Unit) { list.scrollToItem(60) }
            }
            var at = 0L
            // The loop ends as the face arrives, so only a machine too busy to read it sooner waits this long.
            val until = System.nanoTime() + 60_000_000_000L
            while ((drawn.get() ?: interfaceFace.get()) === interfaceFace.get() && System.nanoTime() < until) {
                at += 16_000_000L
                scene.render(at).close()
                Thread.sleep(5)
            }
            scene.close()
        }
        drawing.join(90_000)
        assertFalse(drawing.isAlive, "the thread that draws waits for the face")
        assertNotNull(drawn.get(), "the row was never scrolled to")
        assertNotSame(interfaceFace.get(), drawn.get(), "the face was never read")
    }
}
