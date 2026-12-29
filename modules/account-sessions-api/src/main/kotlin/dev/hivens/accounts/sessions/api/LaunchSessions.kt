package dev.hivens.accounts.sessions.api

import dev.hivens.accounts.provider.api.SessionData

/** Who a launch started now runs as, read at the moment it starts. A service of the accounts module. */
interface LaunchSessions {
    val identity: LaunchIdentity
}

/** Who a launch runs as. */
sealed interface LaunchIdentity {
    /** The startup sign-in is still finding out. A launch now is refused rather than run as the wrong person. */
    data object Resolving : LaunchIdentity

    /** Nobody is signed in, and nothing is launched. */
    data object Nobody : LaunchIdentity

    /** Signed in as [session], tokens and all. */
    data class SignedIn(val session: SessionData) : LaunchIdentity
}
