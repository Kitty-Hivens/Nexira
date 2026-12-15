package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap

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

    val SOURCE: String = """
        uniform shader skin;
        uniform shader cape;
        uniform float2 center;
        uniform float scale;
        uniform float light;
        uniform float floorShade;
        uniform float4 rim;
        uniform float4 ground;
        uniform float4 at[$BOXES];
        uniform float4 ax[$BOXES];
        uniform float4 ay[$BOXES];
        uniform float4 az[$BOXES];
        uniform float4 lo[$BOXES];
        uniform float4 hi[$BOXES];
        uniform float4 net[$BOXES];
        uniform float4 reach[$BOXES];

        const float FAR = -1.0e6;
        const float3 KEY = float3(-0.38, 0.52, 0.765);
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

        float4 lit(float2 v, float4 colour, float4 face) {
            if (face.w <= FAR) {
                float2 g = (v - ground.xy) / ground.zw;
                float s = 1.0 - smoothstep(0.0, 1.0, length(g));
                return float4(0, 0, 0, floorShade * light * s * s);
            }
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
    val ground = FloatArray(4)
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
