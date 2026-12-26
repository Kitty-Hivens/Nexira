package dev.hivens.ui.skin3d

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.sun.management.ThreadMXBean
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.render3d.Texture
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.junit.jupiter.api.Tag
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A figure a shader draws is told where its boxes are and nothing of its texels, which the shader reads itself. */
@Tag("integration")
class SkinCopyTest {

    /** Opaque, or with [clear] clear all over. */
    private fun skin(side: Int, clear: Boolean = false): ImageBitmap =
        Image.makeRaster(ImageInfo.makeN32(side, side, ColorAlphaType.UNPREMUL), ByteArray(side * side * 4) { if (clear) 0 else -1 }, side * 4).toComposeImageBitmap()

    @Test
    fun `a skin in high definition is not copied by the thread that draws`() {
        val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean
        var shown by mutableStateOf(skin(64))
        val scene = TestScene(160, 240) {
            SkinView3D(shown, Color.White, moves = false, Modifier.fillMaxSize(), interactive = false, autoSpin = false)
        }
        try {
            var time = 0L
            fun frames() = repeat(4) {
                time += 16_000_000L
                scene.render(time).close()
            }
            fun allocated() = scene.onSceneThread { threads.currentThreadAllocatedBytes }
            // What a first figure loads is not what a skin costs.
            frames()
            shown = skin(LARGE)
            val before = allocated()
            frames()
            val spent = allocated() - before
            assertTrue(spent < LARGE * LARGE * 4L / 2, "$spent bytes for a skin of $LARGE")
        } finally {
            scene.close()
        }
    }

    @Test
    fun `the model is told from the skin at any size`() {
        for (side in listOf(64, 256)) {
            assertEquals(SkinModel.Classic, modelOf(skin(side)), "$side")
            assertEquals(SkinModel.Slim, modelOf(skin(side, clear = true)), "$side")
        }
    }

    @Test
    fun `without a texture the parts and the cape stand where they do with one`() {
        val texture = Texture(IntArray(64 * 64), 64, 64)
        val drawn = buildRig(texture = texture).also { it.apply(Poses.Wave) }
        val bare = buildRig(texture = null).also { it.apply(Poses.Wave) }
        for (part in BodyPart.entries) {
            assertEquals(drawn.node(part).transform, bare.node(part).transform, "$part")
            assertTrue(bare.node(part).meshes.isEmpty(), "$part")
        }
        assertEquals(buildCapeNode(texture).transform, buildCapeNode(null).transform)
    }

    private companion object {
        const val LARGE = 2048
    }
}
