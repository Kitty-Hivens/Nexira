package dev.hivens.auth.smartycraft

import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.SkinUploader
import dev.hivens.http.HttpClientProvider
import org.slf4j.LoggerFactory
import java.io.File

/**
 * Puts a skin or a cape on a SmartyCraft account, through the bridge.
 *
 * It answers where the upload stands and nothing about how to say it. The shape before this one
 * answered a sentence in English, which left the engine deciding what a person reads and left every
 * reader but an English one with a line it could not translate.
 *
 * The signature upstream demands on an upload is the bridge's to build. What goes from here is what
 * the sign-in put on the session for exactly this, and the bytes.
 */
class SmartyCraftSkinUpload internal constructor(
    private val bridge: BridgeClient,
) : SkinUploader {

    constructor(clientProvider: HttpClientProvider, config: BridgeConfig) :
        this(BridgeClient(clientProvider, config))

    private val logger = LoggerFactory.getLogger("SmartyCraftSkinUpload")

    override suspend fun upload(path: String, cape: Boolean, slim: Boolean, session: SessionData): SkinUploadStatus {
        val signedWith = session.uid
        if (signedWith.isBlank()) {
            logger.warn("An upload of a {} was asked for with nothing to sign it with", if (cape) "cape" else "skin")
            return SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION)
        }

        val bytes = try {
            File(path).readBytes()
        } catch (e: Exception) {
            logger.error("Failed to read the file of an upload: {}", path, e)
            return SkinUploadStatus.Failed(SkinUploadStatus.Failed.UNREADABLE, e.message)
        }

        val answer = bridge.putPicture(ticket = signedWith, cape = cape, png = bytes)
        if (answer.accepted) return SkinUploadStatus.Done
        return when (answer.reason) {
            "size" -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.WRONG_SIZE)
            "format" -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.WRONG_FORMAT)
            "hd" -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.HD_NOT_ALLOWED)
            else -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.REFUSED, answer.reason)
        }
    }
}
