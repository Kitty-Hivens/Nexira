package dev.hivens.ui.skin3d

import dev.hivens.ui.render3d.Texture
import dev.hivens.ui.scene3d.OrthoCamera
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shadow lies on a floor, so it is seen as a floor is. Drawn as a blot on the picture, it hung behind the soles. */
class FloorShadowTest {

    private fun seenAt(pitch: Float, yaw: Float = 0f): FigureUniforms {
        val rig = buildRig(SkinModel.Classic, legacy = false, Texture(IntArray(64 * 64), 64, 64), uvScale = 1f)
        return FigureUniforms().also { Figure(rig, SkinModel.Classic, legacy = false, 1f).place(OrthoCamera(yaw, pitch, 1f, 0f, 0f), null, 1f, it) }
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
    fun `it stays under the figure however the figure is turned, and wider the steeper it is looked at`() {
        listOf(0f, 1f, 2.5f).forEach { yaw -> assertTrue(abs(seenAt(0.6f, yaw).ground[0]) < 0.5f, "turned by $yaw") }
        assertTrue(seenAt(1.1f).ground[3] > seenAt(0.1f).ground[3] * 2)
    }
}
