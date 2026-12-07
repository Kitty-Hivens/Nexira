package dev.hivens.auth

import java.io.File

/**
 * How an upload of a skin or a cape ended, in the terms the account's own service tells apart. No words: whoever
 * shows one says it in the reader's own language, and a reason the server gave stays as the server's words rather
 * than becoming the sentence a person reads.
 */
sealed interface SkinUploadResult {
    data object Accepted : SkinUploadResult

    /** The session handed in has no uid, so nothing could be signed with it. */
    data object NoSession : SkinUploadResult

    /** The file could not be read, with what the system said where it said anything. */
    data class Unreadable(val reason: String?) : SkinUploadResult

    /** The image is not a size the server takes. */
    data object WrongSize : SkinUploadResult

    /** The file is not an image the server takes. */
    data object WrongFormat : SkinUploadResult

    /** The account may not use a skin of that resolution. */
    data object HdNotAllowed : SkinUploadResult

    /** Refused for a reason of the server's own, which is [reason] where it gave one. */
    data class Refused(val reason: String?) : SkinUploadResult
}

/**
 * Putting a skin or a cape on an account.
 *
 * It belongs to the sign-in side rather than to the wardrobe, because an upload is signed with the session and every
 * account service does it its own way. It is a contract here so that what asks names neither a provider nor the
 * engine: the provider that holds the account answers it, and where none does there is nothing to ask.
 *
 * Named for the doer, since `SkinUpload` in the accounts API is one upload as a command's payload.
 */
interface SkinUploader {
    suspend fun uploadSkin(file: File, isCloak: Boolean, session: SessionData): SkinUploadResult
}
