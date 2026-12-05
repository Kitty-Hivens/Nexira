package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.filedialog.api.Chosen
import dev.hivens.filedialog.api.FileDialog
import dev.hivens.filedialog.api.FileDialogFailed
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.filedialog.api.FileFilter
import dev.hivens.ui.chrome.LocalWindow
import dev.hivens.ui.host.HostWindow
import dev.hivens.ui.host.hostServiceOrNull
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import org.slf4j.LoggerFactory
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

private val log = LoggerFactory.getLogger("FilePicker")

/**
 * Dialogs the windowing system draws, belonging to the window that asked for them.
 *
 * It used to go through a wrapper over whatever each desktop offers, given the launcher's AWT window as the dialog's
 * parent. There is no AWT window any more, and naming a parent by hand would mean an HWND here, an X11 id there and
 * an exported surface handle on Wayland. The windowing system already knows which window is which, so it is handed
 * the window and works that out itself.
 *
 * An ownerless dialog is not a cosmetic matter: on Windows it becomes a top-level window of its own, with its own
 * taskbar button and a z-order not tied to the launcher, so over a maximised window it can open behind it, with
 * nothing logged and nothing moving on screen. The portal needs the parent for the same reason.
 */
@Composable
internal actual fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner {
    val window = LocalWindow.current
    // Asked for rather than required: an assembly that draws no dialogs leaves the provider out, and a widget that
    // asks for one then gets the failure the contract has for exactly this, which is a different thing from a cancel.
    val dialogs: FileDialogs? = hostServiceOrNull()
    return remember(window, host, dialogs) {
        FileDialogOwner { request ->
            if (dialogs == null) {
                log.warn("Nothing in this assembly draws file dialogs, so there is none to open")
                Result.failure(FileDialogFailed("no file dialogs in this assembly"))
            } else {
                pick(dialogs, window?.handle, host, request)
            }
        }
    }
}

private suspend fun pick(
    dialogs: FileDialogs,
    window: dev.hivens.platform.api.WindowHandle?,
    host: HostWindow?,
    request: FileRequest,
): Result<List<PickedFile>> {
    val dialog = FileDialog(
        window = window,
        title = request.title,
        startIn = request.startIn,
        filters = request.filters(),
        multiple = request.multiple,
    )
    return try {
        val picked = host.holding {
            if (request.directory) listOfNotNull(dialogs.openFolder(dialog)) else dialogs.openFiles(dialog)
        }.orEmpty()
        log.info("File picker closed: {}", if (picked.isEmpty()) "cancelled" else "selected")
        Result.success(picked.map(::Picked))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.error("File picker failed to open", e)
        Result.failure(e)
    } catch (e: LinkageError) {
        // A runtime image built without the module the backend loads arrives as NoClassDefFound.
        log.error("File picker failed to open", e)
        Result.failure(e)
    }
}

/**
 * What a request asks to be shown: the extensions it named, or pictures and video where it asked for media, and
 * everything where it asked for neither.
 *
 * The names are the extensions themselves. A dialog's "files of type" line wants words a person reads, and the words
 * belong to whatever asked, which is a widget of some module: a line invented here would be the launcher putting its
 * own words in a module's dialog, in the launcher's language rather than the module's.
 */
private fun FileRequest.filters(): List<FileFilter> = when {
    extensions != null -> listOf(FileFilter(extensions!!.joinToString(", "), extensions!!))
    media -> listOf(FileFilter(MEDIA.joinToString(", "), MEDIA))
    else -> emptyList()
}

private val MEDIA = listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "mp4", "webm", "mkv", "mov", "avi")

/**
 * Runs [open] under the host's hold, so the dialog goes with the composition that opened it, and reads a dialog taken
 * back that way as a cancel.
 *
 * Taking one back is a cancellation of the WAIT and not of the dialog: no desktop offers a way to close a dialog its
 * system already has, which the contract says outright rather than leaving as an unknown the way the wrapper before
 * it did. So the person may still be looking at a chooser whose answer nothing is waiting for, and answering it does
 * nothing, which is the honest best available.
 */
private suspend fun <T> HostWindow?.holding(open: suspend () -> T?): T? {
    val host = this ?: return open()
    val revoked = AtomicBoolean(false)
    return try {
        coroutineScope {
            val job = coroutineContext.job
            host.holdDialog {
                revoked.set(true)
                job.cancel(CancellationException("the window that opened the dialog is gone"))
            }.use { open() }
        }
    } catch (e: CancellationException) {
        // The caller's own cancellation goes on up, even when the host took the dialog back in the same moment.
        if (!revoked.get() || !currentCoroutineContext().isActive) throw e
        log.info("File picker taken back: the window that opened it is gone")
        null
    }
}

/** Something the person picked, as widgets get it. */
private class Picked(private val chosen: Chosen) : PickedFile {
    override val name: String get() = chosen.name
    override val extension: String get() = chosen.extension
    override val path: String? get() = chosen.path

    override fun openStream(): InputStream = chosen.open()
}
