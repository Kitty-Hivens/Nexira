package dev.hivens.auth.smartycraft

/**
 * Wire-protocol abstraction over a SmartyCraft-compatible launcher backend. Everything spoken to the upstream
 * `*.smartycraft.ru` endpoints goes through here, so [SmartyCraftSkinUpload] and the auth provider know no URL paths,
 * no `action=` strings and no signature scheme.
 *
 * Two implementations planned:
 * - [SmartycraftV1Protocol] speaks the legacy PHP POST protocol at `/launcher2/index.php`, the default for the
 *   foreseeable future.
 * - `MirrorRestProtocol` lands with Project Mirror, modern REST and JSON over `/api/v1/...`.
 *
 * Wire details for the V1 implementation: `docs/dev/smartycraft-v1-protocol.md`.
 *
 * ## Contract
 *
 * - All methods MAY throw `IOException` on network failure or an unreachable server. Retrying through the fallback
 *   channel is the caller's job and this interface does not retry on its own.
 * - All methods MAY throw `kotlinx.serialization.SerializationException` when the server returns malformed JSON.
 * - Response objects carry the raw `status` string AND a parsed [ProtocolStatus]. Switch on the enum, so a status
 *   upstream adds later degrades to [ProtocolStatus.ERROR] rather than going unread.
 * - Signed actions (twoauth, uploadSkin, uploadCloak) take `uid` and `login` as parameters because the signature
 *   scheme requires both, and the implementation builds the `check=` MD5 itself.
 */
interface IServerProtocol {

    /**
     * Fetches the dashboard: the server list, the news, and the optional-mod manifest per server. Unsigned and
     * unauthenticated, the server checking only the launcher version and hash for `UPDATE` gating.
     *
     * On [ProtocolStatus.UPDATE] the implementation should already have recovered through its own launcher-hash
     * cache, so this answering UPDATE means that cache failed as well (no network, or the refresh cap reached) and
     * the caller has an error to report.
     */
    suspend fun loader(): LoaderResponse

    /**
     * Primary auth. Validates credentials and answers the full session plus the file manifest a game launch needs.
     *
     * On [ProtocolStatus.TWOAUTH] the caller MUST follow up with [twoauth] and the code the person types before
     * treating the session as established.
     */
    suspend fun login(request: LoginRequest): LoginResponse

    /** Verifies the TOTP code, sent after [login] answered `TWOAUTH`. */
    suspend fun twoauth(uid: String, login: String, code: String): StatusOnlyResponse

    /**
     * Uploads a new player skin as PNG bytes. The server validates the dimensions (64x32 or 64x64) and the `hd`
     * permission, answering [ProtocolStatus.SIZE], [ProtocolStatus.TYPE] or [ProtocolStatus.HD] where one fails.
     */
    suspend fun uploadSkin(uid: String, login: String, png: ByteArray): StatusOnlyResponse

    /** Uploads a new player cape. The same shape as [uploadSkin]. */
    suspend fun uploadCloak(uid: String, login: String, png: ByteArray): StatusOnlyResponse
}
