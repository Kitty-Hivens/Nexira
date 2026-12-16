package dev.hivens.ui.skin3d

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import dev.hivens.ui.render3d.Texture
import dev.hivens.ui.render3d.downsample
import dev.hivens.ui.render3d.rasterize
import dev.hivens.ui.scene3d.OrthoCamera
import dev.hivens.ui.scene3d.collectTriBatches
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Rect as SkRect
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The figure the shader draws against the one the rasterizer draws. The rasterizer is the older and the plainer of
 * the two, so with the light off it is the judge of where every texel belongs.
 */
@Tag("integration")
class FigureShaderTest {

    @Test
    fun `an unlit figure is the rasterizer's, in every pose and from every side`() {
        val skin = syntheticSkin()
        val worst = StringBuilder()
        for ((model, legacy) in listOf(SkinModel.Classic to false, SkinModel.Slim to false, SkinModel.Classic to true)) {
            for ((name, pose) in poses) for (yaw in listOf(0f, 0.5f, 2.2f, -1.1f)) for (pitch in listOf(0.08f, -0.6f)) {
                val drawn = shaderPixels(skin, model, legacy, pose, yaw, pitch, light = 0f)
                val judged = rasterPixels(skin, model, legacy, pose, yaw, pitch)
                val off = drawn.indices.count { far(drawn[it], judged[it]) }
                val covered = judged.count { it ushr 24 > 0 }
                if (off > covered * ALLOWED) worst.appendLine("$model legacy=$legacy $name yaw=$yaw pitch=$pitch: $off of $covered")
            }
        }
        assertTrue(worst.isEmpty(), "the two figures differ:\n$worst")
    }

    private val poses = mapOf(
        "stand" to Pose.IDENTITY, "wave" to Poses.Wave, "sit" to Poses.Sit, "cover" to Poses.FaceCover,
        "walk" to Cycles.walk().poseAt(225),
    )

    /** Opaque pixels that are another colour, and not merely an edge the two sampled at different points. */
    private fun far(a: Int, b: Int): Boolean {
        fun c(v: Int, s: Int) = (v ushr s) and 0xFF
        if (c(a, 24) < 255 || c(b, 24) < 255) return abs(c(a, 24) - c(b, 24)) > 140
        return maxOf(abs(c(a, 16) - c(b, 16)), abs(c(a, 8) - c(b, 8)), abs(c(a, 0) - c(b, 0))) > 90
    }

    private fun camera(yaw: Float, pitch: Float) = OrthoCamera(yaw, pitch, minOf(H / 42f, W / 22f), W / 2f, H / 2f)

    private fun rasterPixels(skin: Texture, model: SkinModel, legacy: Boolean, pose: Pose, yaw: Float, pitch: Float): IntArray {
        val rig = buildRig(model, legacy, skin).also { it.apply(pose) }
        val c = camera(yaw, pitch)
        val batches = collectTriBatches(rig.root, c.yaw, c.pitch, c.scale * 4, c.centerX * 4, c.centerY * 4)
        return downsample(rasterize(batches, W * 4, H * 4), W * 4, H * 4, 4)
    }

    private fun shaderPixels(skin: Texture, model: SkinModel, legacy: Boolean, pose: Pose, yaw: Float, pitch: Float, light: Float): IntArray {
        val rig = buildRig(model, legacy, skin).also { it.apply(pose) }
        val uniforms = FigureUniforms().also { it.light = light }
        Figure(rig, model, legacy, 1f).place(camera(yaw, pitch), null, 1f, uniforms)
        return paint(skin.toBitmap(), uniforms, W, H)
    }

    private fun paint(skin: ImageBitmap, uniforms: FigureUniforms, w: Int, h: Int): IntArray {
        val program = checkNotNull(figureProgram(skin, null))
        val surface = Surface.makeRaster(ImageInfo.makeN32(w, h, ColorAlphaType.PREMUL))
        program.draw(surface.canvas.asComposeCanvas(), Rect(0f, 0f, w.toFloat(), h.toFloat()), uniforms)
        program.close()
        val bitmap = Bitmap().also { it.allocPixels(ImageInfo.makeN32(w, h, ColorAlphaType.PREMUL)) }
        surface.readPixels(bitmap, 0, 0)
        return IntArray(w * h) { bitmap.getColor(it % w, it / w) }
    }

    private fun Texture.toBitmap(): ImageBitmap {
        val bytes = ByteBuffer.allocate(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asIntBuffer().put(pixels)
        return Image.makeRaster(ImageInfo.makeN32(width, height, ColorAlphaType.UNPREMUL), bytes.array(), width * 4).toComposeImageBitmap()
    }

    private fun syntheticSkin(): Texture {
        val rnd = Random(42)
        val px = IntArray(64 * 64) { (0xFF shl 24) or rnd.nextInt(0x1000000) }
        for (y in 0 until 16) for (x in 32 until 64) if ((x + y) % 2 == 0) px[y * 64 + x] = 0
        for (y in 32 until 64) for (x in 0 until 64) if ((x / 3 + y / 2) % 3 == 0) px[y * 64 + x] = 0
        return Texture(px, 64, 64)
    }

    /**
     * Where two surfaces stand in one place the nearer of them changes with every breath, and the seam flickers. Each
     * part is one flat colour here, so nothing can change inside it and only a seam or an outline is left to.
     */
    @Test
    fun `a breathing figure does not flicker at its seams`() {
        val skin = flatSkin()
        val w = 176; val h = 336
        val rig = buildRig(SkinModel.Classic, false, skin, 1f)
        val figure = Figure(rig, SkinModel.Classic, false, 1f)
        val uniforms = FigureUniforms().also { it.light = 0f }
        val bitmap = skin.toBitmap()
        val idle = Cycles.idle()
        val changed = IntArray(w * h)
        var before: IntArray? = null
        for (step in 0 until 40) {
            rig.apply(idle.poseAt(step * 180L))
            figure.place(OrthoCamera(0.42f, 0.1f, h / 42f, w / 2f, h / 2f), null, 1f, uniforms)
            val now = paint(bitmap, uniforms, w, h)
            before?.let { b -> for (i in now.indices) if (apart(now[i], b[i]) > 60) changed[i]++ }
            before = now
        }
        val worst = changed.count { it >= 3 }
        println("FLICKER $worst")
        assertTrue(worst < SEAM_PIXELS, "$worst pixels change over and over while the figure only breathes")
    }

    /** Every part, and the layer over it, in a colour of its own. */
    private fun flatSkin(): Texture {
        val px = IntArray(64 * 64)
        val colours = intArrayOf(0xFFE04040.toInt(), 0xFF40C040.toInt(), 0xFF4060E0.toInt(), 0xFFE0C040.toInt(), 0xFFC040C0.toInt(), 0xFF40C0C0.toInt())
        partBoxes(SkinModel.Classic, false).values.forEachIndexed { part, boxes ->
            for (box in boxes) for (y in 0 until (box.d + box.h).toInt()) for (x in 0 until (2 * (box.w + box.d)).toInt()) {
                px[(box.v.toInt() + y) * 64 + box.u.toInt() + x] = colours[part]
            }
        }
        return Texture(px, 64, 64)
    }

    private fun apart(a: Int, b: Int): Int = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))

    /** Pictures to look at, written only where a skin is named: -Dnexira.probe.skin=file.png */
    @Test
    fun `pictures of the figure`() {
        val file = System.getProperty("nexira.probe.skin")?.let(::File) ?: return
        val image = Image.makeFromEncoded(file.readBytes())
        val bitmap = Bitmap.makeFromImage(image)
        val texture = Texture(IntArray(image.width * image.height) { bitmap.getColor(it % image.width, it / image.width) }, image.width, image.height)
        val model = guessModel(texture.width, texture.height) { x, y -> bitmap.getColor(x, y) ushr 24 }
        val k = texture.width / 64f
        val w = 420; val h = 720
        val shown = listOf(Poses.Stand to 0.5f, Poses.Stand to 0.5f, Poses.Wave to -0.4f, Cycles.walk().poseAt(225) to 0.8f, Poses.Sit to 0.6f)
        val sheet = Surface.makeRasterN32Premul(w * shown.size, h)
        sheet.canvas.clear(0xFF191919.toInt())
        shown.forEachIndexed { at, (pose, yaw) ->
            val rig = buildRig(model, texture.height <= texture.width / 2, texture, k).also { it.apply(pose) }
            val camera = OrthoCamera(yaw, 0.12f, minOf(h / 42f, w / 22f), w / 2f, h / 2f)
            val uniforms = FigureUniforms().also { it.light = if (at == 0) 0f else 1f; floatArrayOf(0.73f, 0.53f, 1f, 0.9f).copyInto(it.rim) }
            Figure(rig, model, texture.height <= texture.width / 2, k).place(camera, null, 1f, uniforms)
            val program = checkNotNull(figureProgram(image.toComposeImageBitmap(), null))
            sheet.canvas.save()
            sheet.canvas.translate(w * at.toFloat(), 0f)
            sheet.canvas.clipRect(SkRect.makeWH(w.toFloat(), h.toFloat()))
            program.draw(sheet.canvas.asComposeCanvas(), Rect(0f, 0f, w.toFloat(), h.toFloat()), uniforms)
            sheet.canvas.restore()
        }
        File("build/render").mkdirs()
        File("build/render/figure.png").writeBytes(sheet.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private companion object {
        const val W = 120
        const val H = 200
        /** The skin here is noise and each texel an edge, where the two take their samples at different points. */
        const val ALLOWED = 0.03

        /** Outlines a breath moves by a pixel and back. A seam that fights is a strip of thousands. */
        const val SEAM_PIXELS = 1000
    }
}
