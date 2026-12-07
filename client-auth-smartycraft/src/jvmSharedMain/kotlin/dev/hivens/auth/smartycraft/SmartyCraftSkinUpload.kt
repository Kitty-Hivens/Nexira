package dev.hivens.auth.smartycraft

import dev.hivens.auth.SessionData
import dev.hivens.auth.SkinUploadResult
import dev.hivens.auth.SkinUploader
import dev.hivens.http.HttpClientProvider
import org.slf4j.LoggerFactory
import java.io.File

/**
 * Puts a skin or a cape on a SmartyCraft account, through the bridge.
 *
 * It answers what happened and nothing about how to say it. The shape before this one answered a
 * sentence in English, which left the engine deciding what a person reads and left every reader but
 * an English one with a line it could not translate.
 *
 * The signature that upstream demands on an upload is the bridge's to build. What goes from here is
 * the ticket the sign-in answered and the bytes.
 */
class SmartyCraftSkinUpload internal constructor(
    private val bridge: BridgeClient,
) : SkinUploader {

    constructor(clientProvider: HttpClientProvider, config: BridgeConfig) :
        this(BridgeClient(clientProvider, config))

    private val logger = LoggerFactory.getLogger("SmartyCraftSkinUpload")

    override suspend fun uploadSkin(file: File, isCloak: Boolean, session: SessionData): SkinUploadResult {
        if (session.uid.isBlank()) {
            logger.warn("An upload of a {} was asked for with no ticket on the session", if (isCloak) "cape" else "skin")
            return SkinUploadResult.NoSession
        }

        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            logger.error("Failed to read upload file {}", file, e)
            return SkinUploadResult.Unreadable(e.message)
        }

        val answer = bridge.putPicture(ticket = session.uid, cape = isCloak, png = bytes)
        if (answer.accepted) return SkinUploadResult.Accepted
        return when (answer.reason) {
            "size" -> SkinUploadResult.WrongSize
            "format" -> SkinUploadResult.WrongFormat
            "hd" -> SkinUploadResult.HdNotAllowed
            else -> SkinUploadResult.Refused(answer.reason)
        }
    }
}
