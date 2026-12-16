package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntRect
import dev.hivens.ui.scene3d.OrthoCamera
import dev.hivens.ui.scene3d.Vec3

/**
 * The player figure drawn by the GPU: one ray for each sample of a pixel against the boxes the figure is made of.
 *
 * A figure is thirteen boxes at most, so the nearest one under a pixel is found by asking each of them, and there is
 * no depth buffer to keep, no picture to make of a frame and nothing to hand to the GPU but where the boxes stand.
 * The projection is orthographic, which makes every ray parallel and its way through a box a pair of divisions.
 *
 * The layer over the skin is cut out, never blended: where its texel is absent the ray goes on to the wall behind,
 * and then to whatever box is further in. That is how the game draws it.
 */
internal object FigureShader {

    /** Six parts with two boxes each, and the cape. */
    const val BOXES: Int = 13

    /** Where the cape stands among the boxes. It is the one that wears another texture. */
    const val CAPE: Int = BOXES - 1

    /** The parts' own boxes come first, since they are what throws a shadow: they have no holes in them. */
    const val SOLID: Int = 6

    /** Where the light comes from, as the eye sees it: above, from the left and a little from behind the eye. */
    val KEY = Vec3(-0.38f, 0.52f, 0.765f)

    /** The least the floor is tilted towards the eye, so that from the side it is a strip and not a line nobody sees. */
    const val LEAST_TILT: Float = 0.14f

    val SOURCE: String = """
        uniform shader skin;
        uniform shader cape;
        uniform float2 center;
        uniform float scale;
        uniform float light;
        uniform float floorShade;
        uniform float4 rim;
        uniform float4 ground;
        uniform float4 frame;
        uniform float4 at[$BOXES];
        uniform float4 ax[$BOXES];
        uniform float4 ay[$BOXES];
        uniform float4 az[$BOXES];
        uniform float4 lo[$BOXES];
        uniform float4 hi[$BOXES];
        uniform float4 net[$BOXES];
        uniform float4 reach[$BOXES];

        const float FAR = -1.0e6;
        const float3 KEY = float3(${KEY.x}, ${KEY.y}, ${KEY.z});
        const float3 BACK = float3(0.80, 0.34, -0.49);
        const float3 OVERHEAD = float3(0.0, 0.80, 0.60);
        // How near two parts of one layer have to be for the first of them to be the one seen. A sleeve and a jacket
        // stand out by the same half texel, so where they meet their fronts lie in one plane, and a figure that so
        // much as breathes brings now the one and now the other forward: the seam flickered. A breath moves them by
        // a fifth of a texel, and this is past that.
        const float HOLD = 0.35;

        float4 texel(float3 p, float3 side, float4 low, float4 high, float4 n, bool isCape) {
            float3 f = clamp((p - low.xyz) / (high.xyz - low.xyz), 0.0, 1.0);
            float w = n.z; float h = n.w; float d = high.w;
            float2 from; float2 size; float2 in01;
            if (side.z > 0.5)       { from = float2(d, d);             size = float2(w, h); in01 = float2(f.x, 1.0 - f.y); }
            else if (side.z < -0.5) { from = float2(d + w + d, d);     size = float2(w, h); in01 = float2(1.0 - f.x, 1.0 - f.y); }
            else if (side.x < -0.5) { from = float2(0.0, d);           size = float2(d, h); in01 = float2(f.z, 1.0 - f.y); }
            else if (side.x > 0.5)  { from = float2(d + w, d);         size = float2(d, h); in01 = float2(1.0 - f.z, 1.0 - f.y); }
            else if (side.y > 0.5)  { from = float2(d, 0.0);           size = float2(w, d); in01 = float2(f.x, f.z); }
            else                    { from = float2(d + w, 0.0);       size = float2(w, d); in01 = float2(f.x, f.z); }
            float k = low.w;
            float2 uv = (n.xy + from + clamp(in01 * size, float2(0.02), size - 0.02)) * k;
            return isCape ? float4(cape.eval(uv)) : float4(skin.eval(uv));
        }

        float3 smallest(float3 v) {
            return v.x <= v.y && v.x <= v.z ? float3(1, 0, 0) : (v.y <= v.z ? float3(0, 1, 0) : float3(0, 0, 1));
        }

        // How much a part close in front keeps the light off, as the chin does the neck. It fades with the way to that
        // part, so it lies where two parts meet and never falls across the figure as a patch with an edge of its own.
        float shadow(float3 v) {
            float most = 0.0;
            for (int i = 0; i < $SOLID; i++) {
                float3 o = at[i].xyz + v.x * ax[i].xyz + v.y * ay[i].xyz + v.z * az[i].xyz;
                float3 d = OVERHEAD.x * ax[i].xyz + OVERHEAD.y * ay[i].xyz + OVERHEAD.z * az[i].xyz;
                d += (1.0 - step(1.0e-5, abs(d))) * 1.0e-5;
                float3 a = (lo[i].xyz - o) / d;
                float3 b = (hi[i].xyz - o) / d;
                float3 near = min(a, b); float3 far = max(a, b);
                float t0 = max(near.x, max(near.y, near.z));
                float t1 = min(far.x, min(far.y, far.z));
                if (t1 > t0 && t0 > 0.02) most = max(most, 1.0 - smoothstep(0.0, 3.5, t0));
            }
            return most;
        }

        // What a ray meets first: the colour there, and which way the surface looks with how near it is.
        float4 meet(float2 v, out float4 face) {
            float best = FAR;
            bool bestOver = false;
            float4 colour = float4(0);
            face = float4(0, 0, 0, FAR);
            for (int i = 0; i < $BOXES; i++) {
                // Most of the boxes are nowhere near the pixel, and this is all that is asked of those.
                if (v.x < reach[i].x || v.y < reach[i].y || v.x > reach[i].z || v.y > reach[i].w) continue;
                float3 o = at[i].xyz + v.x * ax[i].xyz + v.y * ay[i].xyz;
                float3 d = az[i].xyz;
                d += (1.0 - step(1.0e-5, abs(d))) * 1.0e-5;
                float3 a = (lo[i].xyz - o) / d;
                float3 b = (hi[i].xyz - o) / d;
                float3 front = max(a, b);
                float3 rear = min(a, b);
                float tn = min(front.x, min(front.y, front.z));
                float tf = max(rear.x, max(rear.y, rear.z));
                if (tn < tf) continue;
                float over = at[i].w;
                bool isCape = i == $CAPE;
                float ahead = best > FAR && bestOver == (over > 0.0) ? HOLD : 0.0;
                if (tn + over > best + ahead) {
                    float3 side = smallest(front) * sign(d);
                    float4 c = texel(o + tn * d, side, lo[i], hi[i], net[i], isCape);
                    if (c.a > 0.04) {
                        best = tn + over; bestOver = over > 0.0; colour = c;
                        face = float4(dot(side, ax[i].xyz), dot(side, ay[i].xyz), dot(side, az[i].xyz), tn);
                        continue;
                    }
                }
                if (tf + over > best + ahead) {
                    float3 side = -smallest(-rear) * sign(d);
                    float4 c = texel(o + tf * d, side, lo[i], hi[i], net[i], isCape);
                    if (c.a > 0.04) {
                        best = tf + over; bestOver = over > 0.0; colour = c;
                        face = float4(-dot(side, ax[i].xyz), -dot(side, ay[i].xyz), -dot(side, az[i].xyz), tf);
                    }
                }
            }
            return colour;
        }

        float toBox(float3 p, float4 low, float4 high) {
            float3 q = abs(p - 0.5 * (low.xyz + high.xyz)) - 0.5 * (high.xyz - low.xyz);
            return length(max(q, 0.0)) + min(max(q.x, max(q.y, q.z)), 0.0);
        }

        // What the figure keeps off the floor. From the point of the floor this pixel sees a ray goes to the light, and
        // how near it passes to a part says how much of the light that part takes: softer the higher the part is, as a
        // light with a size to it does. Apart from that the floor darkens close under whatever stands on it.
        float dark(float2 v) {
            float tilt = max(ground.w, $LEAST_TILT);
            float3 p = float3(v, ground.z - (v.y - ground.y) * sqrt(1.0 - tilt * tilt) / tilt);
            float thrown = 0.0;
            float close = 0.0;
            for (int i = 0; i < $SOLID; i++) {
                float3 o = at[i].xyz + p.x * ax[i].xyz + p.y * ay[i].xyz + p.z * az[i].xyz;
                float3 d = KEY.x * ax[i].xyz + KEY.y * ay[i].xyz + KEY.z * az[i].xyz;
                d += (1.0 - step(1.0e-5, abs(d))) * 1.0e-5;
                float3 a = (lo[i].xyz - o) / d;
                float3 b = (hi[i].xyz - o) / d;
                float3 in3 = min(a, b); float3 out3 = max(a, b);
                float t = max(0.5 * (max(in3.x, max(in3.y, in3.z)) + min(out3.x, min(out3.y, out3.z))), 0.0);
                float soft = 0.5 + 0.11 * t;
                float taken = 1.0 - smoothstep(-soft, soft, toBox(o + t * d, lo[i], hi[i]));
                thrown = max(thrown, taken * (1.0 - 0.55 * smoothstep(0.0, 34.0, t)));
                close = max(close, 1.0 - smoothstep(0.0, 4.0, toBox(o, lo[i], hi[i])));
            }
            // It may reach further than the view does, and is gone by the view's edge rather than cut off along it.
            float2 left = min(v - frame.xy, frame.zw - v);
            float inside = smoothstep(0.0, 5.0, left.x) * smoothstep(0.0, 2.0, left.y);
            return inside * (1.0 - (1.0 - 0.75 * thrown) * (1.0 - 0.7 * close * close));
        }

        float4 lit(float2 v, float4 colour, float4 face) {
            if (face.w <= FAR) return float4(0, 0, 0, floorShade > 0.0 ? floorShade * light * dark(v) : 0.0);
            float3 c = colour.rgb / colour.a;
            float3 normal = face.xyz;
            float key = max(dot(normal, KEY), 0.0);
            float fill = 0.70 + 0.05 * normal.y;
            // Only what is turned away takes the light from behind, or it washes over the front of the figure.
            float edge = pow(clamp(1.0 - normal.z, 0.0, 1.0), 2.0) * max(dot(normal, BACK), 0.0);
            float lost = light > 0.0 ? 0.30 * shadow(float3(v, face.w) + normal * 0.05) : 0.0;
            float3 bright = c * (min(fill + 0.42 * key, 1.0) - lost) + rim.rgb * rim.a * edge * (0.45 + 0.55 * c);
            return float4(mix(c, min(bright, 1.0), light), 1.0);
        }

        half4 main(float2 p) {
            float2 v = float2(p.x - center.x, center.y - p.y) / scale;
            float2 one = float2(0.125, 0.375) / scale;
            float2 two = float2(0.375, -0.125) / scale;
            float4 f0; float4 f1;
            float4 c0 = meet(v - one, f0);
            float4 c1 = meet(v + one, f1);
            float4 first = lit(v - one, c0, f0);
            // Two samples across the pixel that met one flat colour are its middle, which is nearly all of a figure
            // and all of the emptiness round it. Only an edge is worth the other two.
            float3 turned = abs(f0.xyz - f1.xyz);
            if (c0 == c1 && turned.x + turned.y + turned.z < 0.01) return half4(first);
            float4 f2; float4 f3;
            float4 c2 = meet(v - two, f2);
            float4 c3 = meet(v + two, f3);
            return half4(0.25 * (first + lit(v + one, c1, f1) + lit(v - two, c2, f2) + lit(v + two, c3, f3)));
        }
    """.trimIndent()
}

/** What the figure is drawn with: where its boxes stand, and what lights them. Filled anew for each frame. */
internal class FigureUniforms {
    val center = FloatArray(2)
    var scale = 1f
    /** One for a lit figure, nought for the texture's bare colours. */
    var light = 1f
    /** How dark the shadow under the feet is at its middle. */
    var floorShade = 0.55f
    /** How much of the floor is seen: all of it from above, none from below. */
    var floorSeen = 1f
    val rim = FloatArray(4)
    /** The point of the floor under the middle of the figure, and how far the floor is tilted towards the eye. */
    val ground = FloatArray(4)
    /** The edges of the view the figure is drawn in, in the figure's own measure: left, bottom, right, top. */
    val frame = floatArrayOf(-1000f, -1000f, 1000f, 1000f)

    /** Says what the view of [width] by [height] pixels shows through [camera]. */
    fun frameOf(camera: OrthoCamera, width: Float, height: Float) {
        frame[0] = -camera.centerX / camera.scale
        frame[1] = (camera.centerY - height) / camera.scale
        frame[2] = (width - camera.centerX) / camera.scale
        frame[3] = camera.centerY / camera.scale
    }
    val at = FloatArray(FigureShader.BOXES * 4)
    val ax = FloatArray(FigureShader.BOXES * 4)
    val ay = FloatArray(FigureShader.BOXES * 4)
    val az = FloatArray(FigureShader.BOXES * 4)
    val lo = FloatArray(FigureShader.BOXES * 4)
    val hi = FloatArray(FigureShader.BOXES * 4)
    val net = FloatArray(FigureShader.BOXES * 4)
    /** What each box covers of the view: left, bottom, right, top. Nothing at all for a box that is not there. */
    val reach = FloatArray(FigureShader.BOXES * 4)
}

/** One figure's program with the textures it wears. */
internal interface FigureProgram {
    /** Draws the figure as [uniforms] say it stands, inside [area] of [canvas] and nowhere else. */
    fun draw(canvas: Canvas, area: Rect, uniforms: FigureUniforms)

    fun close()
}

/** The program for a figure in [skin] and [cape], or null where this system runs none, see [FigureShader]. */
internal expect fun figureProgram(skin: ImageBitmap, cape: ImageBitmap?): FigureProgram?

/**
 * The figure as [uniforms] say it stands, drawn once into a picture of [area], or null where the system runs its program
 * on the GPU alone. Off the thread that draws, since the processor takes its time over it.
 */
internal expect fun figurePicture(skin: ImageBitmap, cape: ImageBitmap?, area: IntRect, uniforms: FigureUniforms): ImageBitmap?

/** Gives back what a picture of [figurePicture] holds, once nothing will draw it again. */
internal expect fun ImageBitmap.letGo()
