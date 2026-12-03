package dev.hivens.ui.host

import dev.hivens.widget.api.FrameEdge
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.api.WindowState
import dev.hivens.ui.chrome.toCapabilities
import dev.hivens.widget.model.Frame
import dev.hivens.window.WindowActions
import dev.hivens.window.WindowEdge
import dev.hivens.window.WindowHost
import dev.hivens.window.WindowManagerProbe
import dev.hivens.window.WindowSize
import dev.hivens.window.WindowStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.awt.EventQueue

/**
 * A desktop window as the host sees it: what its [WindowHost] reads from the
 * system, and its commands passed to it. [host] is null until the window has a
 * native peer to attach to, and the window reads as [WindowState.Unknown] and
 * takes no command until then. [onClose] is the window's own close path, and
 * [onRaise] how it is brought forward, which for the main window also takes it
 * back out of the tray.
 *
 * [frame] is the window's config, and what it allows is published cut down to
 * what the window manager and the toolkit allow (see [allowedBy] and
 * [platformCapabilities]). [ownFrame] is whether the window was created
 * undecorated to wear a frame its widgets draw, published as it is from the
 * start, since it cannot change after that, and so is whether the window manager
 * leaves the frame to the window at all.
 *
 * The commands run on the AWT event thread, where [WindowHost] wants them, whoever
 * fires them. One the window does not allow does nothing, the same as the
 * caption button that stands down for it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DesktopWindowBackend(
    private val host: StateFlow<WindowHost?>,
    scope: CoroutineScope,
    override val commands: Set<WindowCommand>,
    private val frame: Frame,
    private val ownFrame: Boolean,
    private val onClose: () -> Unit,
    private val onRaise: () -> Unit = { host.value?.raise() },
    override val input: WindowInputs? = null,
) : WindowBackend {

    private val ownFrameAllowed = WindowManagerProbe.allowsCustomFrame

    private val unattached = WindowState.Unknown.copy(ownFrame = ownFrame, ownFrameAllowed = ownFrameAllowed)

    override val state: StateFlow<WindowState> =
        host.flatMapLatest { attached ->
            if (attached == null) {
                flowOf(unattached)
            } else {
                combine(attached.status, attached.size, attached.focused, attached.actions) { status, size, focused, actions ->
                    stateOf(attached, status, size, focused, actions)
                }
            }
        }.stateIn(scope, SharingStarted.Eagerly, host.value?.let(::currentOf) ?: unattached)

    override fun run(command: WindowCommand) = onEventThread {
        if (command == WindowCommand.Close) {
            onClose()
            return@onEventThread
        }
        val attached = host.value ?: return@onEventThread
        val allowed = state.value.allowed
        when (command) {
            WindowCommand.Maximize -> if (allowed.maximize) attached.maximize()
            WindowCommand.Minimize -> if (allowed.minimize) attached.minimize()
            WindowCommand.Restore -> {
                attached.unminimize()
                if (allowed.maximize && attached.status.value.maximized) attached.restore()
            }
            WindowCommand.Move -> if (allowed.move) attached.moveWithPress()
            WindowCommand.Close, WindowCommand.Resize -> Unit
        }
    }

    override fun resize(edge: FrameEdge) = onEventThread {
        val attached = host.value ?: return@onEventThread
        if (state.value.allowed.resize) attached.resizeWithPress(edge.pulled)
    }

    override fun raise() = onEventThread(onRaise)

    override fun close() = onEventThread(onClose)

    private fun onEventThread(block: () -> Unit) {
        if (EventQueue.isDispatchThread()) block() else EventQueue.invokeLater(block)
    }

    private fun currentOf(host: WindowHost) = stateOf(host, host.status.value, host.size.value, host.focused.value, host.actions.value)

    private fun stateOf(host: WindowHost, status: WindowStatus, size: WindowSize, focused: Boolean, actions: WindowActions) = WindowState(
        width = size.width,
        height = size.height,
        maximized = status.maximized,
        minimized = status.minimized,
        focused = focused,
        allowed = allowedBy(frame, platformCapabilities(actions, host.maximizeSupported)),
        ownFrame = ownFrame,
        ownFrameAllowed = ownFrameAllowed,
        framesItself = true,
    )
}

/**
 * What the platform lets the person do with a window: what the window manager allows ([actions]), less a maximise
 * where the toolkit cannot maximise a frame at all ([maximizeSupported]), so no reader offers a button that does nothing.
 */
internal fun platformCapabilities(actions: WindowActions, maximizeSupported: Boolean): WindowCapabilities =
    actions.toCapabilities().let { if (maximizeSupported) it else it.copy(maximize = false) }

/** The window's edge as the desktop backend names it. */
internal val FrameEdge.pulled: WindowEdge
    get() = when (this) {
        FrameEdge.Top -> WindowEdge.N
        FrameEdge.Bottom -> WindowEdge.S
        FrameEdge.Left -> WindowEdge.W
        FrameEdge.Right -> WindowEdge.E
        FrameEdge.TopLeft -> WindowEdge.NW
        FrameEdge.TopRight -> WindowEdge.NE
        FrameEdge.BottomLeft -> WindowEdge.SW
        FrameEdge.BottomRight -> WindowEdge.SE
    }
