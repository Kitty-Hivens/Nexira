package dev.hivens.ui.activity

import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityRequest
import dev.hivens.core.activity.ActivityRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.slf4j.LoggerFactory
import dev.hivens.core.activity.Activity as EngineActivity
import dev.hivens.core.activity.ActivityAction as EngineAction
import dev.hivens.core.activity.ActivityKind as EngineKind
import dev.hivens.core.activity.ActivityPhase as EnginePhase

/** The registry's activities as the activity API carries them, following it on [scope]. */
internal fun activityFeed(activities: StateFlow<List<EngineActivity>>, scope: CoroutineScope): StateFlow<List<Activity>> =
    activities.map { all -> all.map(EngineActivity::toApi) }.stateIn(scope, SharingStarted.Eagerly, activities.value.map(EngineActivity::toApi))

/** Does what [request] asks of the entry of [registry] it names, nothing where the entry is gone by now. */
internal fun perform(request: ActivityRequest, registry: ActivityRegistry, commands: ActivityCommands) {
    val activity = registry.activities.value.firstOrNull { it.key == request.key }
    if (activity == null) {
        LoggerFactory.getLogger("ActivityRequests").debug("{} asked of {}, which is gone", request.action, request.key)
        return
    }
    commands.perform(activity, request.action.toEngine())
}

internal fun EngineActivity.toApi(): Activity = Activity(
    key = key,
    kind = kind.toApi(),
    title = title,
    iconUrl = iconUrl,
    phase = phase.toApi(),
    startedAtMillis = startedAtMillis,
    updatedAtMillis = updatedAtMillis,
    actions = actions.mapTo(LinkedHashSet()) { it.toApi() },
)

private fun EngineKind.toApi(): ActivityKind = when (this) {
    EngineKind.Install -> ActivityKind.Install
    EngineKind.Update -> ActivityKind.Update
    EngineKind.Sync -> ActivityKind.Sync
    EngineKind.Repair -> ActivityKind.Repair
    EngineKind.Launch -> ActivityKind.Launch
}

private fun EnginePhase.toApi(): ActivityPhase = when (this) {
    is EnginePhase.Running -> ActivityPhase.Running(done, total, detail)
    EnginePhase.Succeeded -> ActivityPhase.Succeeded
    is EnginePhase.Failed -> ActivityPhase.Failed(reason)
    EnginePhase.Cancelled -> ActivityPhase.Cancelled
}

private fun EngineAction.toApi(): ActivityAction = when (this) {
    EngineAction.Cancel -> ActivityAction.Cancel
    EngineAction.Pause -> ActivityAction.Pause
    EngineAction.Dismiss -> ActivityAction.Dismiss
}

private fun ActivityAction.toEngine(): EngineAction = when (this) {
    ActivityAction.Cancel -> EngineAction.Cancel
    ActivityAction.Pause -> EngineAction.Pause
    ActivityAction.Dismiss -> EngineAction.Dismiss
}
