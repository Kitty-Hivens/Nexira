package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import dev.hivens.ui.host.HostWindow
import dev.hivens.widget.api.FilePick
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedFile
import dev.hivens.widget.api.WindowKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// The host's side of the window's file dialogs. A widget asks through the window's WindowKeys.PickFiles, and the
// window that opened it answers here, so the owner window and the failure handling are decided once instead of per
// call site.

/**
 * The dialogs of one window: opened under it, so a system that can keep a dialog over its own window does, and taken
 * back by the host when the composition that opened it goes (see [HostWindow.holdDialog]).
 *
 * What draws the dialog is the platform's: the desktop asks the windowing system through the launcher's own contract,
 * and a phone asks its system picker, which draws its own title and has no owner window to name.
 */
internal fun interface FileDialogOwner {
    /**
     * Opens the dialog [request] asks for and answers what was picked: empty for a cancel or for a dialog the host
     * took back, a failure where the dialog could not be opened at all. The two are a different thing, and the
     * difference reaches the person: one is them changing their mind, the other is a desktop that cannot draw a
     * chooser.
     */
    suspend fun pick(request: FileRequest): Result<List<PickedFile>>
}

/** The owner the dialogs [host] opens stand over, for the window drawing this. */
@Composable
internal expect fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner

/**
 * Answers [request] with what [open] picks, waited for on [scope], the window's own, so the window going takes the
 * dialog with it and answers empty. The caller's cancellation cancels the wait as well, through [FilePick.onCancel],
 * which reaches the dialog the way the platform's owner says.
 */
internal fun CoroutineScope.answer(request: FilePick, open: suspend (FileRequest) -> Result<List<PickedFile>>) {
    val job = launch { request.answer(open(request.request)) }
    job.invokeOnCompletion { cause -> if (cause != null) request.answer(Result.success(emptyList())) }
    request.onCancel { job.cancel() }
}
