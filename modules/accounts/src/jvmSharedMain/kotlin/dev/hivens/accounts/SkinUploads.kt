package dev.hivens.accounts

import dev.hivens.accounts.api.CapeChoice
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.SkinUploadView
import dev.hivens.auth.AccountStore
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.SkinUploader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Puts a skin or a cape on an account, signed with that account's own session, or
 * with the session the launcher is signed in as where the upload asks for it, which
 * never leaves this module. What a widget sees is where each upload stands.
 *
 * An upload runs on the app's work, not the widget's, so one that the server took is
 * seen through even when the person left the screen that started it.
 */
class SkinUploads(
    /**
     * What dresses the accounts of a provider, or null where nothing does. It is handed the session whole,
     * since what of it signs the call is the provider's to know, and answers where the upload stands. The standing is the API's own: there is one set of words for
     * an upload's outcome and a second would be two tables to keep equal.
     */
    private val uploader: (provider: String) -> SkinUploader?,
    private val accounts: AccountStore,
    /** The session the launcher is signed in as where it is of the provider, tokens and all, or null. */
    private val signedIn: (provider: String) -> SessionData?,
    private val scope: CoroutineScope,
) {
    private val _uploads = MutableStateFlow<Map<String, SkinUploadView>>(emptyMap())

    /** The latest upload to each account, by provider key. */
    val uploads: StateFlow<Map<String, SkinUploadView>> = _uploads.asStateFlow()

    /**
     * Uploads [request]. One at a time per account: a second one while the first is
     * with the server raced it, and the skin that stayed was whichever landed last.
     */
    fun upload(request: SkinUpload) =
        dress(request.providerKey, request.ticket, request.asSignedIn) { session -> upload(request.path, request.cape, request.slim, session) }

    /** Wears the cape of [request], one at a time with the uploads. */
    fun choose(request: CapeChoice) =
        dress(request.providerKey, request.ticket, request.asSignedIn) { session -> chooseCape(request.capeId, session) }

    private fun dress(provider: String, ticket: String, asSignedIn: Boolean, how: suspend SkinUploader.(SessionData) -> SkinUploadStatus) {
        // Decided by the one write that lands, so a retried write cannot let two in.
        while (true) {
            val all = _uploads.value
            if (all[provider]?.status == SkinUploadStatus.Uploading) return
            if (_uploads.compareAndSet(all, all + (provider to SkinUploadView(ticket, SkinUploadStatus.Uploading)))) break
        }
        scope.launch {
            val status = try {
                withContext(Dispatchers.IO) {
                    val session = (if (asSignedIn) signedIn(provider) else accounts.accountFor(provider))
                        ?: return@withContext SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION)
                    uploader(provider)?.how(session) ?: SkinUploadStatus.Failed()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SkinUploadStatus.Failed(SkinUploadStatus.Failed.REFUSED, e.message)
            }
            _uploads.update { it + (provider to SkinUploadView(ticket, status)) }
        }
    }
}

