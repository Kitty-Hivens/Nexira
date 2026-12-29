package dev.hivens.ui.nx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp

/**
 * A mark given as the [data] of one SVG path in a square of [side], to be drawn in the colour of a tint.
 *
 * Drawn small, its lines come out thinner than those of the glyphs beside it. [heavier] is how much is added to them, in the
 * units of the square.
 */
@Composable
fun rememberMarkPainter(data: String, side: Float = 1024f, heavier: Float = 0f): Painter = rememberVectorPainter(
    remember(data, side, heavier) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = side, viewportHeight = side)
            .addPath(addPathNodes(data), fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black).takeIf { heavier > 0f }, strokeLineWidth = heavier)
            .build()
    },
)
