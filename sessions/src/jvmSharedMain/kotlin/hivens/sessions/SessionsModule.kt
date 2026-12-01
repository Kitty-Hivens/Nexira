package hivens.sessions

import hivens.packs.api.PackKeys
import hivens.packs.api.PackLaunch
import hivens.packs.api.PackView
import hivens.packs.api.PacksApi
import hivens.sessions.api.SessionKeys
import hivens.sessions.api.SessionView
import hivens.sessions.api.SessionsApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.flowSource
import hivens.widget.model.ApiVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * The games running now as the application carries them: compiled in, brought in by a document that names [SessionsApi.ID],
 * and read off the packs module's launches, which it requires.
 */
object SessionsModule : CompiledModule {
    override val id: String = SessionsApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(SessionsModule::class.java, SessionsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SessionsApi.ID to SessionsApi.VERSION)
    override val apiPackages: Map<String, Set<String>> = mapOf(SessionsApi.ID to setOf(SessionsApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(SessionKeysContribution)

    private const val NAME = "sessions.name"
}

/** [SessionKeys.Active], from [PackKeys.Launches] and the names in [PackKeys.Library]. */
object SessionKeysContribution : KeyContribution {
    override val id: String = "sessions.keys"
    override val label: String = "Sessions"

    override fun declare(keys: ModuleKeys) {
        keys.source(SessionKeys.Active, sample = ::sampleSessions) { app ->
            val launches = checkNotNull(app.find(PackKeys.Launches)) { "the packs module answers no launches" }.state
            val library = app.find(PackKeys.Library)?.state ?: MutableStateFlow(emptyList())
            flowSource(sessionsOf(launches, library, app.coroutineScope))
        }
    }

    private fun sampleSessions() = mapOf("sample" to SessionView("sample", "Pack", startedAtEpochMillis = System.currentTimeMillis() - 754_000))
}

/** The sessions [launches] and [library] make, following both on [scope], each started at [clock]'s time it was first seen. */
internal fun sessionsOf(
    launches: StateFlow<Map<String, PackLaunch>>,
    library: StateFlow<List<PackView>>,
    scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
): StateFlow<Map<String, SessionView>> {
    val tracker = SessionTracker(clock)
    return combine(launches, library, tracker::next).stateIn(scope, SharingStarted.Eagerly, tracker.next(launches.value, library.value))
}

/** Remembers when each game was first seen running, for as long as it runs. */
internal class SessionTracker(private val clock: () -> Long) {
    private val started = HashMap<String, Long>()

    @Synchronized
    fun next(launches: Map<String, PackLaunch>, library: List<PackView>): Map<String, SessionView> {
        val live = launches.filterValues { it == PackLaunch.Running || it == PackLaunch.Stopping }
        started.keys.retainAll(live.keys)
        return live.mapValues { (id, launch) ->
            val pack = library.firstOrNull { it.id == id }
            SessionView(
                packId = id,
                name = pack?.name ?: id,
                iconUrl = pack?.iconUrl,
                startedAtEpochMillis = started.getOrPut(id, clock),
                stopping = launch == PackLaunch.Stopping,
            )
        }
    }
}
