package dev.hivens.accounts

import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.accounts.provider.api.RefreshableAuthProvider
import dev.hivens.accounts.provider.api.SessionData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Renews the sessions of accounts whose provider does it without asking the person, see [RefreshableAuthProvider].
 *
 * The start of the launcher and a launch both come here, and one renewal runs at a time: each may change the refresh
 * token, and the second of two side by side would go with one that is worth nothing any more.
 */
class SessionRenewals(
    private val registry: AuthProviderRegistry,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val oneAtATime = Mutex()

    private fun providerOf(id: String): RefreshableAuthProvider? = registry[id] as? RefreshableAuthProvider

    /** Whether [provider] renews its sessions. */
    fun renews(provider: String): Boolean = providerOf(provider) != null

    /** For how many milliseconds more the token of [session] is taken, below zero once it has run out, or null where nothing says. */
    fun leftOf(provider: String, session: SessionData): Long? = providerOf(provider)?.expiresAt(session)?.let { it - now() }

    /**
     * The session [read] gives, renewed where it is [due]. It is read once it is this renewal's turn, so what the one
     * before it got is seen and not asked for again.
     *
     * [keep] is told every session worth writing down, off the main thread: the old one with its new refresh token as
     * soon as there is one, since the rest of the renewal may yet fail, and the renewed one.
     */
    suspend fun renew(provider: String, read: () -> SessionData, due: (SessionData) -> Boolean, keep: (SessionData) -> Unit): SessionData =
        withContext(Dispatchers.IO) {
            oneAtATime.withLock {
                val held = read()
                val auth = providerOf(provider)
                val token = held.refreshToken
                if (auth == null || token == null || !due(held)) return@withLock held
                var next: String = token
                val renewed = auth.refresh(token) { rotated ->
                    next = rotated
                    keep(held.copy(refreshToken = rotated))
                }
                renewed.copy(refreshToken = renewed.refreshToken ?: next).also(keep)
            }
        }
}
