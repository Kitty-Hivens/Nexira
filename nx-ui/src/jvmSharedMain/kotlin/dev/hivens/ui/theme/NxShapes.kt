package dev.hivens.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.ShapeAnswers
import dev.hivens.look.shape.api.Shape as ShapeAxis

/**
 * The corners of the kit's general roles, asked of the shape axis where the shape is drawn and set by nothing around
 * it: the tooltip, the control, the card, the sheet and the dialog.
 *
 * Corners only, as the components reading these were written for: a role the look answers in another family is drawn
 * with the axis's base answer for it, which is a corner shape.
 */
object NxShapes {
    val tooltip: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.tooltip.corners(ShapeAnswers.BASE.tooltip)
    val control: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.control.corners(ShapeAnswers.BASE.control)
    val card: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.card.corners(ShapeAnswers.BASE.card)
    val sheet: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.sheet.corners(ShapeAnswers.BASE.sheet)
    val dialog: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.dialog.corners(ShapeAnswers.BASE.dialog)
}

private fun androidx.compose.ui.graphics.Shape.corners(base: androidx.compose.ui.graphics.Shape): CornerBasedShape =
    this as? CornerBasedShape ?: base as? CornerBasedShape ?: RoundedCornerShape(0.dp)
