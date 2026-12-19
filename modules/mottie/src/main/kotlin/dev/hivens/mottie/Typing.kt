package dev.hivens.mottie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager

/** A field that can be typed in, and where in the window it is. */
internal class Field { var at: Rect = Rect.Zero }

/** The field that is typed in now. */
internal class Typing { var into: Field? = null }

internal val LocalTyping = staticCompositionLocalOf { Typing() }

/** Every field that is typed in carries this, so that a press beside it can let go of the keyboard. */
@Composable
internal fun Modifier.typedIn(): Modifier {
    val typing = LocalTyping.current
    val field = remember { Field() }
    DisposableEffect(field) { onDispose { if (typing.into === field) typing.into = null } }
    return onGloballyPositioned { field.at = it.boundsInRoot() }
        .onFocusChanged { if (it.hasFocus) typing.into = field else if (typing.into === field) typing.into = null }
}

/** Takes the keyboard from a field once something beside it is pressed. For the root, and it keeps the press from nobody. */
@Composable
internal fun Modifier.letsGoOfTyping(): Modifier {
    val typing = LocalTyping.current
    val focus = LocalFocusManager.current
    return pointerInput(typing, focus) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.firstOrNull()?.takeIf { event.type == PointerEventType.Press } ?: continue
                if (typing.into?.at?.contains(pressed.position) == false) focus.clearFocus()
            }
        }
    }
}

/**
 * Puts the keyboard in a field as it comes up. A frame later than it is there: a field given the focus before it
 * listens for it can be typed in and does not show it, and a press on it changes nothing, since it has the focus.
 */
@Composable
internal fun TypeAtOnce(field: FocusRequester) = LaunchedEffect(field) {
    withFrameNanos { }
    field.requestFocus()
}
