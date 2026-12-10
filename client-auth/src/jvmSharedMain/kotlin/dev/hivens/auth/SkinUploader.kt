package dev.hivens.auth

import dev.hivens.accounts.api.SkinUploadStatus

/**
 * Putting a skin or a cape on an account, which is a thing the service holding that account does.
 *
 * It answers [SkinUploadStatus] rather than a vocabulary of its own: that is what a surface already
 * reads an upload's standing in, and a second set of words for the same six outcomes would be two
 * tables to keep equal.
 *
 * [signedWith] is what the provider acts on the account with, and it is opaque here: whatever a
 * sign-in put on the session for exactly this, carried back untouched. [path] is a file rather than
 * its bytes because an upload is a file the person picked, and a String rather than a path type
 * because this API is read on platforms that have no such type in common.
 *
 * A module reads this through the services the host offers. Where no provider answers it, there is
 * nothing to upload with and nothing to offer.
 */
interface SkinUploader {
    suspend fun upload(path: String, cape: Boolean, signedWith: String): SkinUploadStatus
}
