package dev.hivens.toolkit.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * What the root says takes a press, which is what keeps a control drawn over the window's own frame from being dragged
 * by. Read off the semantics the tree builds, so a control says so by being a control and by nothing else.
 */
@Tag("integration")
class TakesPressTest {

    @Test
    fun `a control takes a press where it is drawn and nowhere beside it, and stops once it is gone`() {
        var shown by mutableStateOf(true)
        val root = ComposeToolkit(FakePlatform()).open(
            FakeWindow(width = 100, height = 60),
            RasterTarget(100, 60),
            ComposeUi {
                Box(Modifier.fillMaxSize()) {
                    if (shown) Box(Modifier.offset(10.dp, 10.dp).size(20.dp).clickable {})
                }
            },
        )
        root.draw(0L)

        assertTrue(root.takesPress(20f, 20f), "a clickable box did not say it takes a press")
        assertFalse(root.takesPress(50f, 20f), "a plain stretch of the window said it takes a press")

        Snapshot.withMutableSnapshot { shown = false }
        root.draw(1L)
        assertFalse(root.takesPress(20f, 20f), "a control that left the tree still took the press")
        root.close()
    }
}
