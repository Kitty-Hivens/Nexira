package dev.hivens.filepicker.api

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.InputStream
import kotlin.coroutines.resume

/**
 * A file dialog request.
 *
 * - [directory]: pick a folder instead of files.
 * - [multiple]: allow more than one file.
 * - [extensions]: allowed file extensions. [media] limits the choice to images and videos. With neither, any file.
 * - [title]: the dialog title, where the system shows one.
 * - [startIn]: the folder the dialog opens in.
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
 * A picked file or folder. [path] is null where the platform gives no path, as with a document provider on Android.
 * [openStream] reads the file in both cases.
 */
interface PickedFile {
    val name: String
    val extension: String
    val path: String?

    /** Opens the file content. The caller closes the stream. Blocking: do not call it on the main thread. */
    fun openStream(): InputStream
}

/**
 * A [FileRequest] sent to the window, with the callback for the result: the picked files, an empty list on cancel, or
 * the failure that kept the dialog from opening. Through [onCancel] the window learns that the caller stopped waiting.
 */
class FilePick(val request: FileRequest, val answer: (Result<List<PickedFile>>) -> Unit) {
    private val lock = Any()
    private var cancelled = false
    private val onCancelled = ArrayList<() -> Unit>(1)

    /**
     * Runs [action] when the caller stops waiting, for example because the page that asked was closed, or at once if it
     * already has. The window then closes its dialog. [action] does not run once the caller has its result.
     */
    fun onCancel(action: () -> Unit) {
        val now = synchronized(lock) {
            if (!cancelled) onCancelled += action
            cancelled
        }
        if (now) action()
    }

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
 * Opens the dialog through [pick], the window's [FilePickerKeys.Pick], and returns the picked files. The list is empty
 * when the person cancels or the window closes. The result is a failure when the dialog cannot open. Cancelling the
 * caller closes the dialog through [FilePick.onCancel].
 */
suspend fun pickFiles(pick: (FilePick) -> Unit, request: FileRequest): Result<List<PickedFile>> =
    suspendCancellableCoroutine { continuation ->
        val filePick = FilePick(request) { if (continuation.isActive) continuation.resume(it) }
        continuation.invokeOnCancellation { filePick.cancel() }
        pick(filePick)
    }

/**
 * For a module that answers [FilePickerKeys.Pick]: answers this request with what [open] picks, waited for on [scope], the
 * window's own. The window going answers with nothing, and the caller leaving cancels [open].
 */
fun FilePick.answerOn(scope: CoroutineScope, open: suspend (FileRequest) -> Result<List<PickedFile>>) {
    val job = scope.launch { answer(open(request)) }
    job.invokeOnCompletion { cause -> if (cause != null) answer(Result.success(emptyList())) }
    onCancel { job.cancel() }
}
