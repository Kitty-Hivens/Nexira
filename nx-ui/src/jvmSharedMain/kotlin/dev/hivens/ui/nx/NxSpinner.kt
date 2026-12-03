package dev.hivens.ui.nx

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.theme.NxColor

/**
 * Something is under way and nobody can say how far along: an arc that turns, in [color], the lead by default, as
 * [strokeWidth] thick. The size is the [modifier]'s, 40 dp where it gives none.
 *
 * Drawn by Material's indicator with every value given here, so nothing of a Material theme is read.
 */
@Composable
fun NxSpinner(
    modifier: Modifier = Modifier,
    color: Color = NxColor.lead(),
    strokeWidth: Dp = 4.dp,
) {
    CircularProgressIndicator(
        modifier = modifier,
        color = color,
        strokeWidth = strokeWidth,
        trackColor = Color.Transparent,
        strokeCap = StrokeCap.Square,
    )
}
