package dev.hivens.ui.update

import dev.hivens.update.api.LauncherUpdateMode
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import dev.hivens.scope.LevelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The update a launcher started in [LauncherUpdateMode.AtStart] waits for on its loading screen. Once the services are
 * up and before the interface is shown, [await] asks the update what it found: where a newer version is coming, the
 * loading screen shows it ([coming]) until it is made, and the launcher then starts again in it. Anything else, no
 * newer version, no network, a failure, or no answer within [firstAnswer], lets the launcher start as it is, and so
 * does the person pressing [skip], with the fetch going on in the background.
 *
 * Reads the update only through its keys, as a widget would, so a document without the update module waits for
 * nothing.
 */
class StartupUpdate(private val firstAnswer: Duration = 15.seconds) {
    private val shown = MutableStateFlow<UpdateView?>(null)
    private val skipped = CompletableDeferred<Unit>()

    /** The update the loading screen shows while the launcher waits for it, null while it waits for none. */
    val coming: StateFlow<UpdateView?> = shown.asStateFlow()

    /** What [await] came to. */
    enum class Outcome { Start, Restart }

    /** Starts the launcher now, leaving the update to go on in the background. */
    fun skip() {
        val _ = skipped.complete(Unit)
    }

    /**
     * Waits on the update of [app] where the person asked for that ([LauncherUpdateMode.AtStart] in [UpdateKeys.Settings]),
     * and returns [Outcome.Restart] once a newer version is made, after which the caller starts the launcher again in it
     * ([UpdateKeys.Restart]).
     */
    suspend fun await(app: LevelScope): Outcome {
        if (app.find(UpdateKeys.Settings)?.state?.value?.mode != LauncherUpdateMode.AtStart) return Outcome.Start
        return await(app.find(UpdateKeys.State)?.state ?: return Outcome.Start)
    }

    /** [await] over the update's [state]. */
    internal suspend fun await(state: StateFlow<UpdateView>): Outcome {
        val first = withTimeoutOrNull(firstAnswer) { state.first { it.phase != UpdatePhase.Checking } } ?: return Outcome.Start
        // A version already made when the launcher starts is one the installed launcher did not start, so waiting
        // on it would only start the same refusal again.
        if (!coming(first.phase)) return Outcome.Start
        return try {
            coroutineScope {
                val follow = launch { state.collect { shown.value = it.takeIf { view -> coming(view.phase) || view.phase == UpdatePhase.Ready } } }
                val settled = async { state.first { !coming(it.phase) } }
                val outcome = select {
                    settled.onAwait { view -> if (view.phase == UpdatePhase.Ready) Outcome.Restart else Outcome.Start }
                    skipped.onAwait { Outcome.Start }
                }
                follow.cancel()
                settled.cancel()
                outcome
            }
        } finally {
            if (shown.value?.phase != UpdatePhase.Ready) shown.value = null
        }
    }

    private fun coming(phase: UpdatePhase): Boolean = phase is UpdatePhase.Fetching || phase == UpdatePhase.Assembling
}
