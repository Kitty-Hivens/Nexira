package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import dev.hivens.ui.scene3d.Node
import dev.hivens.ui.scene3d.OrthoCamera
import dev.hivens.ui.scene3d.Transform3
import dev.hivens.ui.scene3d.Vec3
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The boxes of one figure and the nodes that carry them, which is what [FigureShader] is told each frame.
 *
 * The rig stays what poses the figure. This reads where its nodes stand and says the same to the shader, so a pose
 * looks alike whichever of the two draws it.
 */
internal class Figure(private val rig: SkinRig, model: SkinModel, legacy: Boolean, private val uvScale: Float) {

    private class Part(val slot: Int, val node: Node, val box: Box)

    private val parts: List<Part> = partBoxes(model, legacy).entries.flatMapIndexed { at, (part, boxes) ->
        boxes.mapIndexed { layer, box -> Part(at + layer * FigureShader.SOLID, rig.node(part), box) }
    }

    /**
     * Writes where everything stands under [camera] into [into], with [cape] where one is worn, and answers with the
     * rectangle of the screen the figure and its shadow keep to.
     */
    fun place(camera: OrthoCamera, cape: Node?, capeScale: Float, into: FigureUniforms): Rect {
        into.center[0] = camera.centerX
        into.center[1] = camera.centerY
        into.scale = camera.scale
        for (slot in 0 until FigureShader.BOXES) into.reach.put(slot * 4, 1f, 1f, -1f, -1f)
        val view = Transform3.rotateX(camera.pitch) * Transform3.rotateY(camera.yaw)
        val bounds = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (part in parts) write(part.slot, view * rig.root.transform * part.node.transform, part.box, uvScale, into, bounds)
        if (cape != null) {
            val world = view * rig.root.transform * rig.node(BodyPart.Body).transform * cape.transform
            write(FigureShader.CAPE, world, CAPE_BOX, capeScale, into, bounds)
        }
        // The floor is where the lowest part touches it, turned with the figure. From below it would be in the way of
        // everything, so there it goes, and the shadow on it with it.
        val under = view.apply(floorUnder())
        into.ground.put(0, under.x, under.y, under.z, sin(camera.pitch))
        into.floorSeen = ((camera.pitch + FLOOR_GONE) / FLOOR_GONE).coerceIn(0f, 1f)
        if (into.floorSeen > 0f && into.floorShade > 0f) reachOfShadow(view * rig.root.transform, under, camera.pitch, bounds)
        return Rect(
            camera.centerX + bounds[0] * camera.scale - 1f, camera.centerY - bounds[3] * camera.scale - 1f,
            camera.centerX + bounds[2] * camera.scale + 1f, camera.centerY - bounds[1] * camera.scale + 1f,
        )
    }

    /** Widens [bounds] by where the shadow falls: every corner of the figure, followed from the light down to the floor at [under]. */
    private fun reachOfShadow(stands: Transform3, under: Vec3, pitch: Float, bounds: FloatArray) {
        val tilt = maxOf(sin(pitch), FigureShader.LEAST_TILT)
        val rise = sqrt(1f - tilt * tilt)
        val key = FigureShader.KEY
        for (part in parts) {
            if (part.slot >= FigureShader.SOLID) continue
            val m = stands * part.node.transform
            corners(part.box) { corner ->
                val p = m.apply(corner)
                val t = ((p.y - under.y) * rise + (p.z - under.z) * tilt) / (key.y * rise + key.z * tilt)
                // As soft as the shader makes it, which is how far past its own edge it still darkens.
                val soft = SOFT + 0.11f * maxOf(t, 0f)
                val x = p.x - key.x * t
                val y = p.y - key.y * t
                bounds[0] = minOf(bounds[0], x - soft); bounds[2] = maxOf(bounds[2], x + soft)
                bounds[1] = minOf(bounds[1], y - soft); bounds[3] = maxOf(bounds[3], y + soft)
            }
        }
    }

    /** The point of the floor the figure stands on that its middle is over, before any camera. */
    private fun floorUnder(): Vec3 {
        var floor = Float.MAX_VALUE
        var left = Float.MAX_VALUE; var right = -Float.MAX_VALUE
        var back = Float.MAX_VALUE; var front = -Float.MAX_VALUE
        for (part in parts) {
            val stands = rig.root.transform * part.node.transform
            corners(part.box) { corner ->
                val p = stands.apply(corner)
                floor = minOf(floor, p.y)
                left = minOf(left, p.x); right = maxOf(right, p.x)
                back = minOf(back, p.z); front = maxOf(front, p.z)
            }
        }
        return Vec3((left + right) / 2f, floor, (back + front) / 2f)
    }

    private inline fun corners(box: Box, each: (Vec3) -> Unit) {
        for (corner in 0 until 8) each(
            Vec3(
                if (corner and 1 == 0) box.x0 else box.x1,
                if (corner and 2 == 0) box.y0 else box.y1,
                if (corner and 4 == 0) box.z0 else box.z1,
            ),
        )
    }

    /**
     * A box as the shader wants it: the way back from the view into the box's own space. The transforms are turns and
     * shifts and nothing else, so the way back is the turn read by its rows.
     */
    private fun write(slot: Int, m: Transform3, box: Box, uvScale: Float, into: FigureUniforms, bounds: FloatArray) {
        val i = slot * 4
        into.ax.put(i, m.m00, m.m01, m.m02, 0f)
        into.ay.put(i, m.m10, m.m11, m.m12, 0f)
        into.az.put(i, m.m20, m.m21, m.m22, 0f)
        into.at.put(
            i,
            -(m.m00 * m.m03 + m.m10 * m.m13 + m.m20 * m.m23),
            -(m.m01 * m.m03 + m.m11 * m.m13 + m.m21 * m.m23),
            -(m.m02 * m.m03 + m.m12 * m.m13 + m.m22 * m.m23),
            if (box.layer) OVER else 0f,
        )
        into.lo.put(i, box.x0, box.y0, box.z0, uvScale)
        into.hi.put(i, box.x1, box.y1, box.z1, box.d)
        into.net.put(i, box.u, box.v, box.w, box.h)
        var left = Float.MAX_VALUE; var bottom = Float.MAX_VALUE
        var right = -Float.MAX_VALUE; var top = -Float.MAX_VALUE
        corners(box) { corner ->
            val p = m.apply(corner)
            left = minOf(left, p.x); right = maxOf(right, p.x)
            bottom = minOf(bottom, p.y); top = maxOf(top, p.y)
        }
        into.reach.put(i, left, bottom, right, top)
        bounds[0] = minOf(bounds[0], left); bounds[2] = maxOf(bounds[2], right)
        bounds[1] = minOf(bounds[1], bottom); bounds[3] = maxOf(bounds[3], top)
    }

    private fun FloatArray.put(at: Int, a: Float, b: Float, c: Float, d: Float) {
        this[at] = a; this[at + 1] = b; this[at + 2] = c; this[at + 3] = d
    }

    private companion object {
        /** How much nearer a layer counts than the part under it, so that where the two touch the layer is seen. */
        const val OVER = 0.02f
        /** How far round a foot the floor is darkened by the foot being there. */
        const val SOFT = 4f

        /** How far under the floor's level, in radians, the eye is when the shadow has gone. */
        const val FLOOR_GONE = 0.2f
    }
}
