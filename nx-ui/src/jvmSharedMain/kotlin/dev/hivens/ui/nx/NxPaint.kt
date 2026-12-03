package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.LocalInk
import dev.hivens.look.colour.api.currentInk

/**
 * A fill of one colour in [shape], raised by [shadowElevation], with what it holds drawn in [contentColor] or the ink
 * that reads on [color]: a chip being dragged, a handle, a toast. Not a plane of the look, which [dev.hivens.ui.surface.NxSurface]
 * is: a colour the caller chose, painted.
 */
@Composable
fun NxPaint(
    color: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    contentColor: Color = Color.Unspecified,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit = {},
) {
    val ink = contentColor.takeOrElse { if (color.alpha > 0f) Colour.local.current.inkOn(color) else currentInk() }
    Box(
        modifier = modifier
            .then(if (shadowElevation > 0.dp) Modifier.shadow(shadowElevation, shape, clip = false) else Modifier)
            .clip(shape)
            .background(color, shape),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalInk provides ink, content = content)
    }
}
