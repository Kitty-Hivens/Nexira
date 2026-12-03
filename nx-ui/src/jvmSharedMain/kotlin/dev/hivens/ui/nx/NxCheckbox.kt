package dev.hivens.ui.nx

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.hivens.look.colour.api.Colour
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk

/**
 * The mark of something switched on or off in a list of them: a box, filled in [color] with a tick where [checked]. It
 * takes no press of its own: the row it stands in is what the person presses.
 */
@Composable
fun NxCheckbox(checked: Boolean, modifier: Modifier = Modifier, color: Color = NxColor.lead()) {
    val on by animateFloatAsState(if (checked) 1f else 0f, Motion.tap.of(), label = "checkbox")
    val tick = Colour.local.current.inkOn(color)
    val edge = NxInk.quiet.copy(alpha = 0.5f)
    Canvas(modifier.size(BOX)) {
        val stroke = 2.dp.toPx()
        val corner = CornerRadius(3.dp.toPx())
        val inset = stroke / 2
        val box = Size(size.width - stroke, size.height - stroke)
        if (on < 1f) drawRoundRect(edge, Offset(inset, inset), box, corner, style = Stroke(stroke))
        if (on > 0f) {
            drawRoundRect(color.copy(alpha = color.alpha * on), Offset.Zero, size, corner)
            val path = Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.52f)
                lineTo(size.width * 0.42f, size.height * 0.70f)
                lineTo(size.width * 0.76f, size.height * 0.32f)
            }
            drawPath(path, tick.copy(alpha = on), style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private val BOX = 18.dp
