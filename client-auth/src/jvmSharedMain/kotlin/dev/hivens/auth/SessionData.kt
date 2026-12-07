package dev.hivens.auth

import dev.hivens.transfer.FileManifest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
data class SessionData(
    @SerialName("status") val status: AuthStatus? = null,
    @SerialName("playername") val playerName: String = "",
    @SerialName("uid") val uid: String = "",
    @SerialName("uuid") val uuid: String = "",
    @SerialName("session") val accessToken: String = "",
    @SerialName("client") val fileManifest: FileManifest? = null,

    val serverId: String? = null,
    val cachedPassword: String? = null,
    val balance: Int = 0,

    /**
     * Clan tag from the SmartyCraft login response; null = not in a clan.
     * [clanResolved] separates "known to have no clan" from "session predates
     * this field" (old persisted credentials decode to the defaults) -- the
     * cape capability gate must fail open on the latter.
     */
    val clan: String? = null,
    val clanResolved: Boolean = false,

    /**
     * True for an offline-play identity (no provider auth). Drives the offline
     * launch fork in `GameCommandBuilder.addSessionAuthArgs` (real offline UUID +
     * `--userType legacy`). Runtime-only: an offline session carries a blank
     * accessToken, so it is never persisted by `CredentialsManager`.
     */
    val offline: Boolean = false,

    /**
     * MSA refresh token for silent re-auth (the `offline_access` scope). Transient
     * secret like [cachedPassword]: persisted to the vault by the credential store,
     * never written to credentials.json. Null for non-Microsoft sessions.
     */
    val refreshToken: String? = null,

    /**
     * True once this account has answered a second factor. It is a standing
     * property of the account, not of this particular sign-in, and it exists to
     * stop the launcher from logging in again.
     *
     * SmartyCraft mints a new `uid` on every `login` and invalidates the previous
     * one, so a background re-login destroys the session the user just unlocked
     * with a code -- which is why 2FA read as unusable: auto-sync logged in per
     * server and the confirmed session died under the player. Anything tempted to
     * refresh silently must check this first and go with the session in hand.
     */
    val twoFactor: Boolean = false,

    /**
     * True only for a session minted moments ago by an interactive sign-in, and never
     * persisted: [dev.hivens.auth.ICredentialStore] rebuilds sessions
     * without it, so anything restored from disk reads false.
     *
     * That is the whole point. A two-factor launch demands a session made FOR that
     * launch; without a way to tell "just minted" from "was lying around", the
     * relaunch that answers the demand would trip the same demand again and ask for
     * code after code.
     */
    val mintedNow: Boolean = false,
) {
    // Redact the four secrets (uid / accessToken / cachedPassword / refreshToken) so
    // a stray log line or an exception carrying the session never prints them. The
    // uid is one of them: it is what every signed SmartyCraft action is signed with,
    // and the credential store keeps it in the vault for that reason. The serializer
    // and equals/hashCode still use every field. Only the human-readable form
    // masks them.
    override fun toString(): String =
        "SessionData(status=$status, playerName='$playerName', uid=${uid.redactedSecret()}, uuid='$uuid', " +
        "accessToken=${accessToken.redactedSecret()}, fileManifest=$fileManifest, serverId=$serverId, " +
        "cachedPassword=${cachedPassword.redactedSecret()}, balance=$balance, clan=$clan, " +
        "clanResolved=$clanResolved, offline=$offline, refreshToken=${refreshToken.redactedSecret()})"
}

// Masks a secret's value while still telling apart null / empty / set-with-length,
// which is all a log needs and never the secret itself.
private fun String?.redactedSecret(): String = when {
    this == null -> "null"
    isEmpty()    -> "\"\""
    else         -> "<redacted:$length>"
}
