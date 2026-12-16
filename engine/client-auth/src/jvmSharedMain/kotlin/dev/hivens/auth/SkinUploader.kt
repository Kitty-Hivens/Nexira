package dev.hivens.auth

import dev.hivens.accounts.api.SkinUploadStatus

/**
 * Putting a skin or a cape on an account, which is a thing the service holding that account does.
 *
 * It answers [SkinUploadStatus] rather than a vocabulary of its own: that is what a surface already
 * reads an upload's standing in, and a second set of words for the same outcomes would be two tables
 * to keep equal.
 *
 * The session is the account's own, and which part of it signs the call is the provider's to know.
 */
interface SkinUploader {
    /**
     * Puts the PNG at [path] on. A file rather than its bytes because an upload is a file the person picked, and a
     * String rather than a path type because this API is read on platforms that have no such type in common.
     * [slim] says a skin is drawn for the narrow arms: a provider sends the picture and never looks into it.
     */
    suspend fun upload(path: String, cape: Boolean, slim: Boolean, session: SessionData): SkinUploadStatus

    /** Wears the cape [id] the service gave the account, or none. Refused where the service gives none. */
    suspend fun chooseCape(id: String?, session: SessionData): SkinUploadStatus = SkinUploadStatus.Failed()
}

/** What dresses the accounts of each provider, by the provider's key. */
class SkinUploaders(private val providers: Map<String, SkinUploader>) {
    fun of(provider: String): SkinUploader? = providers[provider]
}
