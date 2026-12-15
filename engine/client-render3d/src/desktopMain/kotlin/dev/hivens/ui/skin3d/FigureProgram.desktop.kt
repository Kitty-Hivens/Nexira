package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Rect as SkRect

/** Compiled once, since every figure runs the same program and differs in what it is given. */
private val effect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(FigureShader.SOURCE) }

internal actual fun figureProgram(skin: ImageBitmap, cape: ImageBitmap?): FigureProgram? = SkiaFigureProgram(skin, cape)

private class SkiaFigureProgram(skin: ImageBitmap, cape: ImageBitmap?) : FigureProgram {
    private val textures = listOf(skin, cape ?: skin).map {
        it.asSkiaBitmap().makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.DEFAULT)
    }
    private val builder = RuntimeShaderBuilder(effect).apply {
        child("skin", textures[0])
        child("cape", textures[1])
    }

    private val paint = Paint()

    override fun draw(canvas: Canvas, area: Rect, uniforms: FigureUniforms) {
        builder.uniform("center", uniforms.center[0], uniforms.center[1])
        builder.uniform("scale", uniforms.scale)
        builder.uniform("light", uniforms.light)
        builder.uniform("floorShade", uniforms.floorShade * uniforms.floorSeen)
        with(uniforms.rim) { builder.uniform("rim", this[0], this[1], this[2], this[3]) }
        with(uniforms.ground) { builder.uniform("ground", this[0], this[1], this[2], this[3]) }
        with(uniforms.frame) { builder.uniform("frame", this[0], this[1], this[2], this[3]) }
        builder.uniform("at", uniforms.at)
        builder.uniform("ax", uniforms.ax)
        builder.uniform("ay", uniforms.ay)
        builder.uniform("az", uniforms.az)
        builder.uniform("lo", uniforms.lo)
        builder.uniform("hi", uniforms.hi)
        builder.uniform("net", uniforms.net)
        builder.uniform("reach", uniforms.reach)
        // What is recorded holds the shader by a count of its own, so closing takes nothing from the drawing.
        builder.makeShader().use { shader ->
            paint.shader = shader
            canvas.skiaCanvas.drawRect(SkRect(area.left, area.top, area.right, area.bottom), paint)
            paint.shader = null
        }
    }

    override fun close() {
        paint.close()
        builder.close()
        textures.forEach { it.close() }
    }
}
