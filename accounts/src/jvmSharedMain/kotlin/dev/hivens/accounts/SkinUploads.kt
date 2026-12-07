package dev.hivens.accounts

import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.SkinUploadView
import dev.hivens.auth.AccountStore
import dev.hivens.auth.SessionData
import dev.hivens.core.api.SkinUploadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Puts a skin or a cape on an account, signed with that account's own session, or
 * with the session the launcher is signed in as where the upload asks for it, which
 * never leaves this module. What a widget sees is where each upload stands.
 *
 * An upload runs on the app's work, not the widget's, so one that the server took is
 * seen through even when the person left the screen that started it.
 */
class SkinUploads(
    /** Sends the file, a cape or not, signed with the session, and answers how it ended. */
    private val send: suspend (file: File, cape: Boolean, session: SessionData) -> SkinUploadResult,
    private val accounts: AccountStore,
    /** The session the launcher is signed in as, tokens and all, or null. */
    private val signedIn: () -> SessionData?,
    private val scope: CoroutineScope,
) {
    private val _uploads = MutableStateFlow<Map<String, SkinUploadView>>(emptyMap())

    /** The latest upload to each account, by provider key. */
    val uploads: StateFlow<Map<String, SkinUploadView>> = _uploads.asStateFlow()

    /**
     * Uploads [request]. One at a time per account: a second one while the first is
     * with the server raced it, and the skin that stayed was whichever landed last.
     */
    fun upload(request: SkinUpload) {
        val provider = request.providerKey
        // Decided by the one write that lands, so a retried write cannot let two in.
        while (true) {
            val all = _uploads.value
            if (all[provider]?.status == SkinUploadStatus.Uploading) return
            if (_uploads.compareAndSet(all, all + (provider to SkinUploadView(request.ticket, SkinUploadStatus.Uploading)))) break
        }
        scope.launch {
            val status = try {
                val result = withContext(Dispatchers.IO) {
                    val session = (if (request.asSignedIn) signedIn() else accounts.accountFor(provider))
                        ?: return@withContext SkinUploadResult.NoSession
                    send(File(request.path), request.cape, session)
                }
                result.asStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SkinUploadStatus.Failed(SkinUploadStatus.Failed.REFUSED, e.message)
            }
            _uploads.update { it + (provider to SkinUploadView(request.ticket, status)) }
        }
    }
}

/**
 * The same outcome in the words the API carries: a code a surface chooses its own text by, and the server's own
 * reason beside it where there was one.
 */
private fun SkinUploadResult.asStatus(): SkinUploadStatus = when (this) {
    SkinUploadResult.Accepted -> SkinUploadStatus.Done
    SkinUploadResult.NoSession -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION)
    is SkinUploadResult.Unreadable -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.UNREADABLE, reason)
    SkinUploadResult.WrongSize -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.WRONG_SIZE)
    SkinUploadResult.WrongFormat -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.WRONG_FORMAT)
    SkinUploadResult.HdNotAllowed -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.HD_NOT_ALLOWED)
    is SkinUploadResult.Refused -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.REFUSED, reason)
}
