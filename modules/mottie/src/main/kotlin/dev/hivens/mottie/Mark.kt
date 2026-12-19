package dev.hivens.mottie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Data
import org.jetbrains.skia.Paint
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength

/** A mark that came as a document, the logo of a loader among them, drawn whole in [tint], and a plain label where it cannot be read. */
@Composable
fun Mark(svg: String, size: Dp, tint: Color) {
    val mark = remember(svg) { document(svg) } ?: return Icon("sell", size, tint = tint)
    Canvas(Modifier.size(size)) {
        mark.setContainerSize(this.size.width, this.size.height)
        mark.root?.let { root ->
            root.width = SVGLength(this.size.width)
            root.height = SVGLength(this.size.height)
        }
        // The document is inked by whoever wrote it, so the layer takes the colour and not the strokes.
        drawIntoCanvas { canvas ->
            Paint().use { paint ->
                paint.colorFilter = ColorFilter.makeBlend(tint.toArgb(), BlendMode.SRC_IN)
                canvas.skiaCanvas.saveLayer(null, paint)
                mark.render(canvas.skiaCanvas)
                canvas.skiaCanvas.restore()
            }
        }
    }
}

/**
 * [svg] as a document with something in it, or null. Two of the catalogue's marks end their first tag with a sign too
 * many, `"]>` and `"\\>`, which a browser overlooks and Skia does not: it answers a document with nothing in it.
 */
internal fun document(svg: String): SVGDOM? =
    runCatching { SVGDOM(Data.makeFromBytes(svg.replace(STRAY, ">").encodeToByteArray())) }.getOrNull()?.takeIf { it.root != null }

private val STRAY = Regex("""(?<=")[\]\\]\s*>""")
