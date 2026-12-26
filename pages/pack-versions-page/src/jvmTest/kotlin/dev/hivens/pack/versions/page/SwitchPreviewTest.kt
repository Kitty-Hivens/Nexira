package dev.hivens.pack.versions.page

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertTrue

/** The card that tells what a switch to the picked build would do. */
@Tag("integration")
class SwitchPreviewTest {

    @Test
    fun `the card opens over several frames once it is known`() {
        var preview by mutableStateOf<UpdateCheck?>(null)
        val heights = mutableListOf<Int>()
        TestScene(600, 400) {
            NxThemed(Themes.default) {
                Box(Modifier.onSizeChanged { heights += it.height }) { SwitchPreview(preview, busy = false) {} }
            }
        }.use { scene ->
            repeat(5) { scene.render(it * FRAME_NANOS).close() }
            heights.clear()
            preview = UpdateCheck.Available("1.0", "2.0", UpdateDirection.Newer, CompatChange.LoaderSwap, plan = null)
            repeat(120) { scene.render((5 + it) * FRAME_NANOS).close() }
            assertTrue(heights.size > 3, "it stood there whole at once, heights were $heights")
        }
    }
}
