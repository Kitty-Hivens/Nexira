package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import org.junit.jupiter.api.Tag

/**
 * Every state of the cycle control, on both palettes.
 *
 * A control whose whole job is to say which of three modes is on has to be
 * legible in each of them from a still frame: the off state muted, the two
 * active ones accented and filled, and the disabled one visible rather than
 * gone. That is four frames, and none of them is the one a call site happens to
 * draw first.
 */
@Tag("integration")
class NxCycleToggleRenderTest {

    private val modes = listOf(
        NxCycleState(NxIcon.Repeat, "Repeat off"),
        NxCycleState(NxIcon.Repeat, "Repeat queue"),
        NxCycleState(NxIcon.RepeatOne, "Repeat one"),
    )

    @Composable
    private fun Strip(label: String) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NxText(label, style = NxType.labelSmall, color = NxInk.quiet)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                modes.indices.forEach { i ->
                    NxCycleToggle(states = modes, index = i, onCycle = {})
                }
                NxCycleToggle(states = modes, index = 1, onCycle = {}, enabled = false)
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun sheet(name: String, dark: Boolean) {
        val d = 3f
        val scene = ImageComposeScene((260 * d).toInt(), (86 * d).toInt(), density = Density(d)) {
            NxThemed(TestTheme, dark = dark) {
                Box(
                    Modifier.fillMaxSize().background(NxColor.page).padding(12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Strip(if (dark) "off / queue / one / disabled" else "off / queue / one / disabled") }
            }
        }
        val img = scene.render()
        scene.close()
        File("build/render").mkdirs()
        img.encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
            File("build/render/cycle-$name.png").writeBytes(it)
        }
    }

    @Test
    fun probe() {
        sheet("dark", dark = true)
        sheet("light", dark = false)
    }
}
