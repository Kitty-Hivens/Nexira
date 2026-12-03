package dev.hivens.sessions.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/**
 * The sessions API: what another module compiles against to read the games running now ([SessionKeys]). Answered by
 * the sessions module, which a document brings in by [ID].
 */
object SessionsApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.sessions"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.sessionsApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The sessions' keys, at the app level. */
object SessionKeys {
    const val ACTIVE_ID: String = "sessions.active"

    /**
     * The games running now, by pack id, from the moment the game is up until its process is gone. A game is stopped
     * and its pack shown through the packs module's keys, by the same id.
     */
    val Active: SourceKey<Map<String, SessionView>> = SourceKey(ACTIVE_ID, ScopeLevel.App)
}

/** One game running. */
data class SessionView(
    /** The id of the pack the game runs, which every pack command takes. */
    val packId: String,
    /** The pack's name as the library has it, or its id where the library does not list it. */
    val name: String,
    val iconUrl: String? = null,
    /** When the game was first seen running, in milliseconds since the epoch. */
    val startedAtEpochMillis: Long,
    /** Asked to end, and its process has not gone yet. */
    val stopping: Boolean = false,
)
