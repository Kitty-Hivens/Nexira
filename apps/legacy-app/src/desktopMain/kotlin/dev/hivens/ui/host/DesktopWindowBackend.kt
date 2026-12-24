package dev.hivens.ui.host

import dev.hivens.platform.api.Platform
import dev.hivens.widget.api.FramePart
import dev.hivens.widget.api.FrameRole
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.api.WindowState
import dev.hivens.widget.model.Frame
import dev.hivens.window.FrameRegions
import dev.hivens.window.maximized
import dev.hivens.window.minimized
import dev.hivens.window.toggleMaximize
import dev.hivens.window.unminimize
import dev.hivens.window.api.Window
import dev.hivens.platform.api.WindowVisibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.coroutines.EmptyCoroutineContext
import dev.hivens.window.api.WindowState as HostWindowState

/**
 * A desktop window as the host sees it: what the window contract says about it, and the commands passed to it.
 *
 * It used to fold the toolkit's events, an X11 window manager's properties and a frame's extended state into one
 * answer, with a null state until the window had a native peer to attach to. The window contract answers all of that
 * outright and a window exists before anything is drawn in it, so what is left here is naming the same facts in the
 * widget kernel's words.
 *
 * [frame] is the window's config, and what it allows is published cut down to what the window manager left.
 * [ownFrame] is whether the window was created to wear a frame its widgets draw, which cannot change after that.
 * [regions] is where that frame can be grabbed, which the widgets declare as they lay themselves out.
 *
 * The commands run on the platform's thread, whoever fires them. One the window does not allow does nothing, the
 * same as the caption button that stands down for it.
 */
class DesktopWindowBackend(
    private val window: Window,
    private val platform: Platform,
    scope: CoroutineScope,
    override val commands: Set<WindowCommand>,
    private val frame: Frame,
    private val ownFrame: Boolean,
    private val regions: FrameRegions,
    private val onClose: () -> Unit,
    private val onRaise: () -> Unit = { window.raise() },
    override val input: WindowInputs? = null,
) : WindowBackend {

    override val state: StateFlow<WindowState> =
        window.state.map(::stateOf).stateIn(scope, SharingStarted.Eagerly, stateOf(window.state.value))

    override val handle: Long get() = window.handle.id

    override fun run(command: WindowCommand) = onPlatform {
        if (command == WindowCommand.Close) {
            onClose()
            return@onPlatform
        }
        val allowed = state.value.allowed
        when (command) {
            WindowCommand.Maximize -> if (allowed.maximize) window.toggleMaximize()
            WindowCommand.Minimize -> if (allowed.minimize) window.show(WindowVisibility.Minimized)
            WindowCommand.Restore -> {
                window.unminimize()
                if (allowed.maximize && window.state.value.maximized) window.show(WindowVisibility.Normal)
            }
            WindowCommand.Close, WindowCommand.Frame -> Unit
        }
    }

    /**
     * Where the frame a module draws can be grabbed.
     *
     * Not on the platform's thread: this is written as a layout moves, which is every frame while something animates,
     * and the regions are made to be written from wherever lays out and read from inside the pump.
     */
    override fun frame(part: FramePart) {
        regions.put(
            key = part.id,
            bounds = part.bounds?.let { FrameRegions.Area(it.left, it.top, it.right, it.bottom) },
            exclusion = part.role == FrameRole.Keeps,
        )
    }

    override fun raise() = onPlatform(onRaise)

    override fun close() = onPlatform(onClose)

    private fun onPlatform(block: () -> Unit) {
        if (platform.onMain()) block() else platform.main.dispatch(EmptyCoroutineContext) { block() }
    }

    /**
     * The window in the widget kernel's words.
     *
     * The size is turned into DP, which is what the kernel's own report promises and what the Android backend beside
     * it has always given. The window contract reports pixels, so on a dense screen the two differ by the screen's
     * scale, and handing pixels over was handing a number that means something else: a page that lays itself out
     * differently below 600 dp stayed wide on a 700 pixel window at double scale, and a widget dividing a pointer
     * position in dp by the window's size got a fraction of what it should.
     */
    private fun stateOf(now: HostWindowState) = WindowState(
        width = now.inDp(now.width),
        height = now.inDp(now.height),
        maximized = now.maximized,
        minimized = now.minimized,
        focused = now.focused,
        allowed = allowedBy(frame, now.allows.asCapabilities()),
        ownFrame = ownFrame,
        ownFrameAllowed = OWN_FRAME_ALLOWED,
        framesItself = true,
    )

    private companion object {
        /**
         * Whether the window manager leaves the frame to the window at all.
         *
         * Always, now. It used to be asked of the X server, because an undecorated AWT window under a compositor that
         * manages every window itself ignored its own fullscreen state and the launcher had to keep the system's
         * frame there. A window opened through the host says at creation whether it wears a frame of its own and the
         * compositor honours it, and where that frame can be grabbed is told to the window manager rather than acted
         * on by hand.
         */
        const val OWN_FRAME_ALLOWED = true
    }
}

/** What the window manager left, in the widget kernel's words. */
internal fun dev.hivens.window.api.WindowAllows.asCapabilities(): WindowCapabilities =
    WindowCapabilities(move = movable, resize = resizable, maximize = maximizable, minimize = minimizable)

/**
 * A length of this window's pixels as dp. One for one on an ordinary screen, so this is the same arithmetic on every
 * machine. A scale the system has not answered yet counts as one rather than as zero.
 */
private fun HostWindowState.inDp(pixels: Int): Int {
    val scale = this.scale.takeIf { it > 0f } ?: 1f
    return (pixels / scale).toInt()
}
