package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import dev.hivens.ui.host.HostWindow
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.source
import dev.hivens.widget.api.FilePick
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedFile
import dev.hivens.widget.api.WindowKeys
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.util.concurrent.atomic.AtomicBoolean

// The host's side of the window's file dialogs. A widget asks through the window's
// WindowKeys.PickFiles, and the window that opened it answers here, so the owner
// window and the failure handling are decided once instead of per call site.

private val log = LoggerFactory.getLogger("FilePicker")

/**
 * What a picker is opened with: FileKit's own settings, which name the owner
 * window, and the window whose composition opened it, which the host takes the
 * dialog back through when that composition goes (see [HostWindow.holdDialog]).
 */
internal class FileDialogSettings(
    internal val fileKit: FileKitDialogSettings,
    internal val window: HostWindow?,
)

/**
 * The owner a window's dialogs open under: the desktop names its AWT window, a phone
 * has none to name. Asked with the dialog's title each time, since a request brings its own.
 */
internal fun interface FileDialogOwner {
    fun settings(title: String?): FileDialogSettings
}

/** The owner the dialogs [host] opens stand over, for the window drawing this. */
@Composable
internal expect fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner

/**
 * What the window's [WindowKeys.PickFiles] does with [request]: opens the dialog it asks for under [owner] and answers
 * what was picked, empty for a cancel or a dialog the host took back, a failure where the dialog could not open.
 */
internal suspend fun pick(owner: FileDialogOwner, request: FileRequest): Result<List<PickedFile>> {
    val settings = owner.settings(request.title)
    val startIn = request.startIn?.let { PlatformFile(File(it)) }
    return try {
        val picked = settings.held {
            when {
                request.directory -> listOfNotNull(FileKit.openDirectoryPicker(directory = startIn, dialogSettings = settings.fileKit))
                request.multiple -> FileKit.openFilePicker(type = request.type(), mode = FileKitMode.Multiple(), directory = startIn, dialogSettings = settings.fileKit)
                else -> listOfNotNull(FileKit.openFilePicker(type = request.type(), directory = startIn, dialogSettings = settings.fileKit))
            }
        }.orEmpty()
        log.info("File picker closed: {}", if (picked.isEmpty()) "cancelled" else "selected")
        Result.success(picked.map(::Picked))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.error("File picker failed to open", e)
        Result.failure(e)
    } catch (e: LinkageError) {
        // A runtime image built without the module the platform backend loads arrives as NoClassDefFound.
        log.error("File picker failed to open", e)
        Result.failure(e)
    }
}

/**
 * Answers [request] with what [open] picks, waited for on [scope], the window's own, so the window going takes the
 * dialog with it and answers empty. The caller's cancellation cancels the wait as well, through [FilePick.onCancel],
 * which reaches the dialog the way [held] says.
 */
internal fun CoroutineScope.answer(request: FilePick, open: suspend (FileRequest) -> Result<List<PickedFile>>) {
    val job = launch { request.answer(open(request.request)) }
    job.invokeOnCompletion { cause -> if (cause != null) request.answer(Result.success(emptyList())) }
    request.onCancel { job.cancel() }
}

private fun FileRequest.type(): FileKitType =
    extensions?.let { FileKitType.File(extensions = it) } ?: if (media) FileKitType.ImageAndVideo else FileKitType.File()

/** A picked [file] as widgets get it. A phone's document provider hands over a content address, which is no path. */
private class Picked(private val file: PlatformFile) : PickedFile {
    override val name: String get() = file.name
    override val extension: String get() = file.extension
    override val path: String? get() = file.path.takeIf { File(it).isAbsolute && File(it).exists() }

    override fun openStream(): InputStream = file.source().buffered().asInputStream()
}

/**
 * Runs [open] under the host's hold, so the dialog goes with the composition that
 * opened it, and reads a dialog taken back that way as a cancel.
 *
 * FileKit offers no call that closes a dialog it opened, so taking one back is a
 * cancellation of the wait, and what that does depends on the path FileKit took
 * (read from FileKit 0.17's classes):
 * - XDG portal: the request runs on a D-Bus connection of its own, closed when the
 *   wait is cancelled. Whether the portal then closes its dialog is the portal's
 *   business and has not been checked.
 * - Windows: IFileDialog.Show blocks inside a withContext on FileKit's one STA
 *   thread, so the wait ends only once the person answers, and a dialog asked for
 *   meanwhile queues behind it on that thread.
 * - AWT fallback: the wait returns at once and the FileDialog is disposed.
 * - macOS: not looked at.
 * A dialog taken back answers null.
 */
private suspend fun <T> FileDialogSettings.held(open: suspend () -> T?): T? {
    val host = window ?: return open()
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
        // The caller's own cancellation goes on up, even when the host took the
        // dialog back in the same moment.
        if (!revoked.get() || !currentCoroutineContext().isActive) throw e
        log.info("File picker taken back: the window that opened it is gone")
        null
    }
}
