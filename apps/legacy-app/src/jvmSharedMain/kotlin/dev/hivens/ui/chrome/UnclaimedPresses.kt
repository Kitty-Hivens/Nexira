// Feeding the window's input is the host's to do.
@file:OptIn(HostApi::class)

package dev.hivens.ui.chrome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import dev.hivens.services.HostApi
import dev.hivens.window.input.api.InputEvent
import dev.hivens.window.input.api.WindowInputs

/**
 * Tells [input] of every press nothing drawn under the pointer took, as an [InputEvent.Button] named by its button with
 * where it landed: for the window's root, around everything the window draws, its layers included.
 *
 * Heard on the last pass, after everything under the pointer has had the press, so a press a widget took stays the
 * widget's. One a taker takes is consumed, so whatever acts on the last pass after the root, a slot or a modal's catcher
 * of outside presses, leaves it alone. [modal] says whether a modal layer holds the window: the gate under a modal
 * takes no press from anybody, so a press over it reaches here untaken.
 */
fun Modifier.unclaimedPresses(input: WindowInputs, modal: () -> Boolean): Modifier = composed {
    val origin = remember { Origin() }
    val isModal by rememberUpdatedState(modal)
    onGloballyPositioned { origin.inWindow = it.positionInWindow() }
        .pointerInput(input) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    if (event.type != PointerEventType.Press) continue
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.isConsumed) continue
                    val button = event.pressedButton() ?: continue
                    val at = (origin.inWindow + change.position) / density
                    if (input.deliver(InputEvent.Button(button, modal = isModal(), at = at))) change.consume()
                }
            }
        }
}

/** Where the root stands in the window, in px, kept as it is laid out. */
private class Origin {
    var inWindow: Offset = Offset.Zero
}

/** The name [InputEvent.Button] gives the button this press came from, a finger as the primary one, or null for another. */
private fun PointerEvent.pressedButton(): String? = when {
    changes.firstOrNull()?.type == PointerType.Touch -> "primary"
    buttons.isSecondaryPressed -> "secondary"
    buttons.isTertiaryPressed -> "middle"
    buttons.isPrimaryPressed -> "primary"
    else -> null
}
