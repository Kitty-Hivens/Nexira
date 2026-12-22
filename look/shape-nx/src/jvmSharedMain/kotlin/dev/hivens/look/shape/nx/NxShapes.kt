package dev.hivens.look.shape.nx

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.PlateOutline
import dev.hivens.look.shape.api.ShapeAnswers

/**
 * nx's corners as the shape axis's answers: what the nx shape provider answers, and what previews
 * and tests draw in. Made once, so a role is the same value wherever it is read.
 */
fun nxShapeAnswers(): ShapeAnswers = NxShape.ANSWERS

/**
 * The nx corners: nearly square, so plates that stand in a row read as one band and a picture keeps its
 * edges. A control, a card and a menu are cut alike, a sheet and a dialog a little more since they stand
 * over the page, and what is as small as a tooltip or a scrollbar least of all. Corners do not grow with
 * what they round, and only what is round by nature is.
 */
private object NxShape {
    val ANSWERS: ShapeAnswers = ShapeAnswers.build {
        control = RoundedCornerShape(4.dp)
        card = RoundedCornerShape(4.dp)
        capsule = RoundedCornerShape(50)
        indicator = RectangleShape
        menu = RoundedCornerShape(4.dp)
        tooltip = RoundedCornerShape(2.dp)
        sheet = RoundedCornerShape(6.dp)
        dialog = RoundedCornerShape(8.dp)
        thumb = RoundedCornerShape(2.dp)
        // A widget's plate rounds like a card, as a literal of its own rather than the card's answer.
        plate = PlateOutline(corner = 4.dp, smoothing = 0f, pointRounding = 0f)
    }
}
