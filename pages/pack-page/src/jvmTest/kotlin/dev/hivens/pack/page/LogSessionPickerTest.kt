package dev.hivens.pack.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.theme.NxThemed
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** The choice of logs at the width a phone held upright leaves it, 360 dp less the margins of the page. */
@Tag("integration")
class LogSessionPickerTest {

    @Test
    fun `a long name leaves its room to the sign that opens the list`() {
        val report = File("crash-2025-12-25_20.13.11-fml-and-everything-the-loader-adds-to-it.txt")
        val scene = TestScene(360, 400) {
            NxThemed(Themes.default, dark = true) {
                LayerHost(WindowLayers(), Modifier.fillMaxSize()) {
                    Box(Modifier.width(336.dp)) { LogSessionPicker(listOf(report), report, onSelectGeneral = {}, onSelectFile = {}) }
                }
            }
        }
        scene.use {
            repeat(3) { _ -> it.render().close() }
            val sign = it.semantics { owners ->
                // With no language provided a text is its key.
                owners.flatMap { owner -> owner.unmergedRootSemanticsNode.all() }
                    .first { node -> "consoleSessionPickerLabel" in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                    .size
            }
            assertEquals(22, sign.width)
        }
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
}
