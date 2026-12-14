package dev.hivens.ui.nx

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk

/**
 * The mark of one choice among several: a ring, filled at its heart in [color] where [selected]. It takes no press of
 * its own: the row it stands in is what the person presses, so the whole row picks the choice.
 */
@Composable
fun NxRadio(selected: Boolean, modifier: Modifier = Modifier, color: Color = NxColor.lead()) {
    val heart by animateFloatAsState(if (selected) 1f else 0f, Motion.tap.of(), label = "radio")
    val ring = if (selected) color else NxInk.quiet
    Canvas(modifier.size(RADIO)) {
        val stroke = 2.dp.toPx()
        drawCircle(ring, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
        if (heart > 0f) drawCircle(color, radius = size.minDimension / 4 * heart)
    }
}

private val RADIO = 18.dp
