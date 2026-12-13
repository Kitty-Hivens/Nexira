package dev.hivens.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import dev.hivens.look.shape.api.Shape

/** How the shape axis outlines a widget's plate, see [dev.hivens.look.shape.api.PlateOutline]. */
typealias PlateOutline = dev.hivens.look.shape.api.PlateOutline

/**
 * The plate outline the shape axis answers here: what a widget's own plate takes where its node
 * leaves a field unsaid. See [dev.hivens.look.shape.api.ShapeAnswers.plate].
 */
val plateOutline: PlateOutline
    @Composable @ReadOnlyComposable
    get() = Shape.plate
