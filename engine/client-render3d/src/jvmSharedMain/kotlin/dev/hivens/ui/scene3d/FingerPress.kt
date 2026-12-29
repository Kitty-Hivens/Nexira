package dev.hivens.ui.scene3d

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Takes the press of a finger that lands here, which may rest before it turns the view: whatever lies around would have it
 * for a press nobody took. The press of a mouse is left, since its other buttons mean something else. Put it ahead of the
 * gestures of the view: the innermost has a press first, and a double tap wants one nobody took.
 */
internal fun Modifier.takesFingers(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type == PointerType.Touch) down.consume()
    }
}
