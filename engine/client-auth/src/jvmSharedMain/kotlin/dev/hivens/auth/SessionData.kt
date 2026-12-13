package dev.hivens.auth

/**
 * Who is signed in, under what name, and with what the launcher acts as them: the session, as the launcher means
 * one.
 *
 * Not a wire shape and not a disk shape. What a server answers has a type of its own, and the provider that
 * speaks to it builds a session out of that. What is kept between runs has a third shape, which the credential
 * store writes and reads, and it builds a session back out of it in memory. So nothing serializes this, and it
 * carries no field named after anybody's protocol.
 */
data class SessionData(
    val status: AuthStatus? = null,
    val playerName: String = "",
    val uid: String = "",
    val uuid: String = "",
    val accessToken: String = "",

    val serverId: String? = null,
    val cachedPassword: String? = null,
    val balance: Int = 0,

    /**
     * Clan tag from the sign-in, or null for a player in none. [clanResolved] separates "known to be in none"
     * from "this session predates the field", since the cape capability gate must fail open on the latter.
     */
    val clan: String? = null,
    val clanResolved: Boolean = false,

    /**
     * True for an offline-play identity, which no provider authenticated. It drives the offline fork of the
     * launch command (a real offline UUID and `--userType legacy`). Runtime only: an offline session carries a
     * blank access token, so the credential store never keeps one.
     */
    val offline: Boolean = false,

    /**
     * The refresh token for signing in again without asking, where the provider issues one. A transient secret
     * like [cachedPassword]: the credential store puts it in the vault and never in a file beside it. Null for a
     * provider that has none.
     */
    val refreshToken: String? = null,

    /**
     * True once this account has answered a second factor. It is a standing property of the account, not of this
     * particular sign-in, and it exists to stop the launcher from logging in again.
     *
     * A sign-in mints a new [uid] and retires the previous one, so a background re-login destroys the session the
     * person just unlocked with a code, which is why two-factor read as unusable: an automatic sync signed in per
     * server and the confirmed session died under the player. Anything tempted to refresh silently must check
     * this first and go with the session in hand.
     */
    val twoFactor: Boolean = false,

    /**
     * True only for a session minted moments ago by an interactive sign-in, and never kept: the credential store
     * rebuilds sessions without it, so anything restored from disk reads false.
     *
     * That is the whole point. A two-factor launch demands a session made FOR that launch, and without a way to
     * tell "just minted" from "was lying around" the relaunch that answers the demand would trip the same demand
     * again and ask for code after code.
     */
    val mintedNow: Boolean = false,
) {
    // Redact the four secrets (uid / accessToken / cachedPassword / refreshToken) so a stray log line or an
    // exception carrying the session never prints them. The uid is one of them: it is what every signed action
    // is signed with, and the credential store keeps it in the vault for that reason. equals and hashCode still
    // use every field. Only the human-readable form masks them.
    override fun toString(): String =
        "SessionData(status=$status, playerName='$playerName', uid=${uid.redactedSecret()}, uuid='$uuid', " +
        "accessToken=${accessToken.redactedSecret()}, serverId=$serverId, " +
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
