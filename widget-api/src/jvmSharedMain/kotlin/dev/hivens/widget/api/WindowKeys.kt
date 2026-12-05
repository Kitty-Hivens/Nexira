package dev.hivens.widget.api

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.InputStream
import kotlin.coroutines.resume

/**
 * What the window a widget is drawn in says of itself and what a widget may ask of it, at the window's level, provided
 * by whoever opened the window. A command the window does not take is missing, so a widget that needs it is kept off,
 * and one the window manager does not allow at the moment does nothing, the way a caption button stands down.
 */
object WindowKeys {
    /** The window as the host reads it. Changed through the commands here, never directly. */
    val State = SourceKey<WindowState>("window.state", ScopeLevel.Window)

    /**
     * What the person does in the window that nothing focused took, for a widget to make something of: keys, the
     * pointer's thumb buttons, a press nothing under the pointer took, the system's back. Missing in a window whose host
     * feeds it nothing.
     */
    val Input = SourceKey<WindowInput>("window.input", ScopeLevel.Window)

    /**
     * Where the pointer is over the window's content, in dp from its top left, wherever it is over: what is drawn under
     * everything hears it too, a backdrop moving with it say. Null while it is outside the window, and once a finger is
     * lifted, since a finger has no resting place on the glass.
     */
    val Pointer = SourceKey<Offset?>("window.pointer", ScopeLevel.Window)

    val Maximize = CommandKey<Unit>("window.maximize", ScopeLevel.Window)
    val Minimize = CommandKey<Unit>("window.minimize", ScopeLevel.Window)

    /** Brings a minimised window back and a maximised one to its normal size. */
    val Restore = CommandKey<Unit>("window.restore", ScopeLevel.Window)

    /** Closes the window the way its own close button does: a host may hide its main window instead. */
    val Close = CommandKey<Unit>("window.close", ScopeLevel.Window)

    /**
     * Says where the frame a module draws can be grabbed, so the WINDOW MANAGER carries the move and the resize.
     *
     * A declaration and not an action, which is the whole of the difference. It used to be two commands fired from a
     * press, "move the window with this press" and "resize it from this edge", and the window then followed the
     * pointer by hand. No windowing system offers that: each one asks where the frame is BEFORE the press reaches
     * anything drawn, and carries the drag out itself. Done that way the window snaps to the screen's edges, obeys a
     * tiling layout and keeps up with the cursor, none of which a client moving its own window ever managed.
     *
     * Fired as the layout moves, with [FramePart.bounds] null to take a part back. Nothing happens where the window
     * does not allow a move ([WindowCapabilities.move]), and the edges answer only while it allows a resize and is
     * not filling the screen, which the window decides rather than the module.
     */
    val Frame = CommandKey<FramePart>("window.frame", ScopeLevel.Window)

    /**
     * Asks the person for files or a folder through the system's dialog, owned by this window, so it stands over it and
     * goes when what opened it goes. Fired through [pickFiles].
     */
    val PickFiles = CommandKey<FilePick>("window.pick.files", ScopeLevel.Window)
}

/**
 * What every host answers about the windows a composition of the document is shown in apart from the one it starts
 * in. The kernel's own keys, at the app level, since a window outlives what opened it.
 */
object AppWindowKeys {
    /** The compositions shown in a window of their own now, opened by [Show]. */
    val Open = SourceKey<Set<CompositionName>>("windows.open")

    /**
     * Shows a composition of the document in a window of its own, or brings the one it is shown in to the front. One the
     * document does not have opens nothing. A host that has one window, a phone, shows it over that window instead.
     */
    val Show = CommandKey<CompositionName>("windows.show")

    /** Closes the window a composition is shown in, with what it holds. */
    val Close = CommandKey<CompositionName>("windows.close")
}

/**
 * A window as it is: its size in dp, whether it is maximised, minimised and focused, what the person may do with it, and
 * whether it wears a frame its widgets draw ([ownFrame]) rather than the system's. [allowed] is what the window's config
 * allows cut down to what the window manager lets through. It changes when the system says the window changed, never
 * because a widget asked.
 *
 * [ownFrameAllowed] is whether the window manager leaves the frame to the window, so a config asking for no system
 * frame would be honoured, whatever this window's config asks. [ownFrame] is whether the window wears its own: its
 * config asks for no system frame, and that is allowed. Both are fixed when the window is created, so a config changed
 * since takes hold when the window is made again. [framesItself] is whether the host makes windows that can wear a frame
 * of their own at all, which a phone's whole-screen window cannot, so a choice of the frame means nothing there.
 */
data class WindowState(
    val width: Int,
    val height: Int,
    val maximized: Boolean,
    val minimized: Boolean,
    val focused: Boolean,
    val allowed: WindowCapabilities,
    val ownFrame: Boolean = false,
    val ownFrameAllowed: Boolean = false,
    val framesItself: Boolean = false,
) {
    companion object {
        /** What the palette and the editor draw a widget reading the window on. */
        val Sample = WindowState(width = 1280, height = 800, maximized = false, minimized = false, focused = true, allowed = WindowCapabilities.Everything, ownFrame = true, ownFrameAllowed = true, framesItself = true)

        /** A window the platform has not described yet. */
        val Unknown = WindowState(width = 0, height = 0, maximized = false, minimized = false, focused = false, allowed = WindowCapabilities.Nothing)
    }
}

/**
 * What the window manager lets the person do with a window, as the window manager itself declares it. A frame a
 * module draws offers a caption button, the drag lane or a resize grip only where it is allowed. On X11 that is EWMH
 * `_NET_WM_ALLOWED_ACTIONS`, kept per window and changed at will, on Windows and macOS all of it. A window manager that
 * declares nothing promises nothing and gets [Nothing]: a compositor that moves and sizes every window from its own
 * bindings, the way Hyprland does, tells the client none of it.
 */
data class WindowCapabilities(
    val move: Boolean,
    val resize: Boolean,
    val maximize: Boolean,
    val minimize: Boolean,
) {
    /** Whether the window manager leaves anything at all to the client's own frame. */
    val any: Boolean get() = move || resize || maximize || minimize

    companion object {
        val Everything = WindowCapabilities(move = true, resize = true, maximize = true, minimize = true)
        val Nothing = WindowCapabilities(move = false, resize = false, maximize = false, minimize = false)
    }
}

/**
 * A part of the frame a module draws, in the window's own pixels from its top left.
 *
 * [id] is whoever said it, so the same part can be moved as the layout moves or taken back with a null [bounds]. The
 * window keeps the latest word per id and nothing else: a module that forgets to take a part back when it goes leaves
 * a lane the person can drag the window by, which is wrong but harmless, and the window drops everything when the
 * frame itself goes.
 */
data class FramePart(val id: String, val bounds: Rect?, val role: FrameRole = FrameRole.Drag)

/** What a [FramePart] is. */
enum class FrameRole {
    /** Dragging here moves the window, the way a title bar does. */
    Drag,

    /**
     * Something sitting INSIDE a drag lane that keeps its own presses: a button, a menu, a field.
     *
     * Without it the window manager takes every press in the bar and the bar's own contents are never clicked, which
     * reads as a caption button that does nothing.
     */
    Keeps,
}

/**
 * What a widget asks the person to pick: a [directory], or files, [multiple] of them or one, with one of [extensions]
 * where those are named, pictures and videos where [media] says so, and any file where neither does. [title] heads the
 * dialog where the system draws one, and [startIn] is the folder it opens in.
 */
data class FileRequest(
    val title: String? = null,
    val extensions: List<String>? = null,
    val media: Boolean = false,
    val multiple: Boolean = false,
    val directory: Boolean = false,
    val startIn: String? = null,
)

/**
 * A file or a folder the person picked. [path] is where it is on disk, null where the platform hands over no path, a
 * phone's document provider say, and [openStream] reads a file either way, a video as well as a picture.
 */
interface PickedFile {
    val name: String
    val extension: String
    val path: String?

    /** The file's bytes as a stream the caller closes. Blocking, so off the main thread. */
    fun openStream(): InputStream
}

/**
 * A [FileRequest] on its way to the window, and where the answer goes: what was picked, empty for a cancel, or why the
 * dialog did not open. The window learns through [onCancel] that the caller stopped waiting.
 */
class FilePick(val request: FileRequest, val answer: (Result<List<PickedFile>>) -> Unit) {
    private val lock = Any()
    private var cancelled = false
    private val onCancelled = ArrayList<() -> Unit>(1)

    /**
     * Runs [action] once the caller stops waiting for the answer, the page that asked having gone, or at once where it
     * already has. A window takes its dialog back then, as it does when the window itself goes. A caller that got its
     * answer is done waiting, and [action] never runs for it.
     */
    fun onCancel(action: () -> Unit) {
        val now = synchronized(lock) {
            if (!cancelled) onCancelled += action
            cancelled
        }
        if (now) action()
    }

    /** What [pickFiles] calls when its caller is cancelled. */
    internal fun cancel() {
        val actions = synchronized(lock) {
            if (cancelled) return
            cancelled = true
            onCancelled.toList().also { onCancelled.clear() }
        }
        actions.forEach { it() }
    }
}

/**
 * Asks the person through [pick], the window's [WindowKeys.PickFiles], and answers what they picked: empty where they
 * cancelled or the window that opened the dialog went, a failure where the dialog could not open. Cancelling the caller
 * cancels the dialog's wait through [FilePick.onCancel].
 */
suspend fun pickFiles(pick: (FilePick) -> Unit, request: FileRequest): Result<List<PickedFile>> =
    suspendCancellableCoroutine { continuation ->
        val filePick = FilePick(request) { if (continuation.isActive) continuation.resume(it) }
        continuation.invokeOnCancellation { filePick.cancel() }
        pick(filePick)
    }
