package dev.hivens.auth.offline

import dev.hivens.auth.AuthCapabilities
import dev.hivens.auth.AuthStatus
import dev.hivens.auth.NameAuthProvider
import dev.hivens.auth.NameUuid
import dev.hivens.auth.SessionData

/**
 * Playing under a name alone, with no network and no credentials. The session carries the uuid the game derives from
 * the name ([NameUuid]) and a blank token: blank so that the credential store, which tells a completed sign-in by its
 * token, never keeps one, and so that the launch passes the game none.
 */
class OfflineAuthProvider : NameAuthProvider {

    override val id: String = PROVIDER_KEY
    override val displayName: String = "Offline"
    override val capabilities: AuthCapabilities = AuthCapabilities(supports2FA = false)

    override fun named(name: String): SessionData {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "offline player name must not be blank" }
        return SessionData(
            status = AuthStatus.OK,
            playerName = trimmed,
            uuid = NameUuid.dashlessUuidFor(trimmed),
            accessToken = "",
            offline = true,
        )
    }

    companion object {
        const val PROVIDER_KEY: String = "offline"
    }
}
