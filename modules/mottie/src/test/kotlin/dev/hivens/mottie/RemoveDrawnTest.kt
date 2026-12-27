package dev.hivens.mottie

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import dev.hivens.toolkit.compose.TestScene
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The question before a look is deleted, which is told by its shapes to somebody who sees no difference in its hues. */
@Tag("integration")
class RemoveDrawnTest {
    @Test
    fun `deleting is a filled button and staying is plain text, in the dark and in the light`() {
        for (light in listOf(false, true)) TestScene(900, 600, density = Density(1f)) { MottieTheme(startLight = light) { Remove("Look") {} } }.use { scene ->
            repeat(60) { scene.render(it * 16_000_000L).close() }
            val shot = scene.render(60 * 16_000_000L)
            File("build/render").apply { mkdirs() }.resolve("remove-${if (light) "light" else "dark"}.png").writeBytes(checkNotNull(shot.encodeToData(EncodedImageFormat.PNG)).bytes)
            val picture = Bitmap.makeFromImage(shot)
            fun at(point: Offset) = picture.getColor(point.x.toInt(), point.y.toInt())
            val (stay, delete) = listOf("cancel", "remove").map { word -> scene.edgeOf(Words[word]) }
            // Between the two there is the plane of the dialog itself.
            val plane = at(Offset((stay.second.x + delete.first.x) / 2f, stay.first.y))
            assertEquals(plane, at(stay.first), "light: $light")
            assertNotEquals(plane, at(delete.first), "light: $light")
        }
    }

    /** Just inside the left edge of the button that says [words], and its right edge. */
    private fun TestScene.edgeOf(words: String): Pair<Offset, Offset> = semantics { owners ->
        val button = owners.flatMap { it.rootSemanticsNode.all() }.single { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null && node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words }
        }.boundsInRoot
        Offset(button.left + 6f, button.center.y) to Offset(button.right, button.center.y)
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
}
