package dev.hivens.accounts.sessions.api

import dev.hivens.module.ApiVersion

/**
 * The API a game is started by as somebody: [GameSessions] signs the person in for it, and [LaunchSessions] says who they
 * are now. The accounts module answers both.
 *
 * It hands sessions with their tokens. A module that only shows who is signed in reads `nexira.accounts`.
 */
object AccountSessionsApi {
    const val ID: String = "nexira.accounts.sessions"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.accountSessionsApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
