package dev.hivens.accounts.sessions.api

import dev.hivens.accounts.provider.api.SessionData

/** Who a launch started now runs as, read at the moment it starts. A service of the accounts module. */
interface LaunchSessions {
    val identity: LaunchIdentity

    /** Whether somebody plays under a name alone, which a build may leave out. */
    val byName: Boolean

    /** The session of somebody who calls themselves [name], with no token in it, or null where nobody plays under a name alone. */
    fun named(name: String): SessionData?
}

/** Who a launch runs as. */
sealed interface LaunchIdentity {
    /** The startup sign-in is still finding out. A launch now is refused rather than run as the wrong person. */
    data object Resolving : LaunchIdentity

    /** Nobody is signed in, so a launch runs as the offline name, when there is one. */
    data object Nobody : LaunchIdentity

    /** Signed in as [session], tokens and all. */
    data class SignedIn(val session: SessionData) : LaunchIdentity
}
