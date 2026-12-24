package dev.hivens.title.bar

import dev.hivens.window.api.WindowState
import dev.hivens.window.api.Window
import dev.hivens.window.api.FrameRole
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.FrameArea
import dev.hivens.platform.api.WindowVisibility
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** Caption buttons stand at the left on macOS, the side of its traffic lights. */
internal val ON_MAC: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

/** The window as it stands, read again as it changes. */
@Composable
internal fun Window?.standing(): WindowState? = this?.state?.collectAsState()?.value

/**
 * Fills the screen, or stops. Decided by what the system has said, so a second press before it answers the first repeats
 * the request rather than sending the opposite one.
 */
internal fun Window.toggleMaximized() = show(if (state.value.maximized) WindowVisibility.Normal else WindowVisibility.Maximized)

/**
 * Tells [window] that what this is on is a region of its frame, by [id], for as long as it is composed. It says where and
 * does nothing else: the window manager asks before a press reaches anything drawn, and moves the window itself.
 */
@Composable
internal fun frameRegion(window: Window?, id: String, role: FrameRole): Modifier {
    if (window == null) return Modifier
    DisposableEffect(window, id, role) { onDispose { window.frame(FramePart(id, null, role)) } }
    return Modifier.onGloballyPositioned { at ->
        window.frame(FramePart(id, at.boundsInWindow().run { FrameArea(left, top, right, bottom) }, role))
    }
}

/** A lane [window] is dragged by. A double press fills the screen where that is allowed, which is a gesture and not a place, so it is heard here. */
@Composable
internal fun dragLane(window: Window?, id: String, maximizable: Boolean): Modifier {
    val tapped = if (window == null || !maximizable) Modifier else Modifier.pointerInput(window) { detectTapGestures(onDoubleTap = { window.toggleMaximized() }) }
    return tapped.then(frameRegion(window, id, FrameRole.Drag))
}
