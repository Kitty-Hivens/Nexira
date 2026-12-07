package dev.hivens.core.api

import dev.hivens.auth.SessionData
import dev.hivens.core.api.interfaces.IServerProtocol
import dev.hivens.core.api.protocol.ProtocolStatus
import org.slf4j.LoggerFactory
import java.io.File

/**
 * How an upload of a skin or a cape ended, in the terms the protocol tells apart. No words: whoever shows one
 * says it in the reader's own language, and a reason the server gave stays as the server's words rather than
 * becoming the sentence.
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
 * Puts a skin or a cape on an account over [IServerProtocol].
 *
 * It answers what happened and nothing about how to say it. The shape before this one answered a sentence in
 * English, which left the engine deciding what a person reads and left every reader but an English one with a
 * line it could not translate.
 */
class SkinRepository(
    private val protocol: IServerProtocol,
) {
    private val logger = LoggerFactory.getLogger("SkinRepository")

    suspend fun uploadSkin(file: File, isCloak: Boolean, session: SessionData): SkinUploadResult {
        if (session.uid.isBlank()) {
            logger.warn("upload{} called with blank uid", if (isCloak) "Cloak" else "Skin")
            return SkinUploadResult.NoSession
        }

        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            logger.error("Failed to read upload file {}", file, e)
            return SkinUploadResult.Unreadable(e.message)
        }

        val response = if (isCloak) {
            protocol.uploadCloak(uid = session.uid, login = session.playerName, png = bytes)
        } else {
            protocol.uploadSkin(uid = session.uid, login = session.playerName, png = bytes)
        }

        return when (response.parsedStatus) {
            ProtocolStatus.OK -> SkinUploadResult.Accepted
            ProtocolStatus.SIZE -> SkinUploadResult.WrongSize
            ProtocolStatus.TYPE -> SkinUploadResult.WrongFormat
            ProtocolStatus.HD -> SkinUploadResult.HdNotAllowed
            // The message is what the server said went wrong, and the status is the token it said it in.
            // Keeping only the token put "ERROR" on screen and left the reason in a log file.
            else -> SkinUploadResult.Refused(response.message?.takeIf { it.isNotBlank() } ?: response.status)
        }
    }
}
