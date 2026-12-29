package dev.hivens.home.page

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import dev.hivens.launch.LaunchControlMode
import dev.hivens.pack.ui.kit.BigLaunch
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.PlayTone
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** The launch as the largest control of a stage, beside others in a row. */
@Tag("integration")
class BigLaunchWidthTest {

    private fun widthWith(progress: Float?): Int {
        var width = 0
        val control = LaunchControl(LaunchControlMode.Play, null, "Mods", NxIcon.Sync, PlayTone.Waiting, progress) {}
        val scene = TestScene(1200, 200) {
            NxThemed(Themes.default, dark = true) { Row { BigLaunch(control, Modifier.onSizeChanged { width = it.width }) } }
        }
        scene.use { it.render().close() }
        return width
    }

    @Test
    fun `how far the work is does not widen the control`() {
        val plain = widthWith(null)
        assertEquals(plain, widthWith(0.3f))
        assertEquals(plain, widthWith(1f))
    }
}
