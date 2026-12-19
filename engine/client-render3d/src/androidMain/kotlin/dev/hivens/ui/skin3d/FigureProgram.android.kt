package dev.hivens.ui.skin3d

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader.TileMode
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntRect

internal actual fun figureProgram(skin: ImageBitmap, cape: ImageBitmap?): FigureProgram? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AndroidFigureProgram(skin, cape) else null

// A canvas over a bitmap is drawn by the processor, and the system runs no such program there.
internal actual fun figurePicture(skin: ImageBitmap, cape: ImageBitmap?, area: IntRect, uniforms: FigureUniforms): ImageBitmap? = null

internal actual fun ImageBitmap.letGo() = Unit

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidFigureProgram(skin: ImageBitmap, cape: ImageBitmap?) : FigureProgram {
    private val program = RuntimeShader(FigureShader.SOURCE).apply {
        setInputShader("skin", nearest(skin))
        setInputShader("cape", nearest(cape ?: skin))
    }

    private fun nearest(image: ImageBitmap) = BitmapShader(image.asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP)
        .apply { filterMode = BitmapShader.FILTER_MODE_NEAREST }

    private val paint = Paint().apply { shader = program }

    override fun draw(canvas: Canvas, area: Rect, uniforms: FigureUniforms) {
        program.setFloatUniform("center", uniforms.center)
        program.setFloatUniform("scale", uniforms.scale)
        program.setFloatUniform("light", uniforms.light)
        program.setFloatUniform("floorShade", uniforms.floorShade * uniforms.floorSeen)
        program.setFloatUniform("rim", uniforms.rim)
        program.setFloatUniform("ground", uniforms.ground)
        program.setFloatUniform("frame", uniforms.frame)
        program.setFloatUniform("at", uniforms.at)
        program.setFloatUniform("ax", uniforms.ax)
        program.setFloatUniform("ay", uniforms.ay)
        program.setFloatUniform("az", uniforms.az)
        program.setFloatUniform("lo", uniforms.lo)
        program.setFloatUniform("hi", uniforms.hi)
        program.setFloatUniform("net", uniforms.net)
        program.setFloatUniform("reach", uniforms.reach)
        // Set again once the numbers are in, since a paint keeps the shader as it was when it was given.
        paint.shader = program
        canvas.nativeCanvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
    }

    override fun close() = Unit
}
