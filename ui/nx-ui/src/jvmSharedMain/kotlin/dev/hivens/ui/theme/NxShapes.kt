package dev.hivens.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.ShapeAnswers
import dev.hivens.look.shape.api.Shape as ShapeAxis

/**
 * The corners of the kit's general roles, asked of the shape axis where the shape is drawn and set by nothing around
 * it: the tooltip, the control, the card, the capsule, the sheet and the dialog.
 *
 * Corners only, as the components reading these were written for: a role the look answers in another family is drawn
 * with the axis's base answer for it, which is a corner shape.
 */
object NxShapes {
    val tooltip: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.tooltip.corners(ShapeAnswers.BASE.tooltip)
    val control: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.control.corners(ShapeAnswers.BASE.control)
    val card: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.card.corners(ShapeAnswers.BASE.card)
    val capsule: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.capsule.corners(ShapeAnswers.BASE.capsule)
    val sheet: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.sheet.corners(ShapeAnswers.BASE.sheet)
    val dialog: CornerBasedShape @Composable @ReadOnlyComposable get() = ShapeAxis.local.current.dialog.corners(ShapeAnswers.BASE.dialog)

    /**
     * The corner of a mark: a thing's own picture, or what stands in for it.
     *
     * The family the shape provider answers for a card, with the corner taken as a share of the mark's own side
     * rather than a step in points. The shape axis answers by category and never by component, and a
     * mark is a component that keeps a corner of its own for a reason: it is drawn anywhere from
     * twenty-eight points to a hundred, and one radius across that range is a soft square at the small
     * end and a barely touched corner at the large one. The share keeps a mark in step with the
     * controls and the cards beside it.
     */
    val mark: CornerBasedShape @Composable @ReadOnlyComposable get() = card.let { it.copy(MarkCorner(it.topStart)) }
}

/** The corner of a mark: the share of its side that [card], the corner of a card, takes of a side of [MARK_REFERENCE]. */
private data class MarkCorner(private val card: CornerSize) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float {
        val side = with(density) { MARK_REFERENCE.toPx() }
        return shapeSize.minDimension * card.toPx(Size(side, side), density) / side
    }
}

/** The side at which a mark is cut exactly as a card is. */
private val MARK_REFERENCE = 50.dp

private fun androidx.compose.ui.graphics.Shape.corners(base: androidx.compose.ui.graphics.Shape): CornerBasedShape =
    this as? CornerBasedShape ?: base as? CornerBasedShape ?: RoundedCornerShape(0.dp)
