package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import dev.hivens.ui.render3d.Texture
import dev.hivens.ui.scene3d.OrthoCamera
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shadow lies on a floor, so it is seen as a floor is. Drawn as a blot on the picture, it hung behind the soles. */
class FloorShadowTest {

    private fun seenAt(pitch: Float): FigureUniforms = FigureUniforms().also { place(pitch, it) }

    private fun reachAt(pitch: Float): Rect = place(pitch, FigureUniforms())

    private fun place(pitch: Float, into: FigureUniforms): Rect {
        val rig = buildRig(SkinModel.Classic, legacy = false, Texture(IntArray(64 * 64), 64, 64), uvScale = 1f)
        return Figure(rig, SkinModel.Classic, legacy = false, 1f).place(OrthoCamera(0f, pitch, 1f, 0f, 0f), null, 1f, into)
    }

    @Test
    fun `from above and from the side there is a shadow, and from below there is none`() {
        assertEquals(1f, seenAt(1.2f).floorSeen)
        assertEquals(1f, seenAt(0f).floorSeen)
        assertEquals(0f, seenAt(-0.3f).floorSeen)
        assertEquals(0f, seenAt(-1.2f).floorSeen)
    }

    @Test
    fun `it goes as the eye goes under the floor and not at once`() {
        assertTrue(seenAt(-0.1f).floorSeen in 0.3f..0.7f)
    }

    @Test
    fun `it falls away from the light, which is above on the left, and further for what stands taller`() {
        val here = reachAt(1.0f)
        assertTrue(here.right > -here.left + 3f, "to the right of the figure: $here")
    }

    @Test
    fun `nothing is drawn for it from below`() {
        val below = reachAt(-1.0f)
        assertTrue(abs(below.left + below.right) < 1f, "the figure alone, which is even: $below")
    }

    @Test
    fun `the view's edges are told in the figure's own measure`() {
        val into = FigureUniforms().apply { frameOf(OrthoCamera(0f, 0f, 2f, 100f, 60f), width = 300f, height = 200f) }
        assertEquals(listOf(-50f, -70f, 100f, 30f), into.frame.toList())
    }
}
