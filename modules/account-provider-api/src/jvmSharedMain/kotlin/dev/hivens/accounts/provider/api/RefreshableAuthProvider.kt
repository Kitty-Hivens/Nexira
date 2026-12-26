package dev.hivens.accounts.provider.api

/**
 * An auth backend that can silently re-mint a session from a stored refresh
 * token, with no user interaction. The start of the launcher calls this to keep a
 * long-lived account (e.g. Microsoft) signed in without re-prompting, and a launch
 * calls it for a session a game could outlive.
 *
 * A provider implements this alongside [AuthProvider]; callers resolve it from
 * the registry by type, never by provider id.
 */
interface RefreshableAuthProvider {

    /**
     * Re-mint a session from [refreshToken]. The returned [SessionData] carries
     * a fresh access token and the refresh token to use next.
     *
     * Where the backend rotates the refresh token, [rotated] is told the new one as soon as
     * it is known, before any step that can still fail: the old one may be worth nothing
     * from then on.
     *
     * @throws AuthException with [AuthStatus.RENEWAL_REFUSED] for an expired or revoked token,
     *         marked [AuthException.isNetworkError] where nothing was reached, and with
     *         another status for any other failure.
     */
    suspend fun refresh(refreshToken: String, rotated: (String) -> Unit): SessionData

    /** When the access token of [session] runs out, in milliseconds since the epoch, or null where nothing says. */
    fun expiresAt(session: SessionData): Long?
}
