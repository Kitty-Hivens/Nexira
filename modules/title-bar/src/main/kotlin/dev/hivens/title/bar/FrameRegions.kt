package dev.hivens.title.bar

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.api.FramePart
import dev.hivens.widget.api.FrameRole
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowKeys

/** Caption buttons stand at the left on macOS, the side of its traffic lights. */
internal val ON_MAC: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

/**
 * Tells the window that what this is on is a region of its frame, by [id], for as long as it is composed. It says where
 * and does nothing else: the window manager asks before a press reaches anything drawn, and moves the window itself.
 */
@Composable
internal fun frameRegion(id: String, role: FrameRole): Modifier {
    val tell = rememberScopedCommand(WindowKeys.Frame) ?: return Modifier
    DisposableEffect(tell, id, role) { onDispose { tell(FramePart(id, null, role)) } }
    return Modifier.onGloballyPositioned { tell(FramePart(id, it.boundsInWindow(), role)) }
}

/** A lane the window is dragged by, as far as it is [allowed]. A double press fills the screen, which is a gesture and not a place, so it is heard here. */
@Composable
internal fun dragLane(id: String, allowed: WindowCapabilities): Modifier {
    val maximize = rememberScopedAction(WindowKeys.Maximize)
    val tapped = if (maximize == null || !allowed.maximize) Modifier else Modifier.pointerInput(maximize) { detectTapGestures(onDoubleTap = { maximize() }) }
    return if (allowed.move) tapped.then(frameRegion(id, FrameRole.Drag)) else tapped
}
