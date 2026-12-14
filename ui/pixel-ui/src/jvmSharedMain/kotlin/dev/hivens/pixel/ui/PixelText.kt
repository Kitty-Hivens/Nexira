package dev.hivens.pixel.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp as mixColours
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Places the element with its top edge's middle at [x], [y] in the parent's pixels. */
fun Modifier.centredAt(x: Float, y: Float): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place((x - placeable.width / 2f).roundToInt(), y.roundToInt()) }
}

/** A text size of [px] screen pixels, at the person's text scale of one, which grows it where they set it larger. */
fun Density.px(px: Float): TextUnit = (px / density).sp

/** A hard shadow one art pixel down and to the right, as pixel text carries it. */
fun shadowOf(scale: Int): Shadow = Shadow(SHADOW, Offset(scale * 0.66f, scale * 0.66f), 0f)

/** [a] moved towards [b] by [t], held between the two. */
fun lerp(a: Color, b: Color, t: Float): Color = mixColours(a, b, t.coerceIn(0f, 1f))

/** The colour of pixel text's hard shadow. */
val SHADOW: Color = Color(0xD20A0814)
