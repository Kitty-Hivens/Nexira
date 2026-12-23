package dev.hivens.look.shape.rounded

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.PlateOutline
import dev.hivens.look.shape.api.ShapeAnswers

/** The rounded corners as the shape axis's answers. Made once, so a role is the same value wherever it is read. */
fun roundedShapeAnswers(): ShapeAnswers = Rounded.ANSWERS

/**
 * Soft corners. A control is cut tighter than the card it sits on, a menu rounds as a card does, a sheet and a dialog
 * round more than anything in the flow, and a tooltip least of all. Corners do not grow with what they round.
 */
private object Rounded {
    val ANSWERS: ShapeAnswers = ShapeAnswers.build {
        control = RoundedCornerShape(8.dp)
        card = RoundedCornerShape(12.dp)
        capsule = RoundedCornerShape(50)
        indicator = RectangleShape
        menu = RoundedCornerShape(12.dp)
        tooltip = RoundedCornerShape(4.dp)
        sheet = RoundedCornerShape(16.dp)
        dialog = RoundedCornerShape(24.dp)
        // The scrollbar agrees with the controls beside it.
        thumb = RoundedCornerShape(8.dp)
        plate = PlateOutline(corner = 12.dp, smoothing = 0f, pointRounding = 0f)
    }
}
