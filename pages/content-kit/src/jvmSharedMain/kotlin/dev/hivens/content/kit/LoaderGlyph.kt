package dev.hivens.content.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.launch.api.loader.MarkStroke
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * A mod loader's own logo, drawn as a path.
 *
 * Paths and not pictures. A raster is fixed at the size it was baked, so the same
 * mark beside a heading is a blur beside a chip's label, and its colour has to be
 * substituted into the source before the bitmap exists -- which means one bitmap
 * per colour per size, for a mark that is a few line segments. These are forms:
 * a 24 by 24 box, no fill, round caps and joins, and the ink is an argument.
 *
 * The forms are the projects' own. A launcher that lists what a mod runs on is
 * naming the loaders, and a swatch of colour standing in for a logo is a worse
 * answer to "is this the Fabric one" than the logo is.
 *
 * A mod loader's form is brought with it, as plain data, by the module that brings
 * the loader. What is kept here is what a catalogue lists among the loaders and no
 * module brings: the runtimes of shaders, and the game itself.
 */

/** The box every one of these is authored in. */
private const val GRID = 24f

private object ListedPaths {
    val IRIS = listOf(
        MarkStroke(
            "m22.59 12.013-3.01 3.126v4.405l.005.019-4.251-.005-2.994 3.115h-.003l-3.003-3.132H5.1l-.018.005" +
                ".005-4.424-2.994-3.116-.003-.023L5.1 8.858V4.452l-.005-.019 4.252.005 2.993-3.115h.003l3.003 3.132h4.234" +
                "l.018-.005-.005 4.425 2.994 3.115",
            2f,
        ),
        MarkStroke(
            "m17.229 12.005-1.436 1.491v2.101l.003.009-2.028-.002-1.428 1.486h-.001l-1.433-1.494H8.887l-.008.002" +
                ".002-2.11-1.428-1.486-.001-.011L8.887 10.5V8.399l-.002-.009 2.027.002 1.428-1.485h.002l1.432 1.494h2.019" +
                "l.009-.003-.003 2.11 1.428 1.486",
            2f,
        ),
    )

    val OPTIFINE = listOf(
        MarkStroke(
            "M10.985 9.205c0-1.38-1.121-2.5-2.5-2.5H7.156a2.5 2.5 0 0 0-2.5 2.5v5.59a2.5 2.5 0 0 0 2.5 2.5h1.329" +
                "c1.379 0 2.5-1.12 2.5-2.5v-5.59ZM14.793 17.295v-9.34a1.252 1.252 0 0 1 1.25-1.25h3.301M18.007 10.997h-3.214",
            2f,
        ),
    )

    val MINECRAFT = listOf(
        MarkStroke(
            "M9.504 1.132a1 1 0 01.992 0l1.75 1a1 1 0 11-.992 1.736L10 3.152l-1.254.716a1 1 0 11-.992-1.736l1.75-1z" +
                "M5.618 4.504a1 1 0 01-.372 1.364L5.016 6l.23.132a1 1 0 11-.992 1.736L4 7.723V8a1 1 0 01-2 0V6a.996.996 0 " +
                "01.52-.878l1.734-.99a1 1 0 011.364.372zm8.764 0a1 1 0 011.364-.372l1.733.99A1.002 1.002 0 0118 6v2a1 1 0 " +
                "11-2 0v-.277l-.254.145a1 1 0 11-.992-1.736l.23-.132-.23-.132a1 1 0 01-.372-1.364zm-7 4a1 1 0 011.364-.372" +
                "L10 8.848l1.254-.716a1 1 0 11.992 1.736L11 10.58V12a1 1 0 11-2 0v-1.42l-1.246-.712a1 1 0 01-.372-1.364z" +
                "M3 11a1 1 0 011 1v1.42l1.246.712a1 1 0 11-.992 1.736l-1.75-1A1 1 0 012 14v-2a1 1 0 011-1zm14 0a1 1 0 011 1v2" +
                "a1 1 0 01-.504.868l-1.75 1a1 1 0 11-.992-1.736L16 13.42V12a1 1 0 011-1zm-9.618 5.504a1 1 0 011.364-.372" +
                "l.254.145V16a1 1 0 112 0v.277l.254-.145a1 1 0 11.992 1.736l-1.735.992a.995.995 0 01-1.022 0l-1.735-.992" +
                "a1 1 0 01-.372-1.364z",
            2f,
        ),
    )
}

/** The mark of [loader], its own where a module brought it, or null where there is none, which is never a stand-in for it. */
@Composable
private fun markOf(loader: String): List<MarkStroke>? {
    val id = loader.lowercase()
    val brought = rememberScopedSource(LaunchKeys.Loaders).valueOrNull().orEmpty().firstOrNull { it.loader == id }
    return brought?.look?.mark?.ifEmpty { null } ?: listedMark(id)
}

/** `vanilla` and `minecraft` are the same answer: the game with nothing loading into it. */
private fun listedMark(id: String): List<MarkStroke>? = when (id) {
    "iris" -> ListedPaths.IRIS
    "optifine" -> ListedPaths.OPTIFINE
    "minecraft", "vanilla", "datapack" -> ListedPaths.MINECRAFT
    else -> null
}

/** Whether there is a mark of [loader]'s own to draw. */
@Composable
fun hasLoaderGlyph(loader: String): Boolean = markOf(loader) != null

/**
 * Draws [loader]'s logo at [size] in [tint], or nothing where there is no mark
 * for it. Ask [hasLoaderGlyph] first when the caller needs a fallback.
 */
@Composable
fun LoaderGlyph(
    loader: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    val strokes = markOf(loader) ?: return
    // A mark can come out of a jar, and a path in it that does not read is a line not drawn and no reason to lose the page.
    val lines = remember(strokes) {
        strokes.mapNotNull { stroke -> runCatching { PathParser().parsePathString(stroke.path).toPath() }.getOrNull()?.let { stroke to it } }
    }
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / GRID
        scale(k, k, pivot = Offset.Zero) {
            lines.forEach { (stroke, path) -> drawMarkStroke(stroke, path, tint) }
        }
    }
}

private fun DrawScope.drawMarkStroke(stroke: MarkStroke, path: Path, color: Color) {
    val style = Stroke(width = stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val m = stroke.matrix
    if (m == null || m.size != 6) {
        drawPath(path, color, style = style)
        return
    }
    // The width rides the same matrix as the path, which is how the 23 of a mark
    // drawn a thousand units wide becomes two.
    withTransform({ transform(matrixOf(m)) }) { drawPath(path, color, style = style) }
}

/** An SVG `matrix(a b c d e f)` as Compose keeps one, column by column. */
private fun matrixOf(m: List<Float>): Matrix = Matrix().apply {
    values[Matrix.ScaleX] = m[0]
    values[Matrix.SkewY] = m[1]
    values[Matrix.SkewX] = m[2]
    values[Matrix.ScaleY] = m[3]
    values[Matrix.TranslateX] = m[4]
    values[Matrix.TranslateY] = m[5]
}
